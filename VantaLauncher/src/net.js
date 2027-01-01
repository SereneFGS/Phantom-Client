// Kleine Helfer fürs Internet: JSON abrufen und Dateien herunterladen.
const crypto = require("crypto");
const fs = require("fs");
const { userAgent } = require("./config");
const { clock, t } = require("./lang");

const TIMEOUT = 20000; // so lange darf der Server höchstens schweigen

let onProgress = () => {};

/** @param {(name: string, received: number, total: number) => void} listener total ist 0, wenn die Größe unbekannt ist */
function setProgressListener(listener) {
  onProgress = listener;
}

/** Zeitpunkt, ab dem wieder Anfragen erlaubt sind, oder 0, wenn der Server ihn nicht nennt. */
function retryTime(headers) {
  const wait = parseInt(headers.get("retry-after"), 10);
  if (wait > 0) {
    return Date.now() + wait * 1000;
  }
  // GitHub schickt einen Zeitstempel in Sekunden, Modrinth die Sekunden bis dahin
  const reset = parseInt(headers.get("x-ratelimit-reset"), 10);
  if (!(reset > 0)) {
    return 0;
  }
  return reset > 1e9 ? Math.max(reset * 1000, Date.now() + 1000) : Date.now() + reset * 1000;
}

async function request(url, { accept, body, signal } = {}) {
  const res = await fetch(url, {
    method: body ? "POST" : "GET",
    headers: {
      "User-Agent": userAgent,
      Accept: accept || "*/*",
      ...(body ? { "Content-Type": "application/json" } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
    redirect: "follow",
    signal: signal || AbortSignal.timeout(TIMEOUT),
  });
  // GitHub meldet das Anfragelimit als 403
  if (res.status === 429 || (res.status === 403
    && (res.headers.get("x-ratelimit-remaining") === "0" || res.headers.has("retry-after")))) {
    // Anfragelimit erreicht: nicht weiter anfragen, sondern sagen, wann es wieder geht
    const retryAt = retryTime(res.headers);
    const seconds = Math.ceil((retryAt - Date.now()) / 1000);
    const { host } = new URL(url);
    const error = new Error(!retryAt ? t("Zu viele Anfragen an %s. Versuch es in ein paar Minuten noch einmal.", host)
      : seconds <= 60 ? t("Zu viele Anfragen an %s. Versuch es in %s Sekunden noch einmal.", host, seconds)
        : t("Zu viele Anfragen an %s. Ab %s geht es wieder.", host, clock(retryAt)));
    error.status = res.status;
    error.limited = true;
    error.retryAt = retryAt;
    throw error;
  }
  if (!res.ok) {
    const { host } = new URL(url);
    const error = new Error(res.status >= 500
      ? t("%s hat gerade eine Störung (Fehler %s). Versuch es später noch einmal.", host, res.status)
      : t("Fehler %s bei %s", res.status, host));
    error.status = res.status;
    throw error;
  }
  return res;
}

async function getJson(url, { timeout } = {}) {
  const signal = timeout ? AbortSignal.timeout(timeout) : undefined;
  return (await request(url, { accept: "application/json", signal })).json();
}

async function postJson(url, body) {
  return (await request(url, { accept: "application/json", body })).json();
}

/**
 * Lädt eine Datei herunter. Erst in eine .part-Datei, damit nie eine halbe Jar im Mods-Ordner liegt.
 * @param {{name?: string, hash?: string}} options name: Anzeigename, hash: erwartete Prüfsumme, z. B. "sha512:ab12…"
 */
async function download(url, dest, { name, hash } = {}) {
  const [algorithm, expected] = hash ? hash.split(":") : ["sha512", null];
  const digest = crypto.createHash(algorithm);
  const temp = dest + ".part";
  const stalled = new AbortController();
  let timer = null;
  const restartTimer = () => {
    clearTimeout(timer);
    timer = setTimeout(() => stalled.abort(), TIMEOUT);
  };
  let out = null;
  try {
    restartTimer();
    const res = await request(url, { signal: stalled.signal });
    const total = parseInt(res.headers.get("content-length"), 10) || 0;
    out = await fs.promises.open(temp, "w");
    let received = 0;
    let lastReport = 0;
    for await (const chunk of res.body) {
      restartTimer();
      digest.update(chunk);
      await out.write(chunk);
      received += chunk.length;
      if (Date.now() - lastReport > 80 || received === total) {
        lastReport = Date.now();
        onProgress(name || "", received, total);
      }
    }
    await out.close();
    out = null;
    if (expected && digest.digest("hex") !== expected) {
      throw new Error(t("Die heruntergeladene Datei ist beschädigt. Versuch es noch einmal."));
    }
    await fs.promises.rename(temp, dest);
  } finally {
    clearTimeout(timer);
    if (out) {
      await out.close().catch(() => {});
    }
    await fs.promises.rm(temp, { force: true });
  }
}

module.exports = { setProgressListener, getJson, postJson, download };
