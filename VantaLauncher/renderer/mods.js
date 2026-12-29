// Bereich "Mods": Suche auf Modrinth und installierte Mods. Nutzt api, $ und toast aus app.js.
"use strict";

(() => {
  let installed = [];
  let installedIds = new Set();
  let updates = new Map(); // Dateiname → neuere Version
  let foundMods = [];
  let nextOffset = 0;
  let searchRun = 0; // verwirft Antworten zu alten Suchen
  let searchTimer = null;
  let working = false;
  let confirmFile = null; // Jar, deren Entfernen noch bestätigt werden muss
  let confirmOff = null; // Jar, die von anderen gebraucht wird und trotzdem aus soll
  let confirmProfile = null; // Mod-Profil, dessen Löschen noch bestätigt werden muss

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
      title.title = t("Auf Modrinth ansehen");
      title.addEventListener("click", () => api.openLink(mod.pageUrl));
    }
    text.append(title, element("div", "mod-info", info));
    el.append(icon, text, action);
    return el;
  }

  function installRow(mod) {
    const done = installedIds.has(mod.id);
    const button = element("button", "ghost-btn", done ? t("Installiert") : t("Installieren"));
    button.disabled = done || working;
    button.addEventListener("click", () => install(mod));
    const by = mod.author ? t("von %s · %s Downloads", mod.author, mod.downloads.toLocaleString(locale())) + " · " : "";
    return row(mod, by + mod.description, button);
  }

  function installedRow(mod) {
    if (mod.managed) {
      return row(mod, mod.version || mod.fileName, element("span", "mod-badge", t("Vom Launcher verwaltet")));
    }
    const actions = element("div", "row mod-actions");
    const confirming = confirmFile === mod.fileName;
    const button = element("button", "ghost-btn", confirming ? t("Trotzdem entfernen") : t("Entfernen"));
    button.classList.toggle("danger", confirming);
    button.disabled = working;
    button.addEventListener("click", () => remove(mod));
    const newer = updates.get(mod.fileName);
    const info = mod.version || t("Nicht von Modrinth erkannt");
    const finish = (text) => {
      actions.append(button);
      if (mod.switchable) {
        actions.append(enableSwitch(mod));
      }
      const el = row(mod, mod.pending ? `${text} · ${t("Wird nach Neustart aktiv")}` : text, actions);
      el.classList.toggle("off", !mod.enabled);
      return el;
    };
    if (!newer || !mod.enabled) {
      return finish(info);
    }
    const updateButton = element("button", "ghost-btn", t("Aktualisieren"));
    updateButton.disabled = working;
    updateButton.addEventListener("click", () => update(mod, newer));
    actions.append(updateButton);
    return finish(`${info} → ${newer.version}`);
  }

  function enableSwitch(mod) {
    const el = element("label", "switch pack-switch");
    const input = document.createElement("input");
    input.type = "checkbox";
    input.checked = mod.enabled;
    input.disabled = working;
    input.setAttribute("aria-label", t("%s ein- oder ausschalten", mod.title));
    input.addEventListener("change", () => setEnabled(mod, input.checked));
    el.append(input);
    return el;
  }

  /** Installierte Mods, die zu Suche und Filter passen. */
  function filtered() {
    const query = $("modFilter").value.trim().toLowerCase();
    const state = $("modState").value;
    return installed.filter((mod) => (!query || `${mod.title} ${mod.fileName}`.toLowerCase().includes(query))
      && (!state || mod.enabled === (state === "on")));
  }

  function showProfiles({ active, names }) {
    $("modProfile").replaceChildren(...names.map((name) => {
      const option = element("option", "", name === "Standard" ? t("Standard") : name);
      option.value = name;
      return option;
    }));
    $("modProfile").value = active;
  }

  function render() {
    $("searchList").replaceChildren(...foundMods.map(installRow));
    const visible = filtered();
    $("installedList").replaceChildren(...(visible.length > 0 || installed.length === 0
      ? visible.map(installedRow) : [element("div", "mods-hint", t("Keine passenden Mods gefunden."))]));
    for (const id of ["btnAllOn", "btnAllOff", "btnProfileNew", "modProfile"]) {
      $(id).disabled = working;
    }
    $("btnProfileDelete").disabled = working || $("modProfile").value === "Standard";
    $("btnProfileDelete").textContent = confirmProfile ? t("Wirklich löschen?") : t("Löschen");
    $("btnProfileDelete").classList.toggle("danger", !!confirmProfile);
    $("tabInstalled").textContent = t("Installiert (%s)", installed.length);
  }

  async function loadInstalled() {
    const result = await api.mods.list();
    if (!result.ok) {
      $("installedHint").textContent = result.error;
      return;
    }
    installed = result.mods;
    installedIds = new Set(installed.map((mod) => mod.id).filter(Boolean));
    showProfiles(result.profiles);
    $("installedHint").textContent = result.offline
      ? t("Modrinth ist nicht erreichbar. Neue Dateien im Mods-Ordner stehen hier deshalb nur mit Dateinamen.")
      : t("Änderungen gelten ab dem nächsten Start von Minecraft.");
    render();
  }

  async function loadUpdates() {
    const result = await api.mods.updates();
    updates = new Map(result.ok ? result.updates.map((u) => [u.fileName, u]) : []);
    render();
  }

  async function search(more) {
    const run = ++searchRun;
    $("searchStatus").textContent = t("Wird gesucht …");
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
    $("searchStatus").textContent = foundMods.length === 0 ? t("Keine passenden Mods gefunden.") : "";
    $("btnMoreMods").classList.toggle("hidden", result.mods.length === 0 || nextOffset >= result.total);
    render();
  }

  async function install(mod) {
    working = true;
    render();
    toast(t("%s wird installiert …", mod.title));
    const result = await api.mods.install(mod.id);
    working = false;
    toast(result.ok ? result.message : result.error);
    await loadInstalled();
  }

  async function update(mod, newer) {
    working = true;
    render();
    toast(t("%s wird aktualisiert …", mod.title));
    const result = await api.mods.update(mod.fileName, newer.versionId);
    working = false;
    toast(result.ok ? result.message : result.error);
    await loadInstalled();
    await loadUpdates();
  }

  async function remove(mod) {
    const force = confirmFile === mod.fileName;
    working = true;
    render();
    const result = await api.mods.remove(mod.fileName, force);
    working = false;
    confirmFile = result.ok && result.confirm ? mod.fileName : null;
    toast(!result.ok ? result.error : result.confirm || t("%s wurde entfernt.", mod.title));
    await loadInstalled();
  }

  async function setEnabled(mod, on) {
    const force = confirmOff === mod.fileName;
    working = true;
    const result = await api.mods.setEnabled(mod.fileName, on, force);
    working = false;
    confirmOff = result.ok && result.confirm ? mod.fileName : null;
    const text = result.ok ? result.confirm || result.message : result.error;
    if (text) {
      toast(text);
    }
    await loadInstalled(); // stellt den Schalter auch zurück, wenn nichts geändert wurde
  }

  /** Aktion mit Meldung, danach die Liste neu laden. */
  async function addLocal(action) {
    if (working) {
      return;
    }
    working = true;
    render();
    const result = await action();
    working = false;
    if (!result.ok || result.message) {
      toast(result.ok ? result.message : result.error);
    }
    await loadInstalled();
  }

  function showTab(name) {
    confirmFile = null;
    confirmOff = null;
    confirmProfile = null;
    $("modProfileName").classList.add("hidden");
    $("tabDiscover").classList.toggle("active", name === "discover");
    $("tabInstalled").classList.toggle("active", name === "installed");
    $("discoverPane").classList.toggle("hidden", name !== "discover");
    $("installedPane").classList.toggle("hidden", name !== "installed");
    render();
  }

  $("btnModsArea").addEventListener("click", () => {
    showPage("modsModal");
    showTab("discover");
    loadInstalled().then(loadUpdates);
    if (foundMods.length === 0) {
      search(false);
    }
  });
  $("btnModsClose").addEventListener("click", () => showPage());
  $("tabDiscover").addEventListener("click", () => showTab("discover"));
  $("tabInstalled").addEventListener("click", () => showTab("installed"));
  $("modFilter").addEventListener("input", render);
  $("modState").addEventListener("change", render);
  $("btnAllOn").addEventListener("click", () => addLocal(() => api.mods.setAll(true)));
  $("btnAllOff").addEventListener("click", () => addLocal(() => api.mods.setAll(false)));
  $("modProfile").addEventListener("change", () => {
    const name = $("modProfile").value;
    confirmProfile = null;
    addLocal(() => api.mods.selectProfile(name));
  });
  function createProfile() {
    const input = $("modProfileName");
    if (input.classList.contains("hidden")) {
      input.value = "";
      input.classList.remove("hidden");
      input.focus();
      return;
    }
    input.classList.add("hidden");
    if (input.value.trim()) {
      addLocal(() => api.mods.createProfile(input.value));
    }
  }
  $("btnProfileNew").addEventListener("click", createProfile);
  $("modProfileName").addEventListener("keydown", (event) => {
    if (event.key === "Enter") {
      createProfile();
    } else if (event.key === "Escape") {
      event.stopPropagation(); // nur die Eingabe schließen, nicht die Seite
      $("modProfileName").classList.add("hidden");
    }
  });
  $("btnProfileDelete").addEventListener("click", () => {
    const name = $("modProfile").value;
    if (confirmProfile !== name) {
      confirmProfile = name;
      render();
      return;
    }
    confirmProfile = null;
    addLocal(() => api.mods.removeProfile(name));
  });
  $("btnModAdd").addEventListener("click", () => addLocal(() => api.mods.pick()));
  document.addEventListener("vanta:mods-dropped", (event) => { // Jars, die ins Fenster gezogen wurden (siehe packs.js)
    showTab("installed");
    addLocal(() => api.mods.add(event.detail));
  });
  $("btnMoreMods").addEventListener("click", () => search(true));
  $("modSearch").addEventListener("input", () => {
    // Erst suchen, wenn kurz nicht getippt wird, damit nicht jeder Buchstabe eine Anfrage ist
    clearTimeout(searchTimer);
    searchTimer = setTimeout(() => search(false), 400);
  });
})();
