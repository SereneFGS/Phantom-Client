// Bereich "Mods": Empfohlen, Suche auf Modrinth und installierte Mods. Nutzt api, $, toast und refreshState aus app.js.
"use strict";

(() => {
  let installed = [];
  let installedIds = new Set();
  let recommendedMods = [];
  let foundMods = [];
  let nextOffset = 0;
  let searchRun = 0; // verwirft Antworten zu alten Suchen
  let searchTimer = null;
  let working = false;
  let confirmFile = null; // Jar, deren Entfernen noch bestätigt werden muss

  function element(tag, className, text) {
    const el = document.createElement(tag);
    el.className = className;
    if (text !== undefined) {
      el.textContent = text;
    }
    return el;
  }

  function row(mod, info, action) {
    const el = element("div", "mod-row");
    const icon = element(mod.iconUrl ? "img" : "div", "mod-icon");
    if (mod.iconUrl) {
      icon.src = mod.iconUrl;
      icon.alt = "";
      icon.loading = "lazy";
    }
    const text = element("div", "mod-text");
    const title = element(mod.pageUrl ? "button" : "span", "mod-title", mod.title);
    if (mod.pageUrl) {
      title.title = "Auf Modrinth ansehen";
      title.addEventListener("click", () => api.openLink(mod.pageUrl));
    }
    text.append(title, element("div", "mod-info", info));
    el.append(icon, text, action);
    return el;
  }

  function installRow(mod) {
    const done = installedIds.has(mod.id);
    const button = element("button", "ghost-btn", done ? "Installiert" : "Installieren");
    button.disabled = done || working;
    button.addEventListener("click", () => install(mod));
    const by = mod.author ? `von ${mod.author} · ${mod.downloads.toLocaleString("de-DE")} Downloads · ` : "";
    return row(mod, by + mod.description, button);
  }

  function installedRow(mod) {
    if (mod.managed) {
      return row(mod, mod.version || mod.fileName, element("span", "mod-badge", "Vom Launcher verwaltet"));
    }
    const confirming = confirmFile === mod.fileName;
    const button = element("button", "ghost-btn", confirming ? "Trotzdem entfernen" : "Entfernen");
    button.classList.toggle("danger", confirming);
    button.disabled = working;
    button.addEventListener("click", () => remove(mod));
    return row(mod, mod.version || "Nicht von Modrinth erkannt", button);
  }

  function render() {
    $("recommendedList").replaceChildren(...recommendedMods.map(installRow));
    $("searchList").replaceChildren(...foundMods.map(installRow));
    $("installedList").replaceChildren(...installed.map(installedRow));
    $("tabInstalled").textContent = `Installiert (${installed.length})`;
  }

  async function loadInstalled() {
    const result = await api.mods.list();
    installed = result.mods;
    installedIds = new Set(installed.map((mod) => mod.id).filter(Boolean));
    $("installedHint").textContent = result.offline
      ? "Modrinth ist nicht erreichbar, deshalb stehen hier nur Dateinamen."
      : "Änderungen gelten ab dem nächsten Start von Minecraft.";
    render();
  }

  async function loadRecommended() {
    if (recommendedMods.length > 0) {
      return;
    }
    const result = await api.mods.recommended();
    $("recommendedStatus").textContent = result.ok ? "" : result.error;
    recommendedMods = result.ok ? result.mods : [];
    render();
  }

  async function search(more) {
    const run = ++searchRun;
    $("searchStatus").textContent = "Wird gesucht …";
    $("btnMoreMods").classList.add("hidden");
    const result = await api.mods.search($("modSearch").value.trim(), more ? nextOffset : 0);
    if (run !== searchRun) {
      return;
    }
    if (!result.ok) {
      $("searchStatus").textContent = result.error;
      return;
    }
    const previous = more ? foundMods : [];
    const known = new Set(previous.map((mod) => mod.id));
    foundMods = [...previous, ...result.mods.filter((mod) => !known.has(mod.id))];
    nextOffset = result.nextOffset;
    $("searchStatus").textContent = foundMods.length === 0 ? "Keine passenden Mods gefunden." : "";
    $("btnMoreMods").classList.toggle("hidden", result.mods.length === 0 || nextOffset >= result.total);
    render();
  }

  async function install(mod) {
    working = true;
    render();
    toast(`${mod.title} wird installiert …`);
    const result = await api.mods.install(mod.id);
    working = false;
    toast(result.ok ? result.message : result.error);
    await afterChange();
  }

  async function remove(mod) {
    const force = confirmFile === mod.fileName;
    working = true;
    render();
    const result = await api.mods.remove(mod.fileName, force);
    working = false;
    confirmFile = result.ok && result.confirm ? mod.fileName : null;
    toast(!result.ok ? result.error : result.confirm || `${mod.title} wurde entfernt.`);
    await afterChange();
  }

  async function afterChange() {
    await loadInstalled();
    await refreshState(); // Schalter in den Einstellungen können sich mitgeändert haben
  }

  function showTab(name) {
    confirmFile = null;
    $("tabDiscover").classList.toggle("active", name === "discover");
    $("tabInstalled").classList.toggle("active", name === "installed");
    $("discoverPane").classList.toggle("hidden", name !== "discover");
    $("installedPane").classList.toggle("hidden", name !== "installed");
    render();
  }

  $("btnModsArea").addEventListener("click", () => {
    $("modsModal").classList.remove("hidden");
    showTab("discover");
    loadInstalled();
    loadRecommended();
    if (foundMods.length === 0) {
      search(false);
    }
  });
  $("btnModsClose").addEventListener("click", () => $("modsModal").classList.add("hidden"));
  $("tabDiscover").addEventListener("click", () => showTab("discover"));
  $("tabInstalled").addEventListener("click", () => showTab("installed"));
  $("btnMoreMods").addEventListener("click", () => search(true));
  $("modSearch").addEventListener("input", () => {
    // Erst suchen, wenn kurz nicht getippt wird, damit nicht jeder Buchstabe eine Anfrage ist
    clearTimeout(searchTimer);
    searchTimer = setTimeout(() => search(false), 400);
  });
})();
