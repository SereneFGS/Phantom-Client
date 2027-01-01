// Neueste Version aus den GitHub-Releases holen.
//
// Nie über api.github.com: Dort sind ohne Anmeldung nur 60 Anfragen pro Stunde und Internetanschluss erlaubt. Stattdessen
// hängt an jedem Release eine kleine version.json (siehe .github/workflows/release.yml), die wie jede andere Datei
// über einen festen Link geladen wird. Gefragt wird bei jedem Start des Launchers
// und bei "Neu laden", sonst höchstens alle 30 Minuten. Die letzte Antwort steht für Störungen in updates.json.
const fs = require("fs");
const path = require("path");
const { getJson } = require("./net");
const { clientJarPattern } = require("./config");
const { clock, t } = require("./lang");

const CHECK_INTERVAL = 30 * 60 * 1000;
const ANSWER_TIMEOUT = 5000; // danach lieber mit der installierten Version starten
const RETRY_PAUSE = 60 * 1000; // so lange gilt "nicht erreichbar", damit SPIELEN nicht noch einmal wartet

let file = null;
/** Je Repository: { checkedAt, release, blockedUntil }. release ist null, wenn es noch keins gibt. */
let cache = {};
/** Repositories, die seit dem Start schon geantwortet haben. Nur dann gilt der Zwischenspeicher als aktuell. */
const answered = new Set();
const failures = new Map();
const running = new Map();

function load(userDataDir) {
  file = path.join(userDataDir, "updates.json");
  try {
    const saved = JSON.parse(fs.readFileSync(file, "utf8"));
    cache = saved && typeof saved === "object" && !Array.isArray(saved) ? saved : {};
  } catch {
    cache = {};
  }
}

function save() {
  if (!file) {
    return;
  }
  try {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, JSON.stringify(cache, null, 2));
  } catch (error) {
    console.error("updates.json", error); // dann wird beim nächsten Start eben neu gefragt
  }
}

/** Adresse einer Datei in genau diesem Release. Anders als "latest" passt sie auch noch, wenn gerade ein neueres erscheint. */
const releaseFolder = (repo, version) => `https://github.com/${repo}/releases/download/v${version}`;

function parse(repo, info) {
  const version = String(info.version || "");
  if (!/^\d+\.\d+\.\d+$/.test(version)) {
    throw new Error(t("Die version.json im Release ist ungültig."));
  }
  const client = info.client || {};
  const valid = typeof client.file === "string" && path.basename(client.file) === client.file
    && clientJarPattern.test(client.file) && /^[0-9a-f]{64}$/.test(client.sha256);
  return {
    version: "v" + version,
    name: String(info.name || "v" + version),
    notes: String(info.notes || ""),
    publishedAt: String(info.publishedAt || ""),
    pageUrl: `https://github.com/${repo}/releases/tag/v${version}`,
    asset: valid ? {
      name: client.file,
      url: `${releaseFolder(repo, version)}/${encodeURIComponent(client.file)}`,
      hash: "sha256:" + client.sha256,
    } : null,
  };
}

async function ask(repo) {
  const entry = cache[repo] || {};
  try {
    const url = `https://github.com/${repo}/releases/latest/download/version.json`;
    let release = null;
    try {
      release = parse(repo, await getJson(url, { timeout: ANSWER_TIMEOUT }));
    } catch (error) {
      if (error.status !== 404) {
        throw error;
      }
      // 404: Repository gibt es nicht, oder es hat noch kein Release mit version.json
      release = entry.release || null;
    }
    cache[repo] = { checkedAt: Date.now(), release };
    answered.add(repo);
    failures.delete(repo);
    save();
    return { release, error: null };
  } catch (error) {
    console.error("Update-Prüfung", error);
    if (error.limited) {
      cache[repo] = { ...entry, blockedUntil: error.retryAt || Date.now() + CHECK_INTERVAL };
      save();
    } else {
      failures.set(repo, { at: Date.now(), error });
    }
    return { release: entry.release, error };
  }
}

/** Fehler für die Zeit, in der GitHub keine Anfragen mehr annimmt. */
function limitError(until) {
  const error = new Error(t("GitHub-Limit erreicht, ab %s geht es wieder.", clock(until)));
  error.limited = true;
  error.retryAt = until;
  return error;
}

/**
 * Wirft nie einen Fehler: Klappt die Prüfung nicht, kommt das zuletzt bekannte Release zusammen mit dem Grund.
 * @param {{needed?: boolean, fresh?: boolean}} options needed: Es ist noch kein Client installiert, also auch kurz nach
 *   einem Fehler fragen. fresh: auf jeden Fall neu fragen ("Neu laden"), außer GitHub nimmt gerade keine Anfragen an
 * @returns {Promise<{release: undefined | null | {version, name, notes, publishedAt, pageUrl, asset: null | {name, url, hash}}, error: Error | null}>}
 *   release: undefined = unbekannt, null = das Repository hat noch kein Release. asset ist null, wenn keine passende Jar dabei ist.
 */
async function latestRelease(repo, { needed = false, fresh = false } = {}) {
  const entry = cache[repo] || {};
  const now = Date.now();
  const age = now - entry.checkedAt;
  if (!fresh && answered.has(repo) && age >= 0 && age < CHECK_INTERVAL && (entry.release || !needed)) {
    return { release: entry.release, error: null };
  }
  // Nie länger als ein Tag, falls die Uhr verstellt war
  if (entry.blockedUntil > now && entry.blockedUntil < now + 24 * 60 * 60 * 1000) {
    return { release: entry.release, error: limitError(entry.blockedUntil) };
  }
  const failure = failures.get(repo);
  if (failure && !needed && !fresh && now - failure.at < RETRY_PAUSE) {
    return { release: entry.release, error: failure.error };
  }
  // Neuigkeiten, Client und Launcher fragen beim Öffnen gleichzeitig, das ist nur eine Anfrage
  if (!running.has(repo)) {
    running.set(repo, ask(repo).finally(() => running.delete(repo)));
  }
  return running.get(repo);
}

module.exports = { load, latestRelease, releaseFolder };
