// Oberfläche des Launchers. Läuft ohne Node-Zugriff, alles geht über window.phantom (siehe preload.js).
"use strict";

const api = window.phantom;
const $ = (id) => document.getElementById(id);

let currentSettings = null;
let releasePage = null;
let toastTimer = null;

function setStatus(text, kind) {
  const el = $("statusText");
  el.textContent = text || "Bereit";
  el.className = "status-text" + (kind ? " " + kind : "");
}

function setProgress(percent) {
  $("barFill").style.width = Math.max(0, Math.min(100, percent || 0)) + "%";
}

function toast(text) {
  const el = $("toast");
  el.textContent = text;
  el.classList.remove("hidden");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.add("hidden"), 3500);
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

async function loadNews() {
  $("newsTitle").textContent = "Wird geladen …";
  $("newsDate").textContent = "";
  $("newsBody").replaceChildren();
  $("btnGithub").classList.add("hidden");

  const result = await api.release();
  if (!result.ok) {
    $("newsTitle").textContent = "GitHub nicht erreichbar";
    renderMarkdown($("newsBody"), result.error || "");
    return;
  }
  const release = result.release;
  if (!release) {
    $("newsTitle").textContent = "Noch kein Release";
    renderMarkdown($("newsBody"),
      `Im Repository **${currentSettings.githubRepo}** gibt es noch kein Release.\n\n`
      + "Lege auf GitHub ein Release an und hänge die Datei phantom-client-<version>.jar an. "
      + "Bis dahin kannst du die Jar unter Einstellungen selbst auswählen.");
    return;
  }
  $("newsTitle").textContent = release.name || release.version;
  if (release.publishedAt) {
    $("newsDate").textContent = new Date(release.publishedAt).toLocaleDateString("de-DE", {
      day: "numeric", month: "long", year: "numeric",
    });
  }
  renderMarkdown($("newsBody"), release.notes || "Keine Beschreibung.");
  if (!release.asset) {
    const warn = document.createElement("p");
    warn.textContent = "Achtung: An diesem Release hängt keine phantom-client-…jar.";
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
  $("launcherPath").textContent = settings.launcherPath || "Wird automatisch gesucht";
  $("devMode").checked = settings.devMode;
}

async function refreshState() {
  const state = await api.state();
  showSettings(state.settings);
  $("mcVersion").textContent = state.minecraftVersion;
  $("profileName").textContent = state.profileName;
  $("launcherVersion").textContent = "Launcher " + state.launcherVersion;
  // Version aus dem Dateinamen, damit hier immer steht, was wirklich im Mods-Ordner liegt
  const version = /^(?:phantom|tryhide)-client-(.+)\.jar$/i.exec(state.installedClient || "")?.[1];
  $("installedClient").textContent = !version ? "noch nicht" : /^\d/.test(version) ? `v${version}` : version;
  if (!state.minecraftFound) {
    setStatus("Kein Minecraft-Ordner gefunden. Starte einmal den offiziellen Launcher.", "error");
  }
}

/** Aktualisiert den Client oder zeigt an, dass das Update erst beim nächsten SPIELEN kommt. */
async function updateClient() {
  $("btnPlay").disabled = true;
  const result = await api.updateClient();
  $("btnPlay").disabled = false;
  if (!result.ok) {
    return; // ohne Internet steht das schon bei den Neuigkeiten, SPIELEN versucht es wieder
  }
  $("clientHint").textContent = result.pending ? `Update auf ${result.pending} beim nächsten SPIELEN` : "";
  $("clientHint").classList.toggle("hidden", !result.pending);
  if (result.updated) {
    toast(`Client ${result.updated} wurde installiert.`);
    await refreshState();
  }
}

// --- Knöpfe

$("btnPlay").addEventListener("click", async () => {
  $("btnPlay").disabled = true;
  setStatus("Wird vorbereitet …");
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
});

api.onProgress(({ text, percent }) => {
  if (text) {
    setStatus(text);
  }
  setProgress(percent);
});

$("btnRefresh").addEventListener("click", async () => {
  await loadNews();
  await updateClient();
});
$("btnGithub").addEventListener("click", () => releasePage && api.openLink(releasePage));
$("btnMods").addEventListener("click", () => api.openModsFolder());
$("btnMinimize").addEventListener("click", () => api.minimize());
$("btnClose").addEventListener("click", () => api.close());

$("btnSettings").addEventListener("click", () => {
  showSettings(currentSettings);
  $("settingsModal").classList.remove("hidden");
});
$("btnSettingsClose").addEventListener("click", () => $("settingsModal").classList.add("hidden"));
$("ramSlider").addEventListener("input", () => {
  $("ramValue").textContent = $("ramSlider").value + " GB";
});

$("btnSaveSettings").addEventListener("click", async () => {
  const repoBefore = currentSettings.githubRepo;
  const saved = await api.saveSettings({
    ramGb: parseInt($("ramSlider").value, 10),
    githubRepo: $("repoInput").value,
    devMode: $("devMode").checked,
  });
  showSettings(saved);
  $("settingsModal").classList.add("hidden");
  if ($("repoInput").value.trim() && saved.githubRepo !== $("repoInput").value.trim()) {
    toast("Das Repository muss so aussehen: Name/Repo");
  } else {
    toast("Gespeichert");
  }
  if (saved.githubRepo !== repoBefore) {
    loadNews();
  }
});

$("btnPickLauncher").addEventListener("click", async () => showSettings(await api.pickLauncher()));
$("btnResetLauncher").addEventListener("click", async () => showSettings(await api.saveSettings({ launcherPath: "" })));

$("btnPickJar").addEventListener("click", async () => {
  const result = await api.pickJar();
  if (result.ok) {
    toast("Client übernommen: " + result.name + (result.hint ? ". " + result.hint : ""));
    await refreshState();
    await updateClient();
  }
});

// --- Update des Launchers

function showUpdate(version) {
  $("updateText").textContent = `Version ${version} des Phantom Launchers ist geladen. Jetzt neu starten? `
    + "Mit „Später“ wird sie installiert, sobald du den Launcher schließt.";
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
  const version = await api.update.version(); // falls das Update schon vor der Oberfläche fertig war
  if (version) {
    showUpdate(version);
  }
  await refreshState();
  await Promise.all([loadNews(), updateClient()]);
})();
