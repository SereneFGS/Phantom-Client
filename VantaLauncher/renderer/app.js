// Oberfläche des Launchers. Läuft ohne Node-Zugriff, alles geht über window.vanta (siehe preload.js).
"use strict";


let currentSettings = null;
let releasePage = null;
let toastTimer = null;
let totalRamGb = 0;

function setStatus(text, kind) {
  const el = $("statusText");
  el.textContent = text || t("Bereit");
  el.className = "status-text" + (kind ? " " + kind : "");
}

function setProgress(percent) {
  const width = Math.max(0, Math.min(100, percent || 0)) + "%";
  $("barFill").style.width = width;
  $("toastBar").style.width = width;
}

/** Kurze Meldung unten. download: mit Ladebalken, bleibt bis zur nächsten Meldung stehen. */
function toast(text, download) {
  const el = $("toast");
  $("toastText").textContent = text;
  $("toastTrack").classList.toggle("hidden", !download);
  el.classList.remove("hidden");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.add("hidden"), download ? 20000 : 2500 + text.length * 45);
}

// --- Neuigkeiten: Release-Text von GitHub als einfaches Markdown (ohne innerHTML, damit nichts eingeschleust wird)

function appendInline(parent, text) {
  const parts = text.split(/(\*\*[^*]+\*\*)/g);
  for (const part of parts) {
    if (part.startsWith("**") && part.endsWith("**") && part.length > 4) {
      const strong = document.createElement("strong");
      strong.textContent = part.slice(2, -2);
      parent.appendChild(strong);
    } else if (part) {
      parent.appendChild(document.createTextNode(part));
    }
  }
}

