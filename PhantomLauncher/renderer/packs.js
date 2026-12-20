// Bereich "Packs": ein Tab je Pack-Art, Drag & Drop, Iris/Sodium und Import. Nutzt api, $ und toast aus app.js.
"use strict";

(() => {
  // Deutsch, übersetzt wird beim Anzeigen: die Sprache ist hier noch nicht geladen
  const HINTS = {
    texture: "Packs, die nur Texturen ändern. Das oberste Pack gewinnt.",
    resource: "Packs mit Sounds, Modellen oder Sprachen. Das oberste Pack gewinnt.",
    data: "Data Packs gelten pro Welt. Das oberste Pack gewinnt.",
    shader: "Es ist immer höchstens ein Shader an. Shader brauchen Iris.",
  };
  const LIBRARY_HINT = "Eingeschaltete Packs aus der Sammlung bekommt jede neue Welt automatisch.";
  const LIBRARY = "";

  let kind = "texture";
  let world = LIBRARY;
  let working = false;
  let loadRun = 0; // verwirft Antworten zu einem Tab, den man schon verlassen hat
  let last = { packs: [] };
  let store = false; // Ansicht "Herunterladen", siehe packstore.js
  let known = []; // Packs von Modrinth in diesem Ordner, mit Updates

  function element(tag, className, text) {
    const el = document.createElement(tag);
    el.className = className;
    if (text !== undefined) {
      el.textContent = text;
    }
    return el;
  }

  function button(text, title, action) {
    const el = element("button", "ghost-btn", text);
    el.title = title;
    el.disabled = working;
    el.addEventListener("click", action);
    return el;
  }

  function checkbox(label, checked, action) {
    const el = element("label", "switch pack-switch");
    const input = element("input", "");
    input.type = "checkbox";
    input.checked = checked;
    input.disabled = working;
    input.addEventListener("change", () => action(input.checked));
    if (label) {
      el.append(element("span", "", label));
    }
    el.append(input);
    return el;
  }

  function row(pack, actions) {
    const el = element("div", "mod-row" + (pack.enabled === false ? " off" : ""));
    const icon = element(pack.icon ? "img" : "div", "mod-icon pack-icon");
    if (pack.icon) {
      icon.src = pack.icon;
      icon.alt = "";
    }
    const text = element("div", "mod-text");
    text.append(element("div", "mod-title", pack.name.replace(/\.zip$/, "")));
    if (pack.description) {
      text.append(element("div", "mod-info", pack.description));
    }
    if (pack.warning) {
      text.append(element("div", "pack-warning", "⚠ " + pack.warning));
    }
    const right = element("div", "row pack-actions");
    right.append(...actions);
    el.append(icon, text, right);
    return el;
  }

  function packRow(pack, index, enabledCount) {
    const actions = [];
    const fromStore = known.find((k) => k.fileName === pack.name);
    if (fromStore && fromStore.update) {
      actions.push(button(t("Aktualisieren"), t("Update verfügbar: %s", fromStore.update.number), () => {
        toast(t("%s wird aktualisiert …", pack.name));
        run(() => api.packs.install(kind, world, fromStore.projectId, fromStore.update.versionId, false));
      }));
    }
    if (pack.enabled && kind !== "shader" && enabledCount > 1) {
      const up = button("▲", t("Nach oben"), () => run(() => api.packs.move(kind, world, pack.name, -1)));
      const down = button("▼", t("Nach unten"), () => run(() => api.packs.move(kind, world, pack.name, 1)));
      up.disabled ||= index === 0;
      down.disabled ||= index === enabledCount - 1;
      actions.push(up, down);
    }
    if (kind === "data" && world !== LIBRARY) {
      actions.push(checkbox(t("Neue Welten"), pack.auto, (on) => run(() => api.packs.setAuto(world, pack.name, on))));
    }
    actions.push(
      button(t("Entfernen"), t("In den Papierkorb legen"), () => run(() => api.packs.remove(kind, world, pack.name))),
      checkbox("", pack.enabled, (on) => run(() => api.packs.setEnabled(kind, world, pack.name, on))),
    );
    return row(pack, actions);
  }

  function render() {
    const { packs } = last;
    const library = last.library || [];
    const enabledCount = packs.filter((p) => p.enabled).length;
    $("packList").replaceChildren(...packs.map((pack, index) => packRow(pack, index, enabledCount)));
    $("packEmpty").classList.toggle("hidden", packs.length > 0);
    $("libraryHeading").classList.toggle("hidden", library.length === 0);
    $("libraryList").replaceChildren(...library.map((pack) => row(pack,
      [button(t("Hinzufügen"), t("In diese Welt kopieren"), () => run(() => api.packs.addFromLibrary(world, pack.name)))])));
    for (const id of ["btnPackZip", "btnPackFolder", "btnImport", "irisSwitch", "sodiumSwitch"]) {
      $(id).disabled = working;
    }
    document.dispatchEvent(new CustomEvent("phantom:packs", { detail: { kind, world, installed: known, working, store } }));
  }

  /** Welche Packs sind von Modrinth, und gibt es Updates? Das fragt im Netz nach, die Liste steht schon vorher da. */
  async function loadKnown(current) {
    const result = await api.packs.installed(kind, world);
    if (current === loadRun) {
      known = result.ok ? result.installed : [];
      render();
    }
  }

  async function loadWorlds() {
    const result = await api.packs.worlds();
    const worlds = result.ok ? result.worlds : [];
    if (!worlds.some((w) => w.folder === world)) {
      world = worlds.length > 0 && world !== LIBRARY ? worlds[0].folder : LIBRARY;
    }
    $("worldSelect").replaceChildren(...[{ folder: LIBRARY, name: t("Sammlung (für neue Welten)") }, ...worlds].map((w) => {
      const option = element("option", "", w.name === w.folder || !w.folder ? w.name : `${w.name} (${w.folder})`);
      option.value = w.folder;
      return option;
    }));
    $("worldSelect").value = world;
  }

  async function loadShaderMods() {
    const result = await api.shaderMods.state();
    if (!result.ok) {
      return;
    }
    for (const id of ["iris", "sodium"]) {
      $(id + "Switch").checked = result[id].enabled;
      $(id + "Version").textContent = result[id].version;
    }
  }

  async function load() {
    const current = ++loadRun;
    if (kind === "data") {
      await loadWorlds();
    } else if (kind === "shader") {
      await loadShaderMods();
    }
    const result = await api.packs.list(kind, world);
    if (current !== loadRun) {
      return;
    }
    last = result.ok ? result : { packs: [] };
    $("packHint").textContent = !result.ok ? result.error
      : kind === "data" && world === LIBRARY ? t(LIBRARY_HINT) : t(HINTS[kind]);
    render();
    await loadKnown(current);
  }

  /** Führt eine Änderung aus, meldet das Ergebnis und lädt die Liste neu. */
  async function run(action) {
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
    await load();
  }

  function showTab(name) {
    kind = name;
    last = { packs: [] };
    known = [];
    for (const tab of document.querySelectorAll("#packTabs .tab")) {
      tab.classList.toggle("active", tab.dataset.kind === name);
    }
    $("worldRow").classList.toggle("hidden", name !== "data");
    $("shaderRow").classList.toggle("hidden", name !== "shader");
    load();
  }

  function showStore(on) {
    store = on;
    $("btnPacksOwn").classList.toggle("active", !on);
    $("btnPacksStore").classList.toggle("active", on);
    $("packsOwn").classList.toggle("hidden", on);
    $("packsStore").classList.toggle("hidden", !on);
    render();
  }

  $("btnPacksOwn").addEventListener("click", () => showStore(false));
  $("btnPacksStore").addEventListener("click", () => showStore(true));
  $("btnEmptyStore").addEventListener("click", () => showStore(true));
  document.addEventListener("phantom:pack-install", (event) => { // Klick auf "Installieren" in packstore.js
    const { projectId, title, versionId, on } = event.detail;
    toast(t("%s wird installiert …", title));
    run(async () => {
      const result = await api.packs.install(kind, world, projectId, versionId, on);
      if (result.ok && kind === "shader" && !$("irisSwitch").checked) {
        result.message += " " + t("Schalte oben noch Iris ein, sonst siehst du den Shader nicht.");
      }
      return result;
    });
  });

  $("btnPacks").addEventListener("click", () => {
    $("packsModal").classList.remove("hidden");
    showTab(kind);
  });
  $("btnPacksClose").addEventListener("click", () => $("packsModal").classList.add("hidden"));
  for (const tab of document.querySelectorAll("#packTabs .tab")) {
    tab.addEventListener("click", () => showTab(tab.dataset.kind));
  }
  $("worldSelect").addEventListener("change", () => {
    world = $("worldSelect").value;
    known = [];
    load();
  });
  $("irisSwitch").addEventListener("change", () => {
    const on = $("irisSwitch").checked;
    toast(on ? t("Iris wird eingerichtet …") : t("Iris wird ausgeschaltet …"));
    run(() => api.shaderMods.setIris(on));
  });
  $("sodiumSwitch").addEventListener("change", () => {
    const on = $("sodiumSwitch").checked;
    toast(on ? t("Sodium wird eingerichtet …") : t("Sodium wird ausgeschaltet …"));
    run(() => api.shaderMods.setSodium(on));
  });
  $("btnPackZip").addEventListener("click", () => run(() => api.packs.pick(kind, world, false)));
  $("btnPackFolder").addEventListener("click", () => run(() => api.packs.pick(kind, world, true)));
  $("btnPackOpen").addEventListener("click", () => api.packs.openFolder(kind, world));
  $("btnScreenshots").addEventListener("click", () => api.openScreenshots());

  // --- Import, mit Nachfrage, weil er die Minecraft-Einstellungen ersetzt

  $("btnImport").addEventListener("click", () => $("importModal").classList.remove("hidden"));
  $("btnImportCancel").addEventListener("click", () => $("importModal").classList.add("hidden"));
  $("btnImportStart").addEventListener("click", () => {
    $("importModal").classList.add("hidden");
    toast(t("Wird übernommen …"));
    run(() => api.importMinecraft());
  });

  // --- Drag & Drop, gilt für den Bereich, der gerade offen ist

  const openArea = () => ["packs", "mods"].find((area) => !$(area + "Modal").classList.contains("hidden"));
  const isFileDrag = (event) => [...event.dataTransfer.types].includes("Files");

  document.addEventListener("dragover", (event) => {
    event.preventDefault();
    const allowed = isFileDrag(event) && openArea() && !working;
    event.dataTransfer.dropEffect = allowed ? "copy" : "none";
    $("dropHint").classList.toggle("hidden", !allowed);
  });
  document.addEventListener("dragleave", (event) => {
    if (!event.relatedTarget) {
      $("dropHint").classList.add("hidden");
    }
  });
  document.addEventListener("drop", (event) => {
    event.preventDefault();
    $("dropHint").classList.add("hidden");
    const paths = [...event.dataTransfer.files].map((file) => api.pathOf(file)).filter(Boolean);
    if (paths.length === 0) {
      return;
    }
    if (openArea() === "packs") {
      showStore(false);
      run(() => api.packs.add(kind, world, paths));
    } else if (openArea() === "mods") {
      document.dispatchEvent(new CustomEvent("phantom:mods-dropped", { detail: paths }));
    }
  });
})();
