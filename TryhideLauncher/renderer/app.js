// Oberfläche des Launchers. Läuft ohne Node-Zugriff, alles geht über window.tryhide (siehe preload.js).
"use strict";

const api = window.tryhide;
const $ = (id) => document.getElementById(id);

let currentSettings = null;
let extraMods = [];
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
      + "Lege auf GitHub ein Release an und hänge die Datei tryhide-client-<version>.jar an. "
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
    warn.textContent = "Achtung: An diesem Release hängt keine tryhide-client-…jar.";
    $("newsBody").prepend(warn);
  }
  releasePage = release.pageUrl;
  $("btnGithub").classList.remove("hidden");
}

// --- Zusätzliche Mods: Links auf der Startseite und Schalter in den Einstellungen

function renderExtraMods(mods) {
  extraMods = mods;
  $("modLinks").replaceChildren(...mods.map((mod) => {
    const link = document.createElement("button");
    link.className = "link-btn";
    link.textContent = mod.name;
    link.title = mod.url;
    link.addEventListener("click", () => api.openLink(mod.url));
    return link;
  }));
  $("modSwitches").replaceChildren(...mods.map((mod) => {
    const label = document.createElement("label");
    label.className = "switch";
    const input = document.createElement("input");
    input.type = "checkbox";
    input.id = "mod-" + mod.setting;
    const name = document.createElement("span");
    name.textContent = mod.name;
    label.append(name, input);
    return label;
  }));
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
  for (const mod of extraMods) {
    $("mod-" + mod.setting).checked = settings[mod.setting];
  }
}

async function refreshState() {
  const state = await api.state();
  if (extraMods.length === 0) {
    renderExtraMods(state.extraMods);
  }
  showSettings(state.settings);
  $("mcVersion").textContent = state.minecraftVersion;
  $("profileName").textContent = state.profileName;
  $("launcherVersion").textContent = "Launcher " + state.launcherVersion;
  const version = state.settings.installedClientVersion;
  $("installedClient").textContent = state.installedClient
    ? (version && version !== "lokal" ? version : state.installedClient)
    : "noch nicht";
  if (!state.minecraftFound) {
    setStatus("Kein Minecraft-Ordner gefunden. Starte einmal den offiziellen Launcher.", "error");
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
  await refreshState();
});

api.onProgress(({ text, percent }) => {
  if (text) {
    setStatus(text);
  }
  setProgress(percent);
});

$("btnRefresh").addEventListener("click", loadNews);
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
    ...Object.fromEntries(extraMods.map((mod) => [mod.setting, $("mod-" + mod.setting).checked])),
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
  }
});

// --- Update des Launchers

function showUpdate(version) {
  $("updateText").textContent = `Version ${version} des Tryhide Launchers ist geladen. Jetzt neu starten? `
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
  await loadNews();
})();