function renderMarkdown(container, markdown) {
  container.replaceChildren();
  let list = null;
  for (const raw of markdown.split(/\r?\n/)) {
    const line = raw.trim();
    if (!line) {
      list = null;
      continue;
    }
    const heading = line.match(/^#{1,6}\s+(.*)$/);
    const bullet = line.match(/^[-*+]\s+(.*)$/);
    if (heading) {
      list = null;
      const h = document.createElement("h3");
      appendInline(h, heading[1]);
      container.appendChild(h);
    } else if (bullet) {
      if (!list) {
        list = document.createElement("ul");
        container.appendChild(list);
      }
      const li = document.createElement("li");
      appendInline(li, bullet[1]);
      list.appendChild(li);
    } else {
      list = null;
      const p = document.createElement("p");
      appendInline(p, line);
      container.appendChild(p);
    }
  }
}

/** @param {boolean} fresh bei GitHub nachfragen, auch wenn die letzte Antwort noch frisch ist */
async function loadNews(fresh = false) {
  $("newsTitle").textContent = t("Wird geladen …");
  $("newsDate").textContent = "";
  $("newsBody").replaceChildren();
  $("newsHint").classList.add("hidden");
  $("btnGithub").classList.add("hidden");

  const { release, hint } = await api.release(fresh);
  $("newsHint").textContent = hint;
  $("newsHint").classList.toggle("hidden", !hint);
  if (!release && hint) {
    $("newsTitle").textContent = t("Gerade keine Neuigkeiten");
    renderMarkdown($("newsBody"), t("Ein installierter Client startet trotzdem."));
    return;
  }
  if (!release) {
    $("newsTitle").textContent = t("Noch kein Release");
    renderMarkdown($("newsBody"),
      t("Im Repository **%s** gibt es noch kein Release.", currentSettings.githubRepo) + "\n\n"
      + t("Bis dahin kannst du die Client-Jar unter Einstellungen selbst auswählen."));
    return;
  }
  $("newsTitle").textContent = release.name || release.version;
  if (release.publishedAt) {
    $("newsDate").textContent = new Date(release.publishedAt).toLocaleDateString(locale(), {
      day: "numeric", month: "long", year: "numeric",
    });
  }
  renderMarkdown($("newsBody"), release.notes || t("Keine Beschreibung."));
  if (!release.asset) {
    const warn = document.createElement("p");
    warn.textContent = t("Achtung: An diesem Release hängt keine vanta-client-…jar.");
    $("newsBody").prepend(warn);
  }
  releasePage = release.pageUrl;
  $("btnGithub").classList.remove("hidden");
}

// --- Zustand

function showSettings(settings) {
  currentSettings = settings;
  $("ramInfo").textContent = settings.ramGb + " GB";
  $("ramSlider").value = settings.ramGb;
  $("ramValue").textContent = settings.ramGb + " GB";
  $("repoInput").value = settings.githubRepo;
  $("launcherPath").textContent = settings.launcherPath || t("Wird automatisch gesucht");
  $("devMode").checked = settings.devMode;
  $("languageSelect").value = settings.language;
  showRamHint();
}

function showRamHint() {
  const ram = parseInt($("ramSlider").value, 10);
  $("ramValue").textContent = ram + " GB";
  $("ramHint").textContent = ram > 8
    ? t("So viel braucht der Client nicht. Zu viel Speicher macht das Aufräumen von Java langsamer.")
    : ram < 3 ? t("Das ist knapp, es kann ruckeln.")
      : t("Empfohlen: 4 GB, mit vielen Mods oder großer Sichtweite 6 GB. Dein PC hat %s GB.", totalRamGb);
}

async function refreshState() {
  const state = await api.state();
  totalRamGb = state.totalRamGb;
  $("ramSlider").max = Math.max(state.maxRamGb, state.settings.ramGb);
  showSettings(state.settings);
  $("mcVersion").textContent = state.minecraftVersion;
  $("profileName").textContent = state.profileName;
  $("launcherVersion").textContent = "Launcher " + state.launcherVersion;
  // Version aus dem Dateinamen, damit hier immer steht, was wirklich im Mods-Ordner liegt
  const version = /^(?:vanta|phantom|tryhide)-client-(.+)\.jar$/i.exec(state.installedClient || "")?.[1];
  $("installedClient").textContent = !version ? t("noch nicht") : /^\d/.test(version) ? `v${version}` : version;
  if (!state.minecraftFound) {
    setStatus(t("Kein Minecraft-Ordner gefunden. Starte einmal den offiziellen Launcher."), "error");
  }
}

/** Aktualisiert den Client oder zeigt an, dass das Update erst beim nächsten SPIELEN kommt. */
async function updateClient() {
  $("btnPlay").disabled = true;
  const result = await api.updateClient();
  $("btnPlay").disabled = false;
  if (!result.ok) {
    return; // SPIELEN versucht es wieder
  }
  $("clientHint").textContent = result.pending ? t("Update auf %s beim nächsten SPIELEN", result.pending) : "";
  $("clientHint").classList.toggle("hidden", !result.pending);
  if (result.updated) {
    toast(t("Client %s wurde installiert.", result.updated));
    await refreshState();
  }
}

// --- Seiten neben der Seitenleiste

const PAGES = { packsModal: "btnPacks", modsModal: "btnModsArea", settingsModal: "btnSettings" };

/** Zeigt eine Seite und schließt die anderen. Ohne Angabe kommt die Startseite. */
function showPage(page) {
  for (const [id, button] of Object.entries(PAGES)) {
    $(id).classList.toggle("hidden", id !== page);
    $(button).classList.toggle("active", id === page);
  }
  $("btnHome").classList.toggle("active", !page);
}

$("btnHome").addEventListener("click", () => showPage());
window.addEventListener("keydown", (event) => {
  // Offene Fragen liegen über den Seiten und werden über ihre Knöpfe beantwortet
  if (event.key === "Escape" && !document.querySelector(".modal:not(.page):not(.hidden)")) {
    showPage();
  }
});

// --- Knöpfe

async function play() {
  $("btnPlay").disabled = true;
  setStatus(t("Wird vorbereitet …"));
  setProgress(3);
  const result = await api.play();
  $("btnPlay").disabled = false;
  if (!result.ok) {
    setStatus(result.error, "error");
    setProgress(0);
    return;
  }
  if (result.note) {
    toast(result.note);
  }
  $("statusText").classList.add("ok");
  $("clientHint").classList.add("hidden");
  await refreshState();
}

$("btnPlay").addEventListener("click", play);

/** "Jetzt neu starten" im Spiel: warten, bis es zu ist, dann wie SPIELEN. */
async function restartGame() {
  if (!(await api.restartWanted())) {
    return;
  }
  showPage();
  $("btnPlay").disabled = true;
  setStatus(t("Wartet, bis Minecraft geschlossen ist …"));
  const result = await api.waitForGame();
  $("btnPlay").disabled = false;
  if (!result.ok) {
    setStatus(result.error, "error");
    return;
  }
  await play();
}

api.onRestart(restartGame);

api.onProgress(({ text, percent, download }) => {
  if (download && document.querySelector(".modal:not(.hidden)")) {
    toast(text, true); // der Balken auf der Startseite ist gerade verdeckt
  }
  if (text) {
    setStatus(text);
  }
  setProgress(percent);
});

$("btnRefresh").addEventListener("click", async () => {
  await loadNews(true);
  await updateClient();
});
$("btnGithub").addEventListener("click", () => releasePage && api.openLink(releasePage));
$("btnMods").addEventListener("click", () => api.openModsFolder());
$("btnMinimize").addEventListener("click", () => api.minimize());
$("btnClose").addEventListener("click", () => api.close());

$("btnSettings").addEventListener("click", () => {
  showSettings(currentSettings);
  showPage("settingsModal");
});
$("btnSettingsClose").addEventListener("click", () => showPage());
$("ramSlider").addEventListener("input", showRamHint);

/** Speichert Einstellungen. Klappt das nicht, sagt eine Meldung, warum. */
async function save(changes) {
  const result = await api.saveSettings(changes);
  if (!result.ok) {
    toast(result.error);
  }
  return result.settings;
}

$("btnSaveSettings").addEventListener("click", async () => {
  const repoBefore = currentSettings.githubRepo;
  const languageBefore = currentSettings.language;
  const saved = await save({
    ramGb: parseInt($("ramSlider").value, 10),
    githubRepo: $("repoInput").value,
    devMode: $("devMode").checked,
    language: $("languageSelect").value,
  });
  if (!saved) {
    return;
  }
  if (saved.language !== languageBefore) {
    return; // der Hauptprozess lädt die Seite in der neuen Sprache neu
  }
  showSettings(saved);
  showPage();
  if ($("repoInput").value.trim() && saved.githubRepo !== $("repoInput").value.trim()) {
    toast(t("Das Repository muss so aussehen: Name/Repo"));
  } else {
    toast(t("Gespeichert"));
  }
  if (saved.githubRepo !== repoBefore) {
    loadNews();
  }
});

$("btnPickLauncher").addEventListener("click", async () => showSettings(await api.pickLauncher()));
$("btnResetLauncher").addEventListener("click", async () => {
  const saved = await save({ launcherPath: "" });
  if (saved) {
    showSettings(saved);
  }
});

$("btnPickJar").addEventListener("click", async () => {
  const result = await api.pickJar();
  if (!result.ok) {
    toast(result.error);
  } else if (result.name) {
    toast(t("Client übernommen: %s", result.name) + (result.hint ? ". " + result.hint : ""));
    await refreshState();
    await updateClient();
  }
});

// --- Prüfung: ist alles da, was man zum Spielen braucht?

async function runCheck() {
  $("checkList").replaceChildren();
  $("checkStatus").textContent = t("Wird geprüft …");
  const result = await api.check();
  if (!result.ok) {
    $("checkStatus").textContent = result.error;
    return;
  }
  $("checkStatus").textContent = result.items.some((item) => item.state === "missing")
    ? t("Hier fehlt etwas, das du selbst beheben musst.")
    : result.items.some((item) => item.state === "later")
      ? t("Der Rest wird automatisch geladen.") : t("Alles vorhanden, du kannst spielen.");
  $("checkList").replaceChildren(...result.items.map((item) => {
    const row = document.createElement("div");
    row.className = "check-row " + item.state;
    for (const [name, text] of [
      ["check-mark", { ok: "✓", later: "↓", missing: "!" }[item.state]], ["check-title", item.title], ["check-info", item.info]]) {
      const el = document.createElement("span");
      el.className = name;
      el.textContent = text;
      row.append(el);
    }
    return row;
  }));
}

$("btnCheck").addEventListener("click", () => {
  $("checkModal").classList.remove("hidden");
  runCheck();
});
$("btnCheckAgain").addEventListener("click", runCheck);
$("btnCheckClose").addEventListener("click", () => $("checkModal").classList.add("hidden"));
$("btnLog").addEventListener("click", async () => {
  const result = await api.openLog();
  if (!result.ok) {
    toast(result.error);
  }
});

// --- Unerwartete Fehler, aus dem Hauptprozess und aus der Oberfläche

api.onError((text) => toast(text));
window.addEventListener("unhandledrejection", (event) => {
  toast(t("Unerwarteter Fehler: %s. Mehr dazu steht im Log, siehe Einstellungen.", event.reason?.message || event.reason));
});

// --- Update des Launchers

function showUpdate(version) {
  $("updateText").textContent = t("Version %s von Vanta Client ist geladen. Jetzt neu starten? Mit „Später“ wird sie installiert, sobald du den Launcher schließt.", version);
  $("updateModal").classList.remove("hidden");
}

api.update.onReady(showUpdate);
$("btnUpdateLater").addEventListener("click", () => $("updateModal").classList.add("hidden"));
$("btnUpdateNow").addEventListener("click", async () => {
  const result = await api.update.install();
  if (!result.ok) {
    toast(result.error);
  }
});

// --- Start

(async () => {
  await languageReady;
  const version = await api.update.version(); // falls das Update schon vor der Oberfläche fertig war
  if (version) {
    showUpdate(version);
  }
  await refreshState();
  await Promise.all([loadNews(), updateClient()]);
  await restartGame();
})();
