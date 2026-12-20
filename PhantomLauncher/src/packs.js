// Bereich "Packs": Texture, Resource, Data und Shader Packs anzeigen, hinzufügen, ordnen und entfernen.
//
// Was eingeschaltet ist, steht dort, wo Minecraft es selbst nachliest:
// - Texture und Resource Packs: options.txt (resourcePacks, das letzte liegt oben)
// - Data Packs: level.dat der Welt (DataPacks mit Enabled und Disabled)
// - Shader Packs: config/iris.properties (immer höchstens eins)
// Data Packs gibt es außerdem in der Sammlung <Spielordner>/datapacks. Was dort in neue-welten.json steht, übernimmt der
// Client in jede neue Welt.
const fs = require("fs/promises");
const path = require("path");
const config = require("./config");
const game = require("./game");
const nbt = require("./nbt");
const packinfo = require("./packinfo");
const { t } = require("./lang");

const LIBRARY = ""; // Weltname der Sammlung
const AUTO_FILE = "neue-welten.json";
const KIND_NAMES = { texture: "Texture Packs", resource: "Resource Packs", data: "Data Packs", shader: "Shader Packs" };

const isResource = (kind) => kind === "texture" || kind === "resource";
const idOf = (name) => "file/" + name;

function checkName(name) {
  if (typeof name !== "string" || !name || name === "." || name === ".." || /[\\/:*?"<>|]/.test(name)) {
    throw new Error(t("Ungültiger Name."));
  }
  return name;
}

function checkKind(kind) {
  if (!Object.hasOwn(KIND_NAMES, kind)) {
    throw new Error(t("Unbekannte Pack-Art."));
  }
}

function folder(gameDir, kind, world) {
  checkKind(kind);
  if (isResource(kind)) {
    return path.join(gameDir, "resourcepacks");
  }
  if (kind === "shader") {
    return path.join(gameDir, "shaderpacks");
  }
  return world ? path.join(gameDir, "saves", checkName(world), "datapacks") : path.join(gameDir, "datapacks");
}

async function readText(file) {
  try {
    return await fs.readFile(file, "utf8");
  } catch (error) {
    if (error.code === "ENOENT") {
      return null;
    }
    throw error;
  }
}

/** Schreibt erst eine Zwischendatei, damit nie eine halbe Datei zurückbleibt. */
async function writeSafely(file, content) {
  await fs.mkdir(path.dirname(file), { recursive: true });
  await fs.writeFile(file + ".neu", content);
  await fs.rename(file + ".neu", file);
}

/** Alle Dateien, die Minecraft dort als Pack erkennen kann. */
async function listFiles(dir) {
  let entries;
  try {
    entries = await fs.readdir(dir, { withFileTypes: true });
  } catch (error) {
    if (error.code === "ENOENT") {
      return [];
    }
    throw error;
  }
  return entries.filter((e) => e.isDirectory() || e.name.endsWith(".zip")).map((e) => e.name)
    .sort((a, b) => a.localeCompare(b, "de"));
}

// --- options.txt

async function readOptions(gameDir) {
  const text = await readText(path.join(gameDir, "options.txt"));
  // Ohne Versionszeile hielte Minecraft die Datei für uralt und würde sie umrechnen
  const lines = text === null ? [`version:${config.dataVersion}`] : text.split(/\r?\n/).filter(Boolean);
  const list = (key) => {
    const line = lines.find((l) => l.startsWith(key + ":"));
    try {
      const value = JSON.parse(line.slice(key.length + 1));
      return Array.isArray(value) ? value.filter((v) => typeof v === "string") : [];
    } catch {
      return [];
    }
  };
  return { lines, selected: list("resourcePacks"), incompatible: list("incompatibleResourcePacks") };
}

async function writeOptions(gameDir, options) {
  const set = (key, value) => {
    const line = `${key}:${JSON.stringify(value)}`;
    const index = options.lines.findIndex((l) => l.startsWith(key + ":"));
    if (index >= 0) {
      options.lines[index] = line;
    } else {
      options.lines.push(line);
    }
  };
  set("resourcePacks", options.selected);
  set("incompatibleResourcePacks", options.incompatible);
  await writeSafely(path.join(gameDir, "options.txt"), options.lines.join("\n") + "\n");
}

/** Schaltet zusätzlich die Packs ein, die vorher an waren. Für den Import, der options.txt ersetzt. */
async function keepSelected(gameDir, before) {
  const options = await readOptions(gameDir);
  for (const key of ["selected", "incompatible"]) {
    options[key] = [...new Set([...options[key], ...before[key]])];
  }
  await writeOptions(gameDir, options);
}

// --- iris.properties

async function readIris(gameDir) {
  const text = await readText(path.join(gameDir, "config", "iris.properties"));
  const lines = (text || "").split(/\r?\n/).filter(Boolean);
  const get = (key) => {
    const line = lines.find((l) => l.startsWith(key + "="));
    // Java schreibt Sonderzeichen in .properties mit \ davor oder als \uXXXX
    return line ? line.slice(key.length + 1)
      .replace(/\\u([0-9a-f]{4})/gi, (_all, hex) => String.fromCharCode(parseInt(hex, 16)))
      .replace(/\\(.)/g, "$1") : "";
  };
  return { lines, pack: get("shaderPack"), enabled: get("enableShaders") !== "false" };
}

async function writeIris(gameDir, pack) {
  const { lines } = await readIris(gameDir);
  const set = (key, value) => {
    const escaped = value.replace(/[\\:=#!]/g, "\\$&").replace(/^ /, "\\ ")
      .replace(/[^\x20-\x7e]/g, (c) => "\\u" + c.charCodeAt(0).toString(16).padStart(4, "0"));
    const index = lines.findIndex((l) => l.startsWith(key + "="));
    lines.splice(index < 0 ? lines.length : index, index < 0 ? 0 : 1, `${key}=${escaped}`);
  };
  set("shaderPack", pack);
  set("enableShaders", pack ? "true" : "false");
  await writeSafely(path.join(gameDir, "config", "iris.properties"), lines.join("\n") + "\n");
}

// --- level.dat

const levelFile = (gameDir, world) => path.join(gameDir, "saves", checkName(world), "level.dat");

/** Eine geöffnete Welt hält ihre session.lock gesperrt. */
async function isWorldOpen(gameDir, world) {
  try {
    await fs.readFile(path.join(gameDir, "saves", checkName(world), "session.lock"));
    return false;
  } catch (error) {
    return error.code === "EBUSY" || error.code === "EPERM";
  }
}

async function requireWorldClosed(gameDir, world) {
  if (await isWorldOpen(gameDir, world)) {
    throw new Error(t("Diese Welt ist gerade in Minecraft geöffnet. Verlass sie zuerst oder wechsle die Packs im Spiel (Rechts-Shift → Packs)."));
  }
}

async function readLevel(gameDir, world) {
  const file = nbt.parse(await fs.readFile(levelFile(gameDir, world)));
  const data = file.root.get("Data");
  if (!data || data.type !== nbt.COMPOUND) {
    throw new Error(t("Die level.dat dieser Welt ist nicht lesbar."));
  }
  const packs = data.value.get("DataPacks");
  const map = packs && packs.type === nbt.COMPOUND ? packs.value : new Map();
  return {
    file,
    data: data.value,
    name: nbt.text(data.value.get("LevelName")) || world,
    enabled: map.has("Enabled") ? nbt.stringList(map.get("Enabled")) : ["vanilla"],
    disabled: nbt.stringList(map.get("Disabled")),
  };
}

async function writeLevel(gameDir, world, level) {
  const file = levelFile(gameDir, world);
  level.data.set("DataPacks", {
    type: nbt.COMPOUND,
    value: new Map([["Enabled", nbt.toStringList(level.enabled)], ["Disabled", nbt.toStringList(level.disabled)]]),
  });
  await fs.copyFile(file, file + ".phantom-backup");
  await writeSafely(file, nbt.serialize(level.file));
}

async function worlds(gameDir) {
  let entries = [];
  try {
    entries = await fs.readdir(path.join(gameDir, "saves"), { withFileTypes: true });
  } catch (error) {
    if (error.code !== "ENOENT") {
      throw error;
    }
  }
  const result = [];
  for (const entry of entries.filter((e) => e.isDirectory())) {
    try {
      const level = await readLevel(gameDir, entry.name);
      result.push({ folder: entry.name, name: level.name });
    } catch {
      // kein Weltordner oder beschädigt
    }
  }
  return result.sort((a, b) => a.name.localeCompare(b.name, "de"));
}

// --- Sammlung

async function readAuto(gameDir) {
  try {
    const names = JSON.parse(await readText(path.join(gameDir, "datapacks", AUTO_FILE)));
    return Array.isArray(names) ? names.filter((n) => typeof n === "string") : [];
  } catch {
    return [];
  }
}

const writeAuto = (gameDir, names) =>
  writeSafely(path.join(gameDir, "datapacks", AUTO_FILE), JSON.stringify(names, null, 2));

// --- Reihenfolge

/** Welche Packs sind an? Das oberste zuerst. */
async function enabledNames(gameDir, kind, world, files) {
  if (isResource(kind)) {
    const { selected } = await readOptions(gameDir);
    // Minecraft findet Einträge auch ohne "file/" davor
    return files.filter((f) => selected.includes(idOf(f)) || selected.includes(f))
      .sort((a, b) => selected.lastIndexOf(idOf(b)) - selected.lastIndexOf(idOf(a)));
  }
  if (kind === "shader") {
    const iris = await readIris(gameDir);
    return iris.enabled && files.includes(iris.pack) ? [iris.pack] : [];
  }
  if (world === LIBRARY) {
    return (await readAuto(gameDir)).filter((name) => files.includes(name));
  }
  const level = await readLevel(gameDir, world);
  // Neue Packs stehen noch in keiner Liste, Minecraft schaltet sie beim Laden ein
  const position = (name) => {
    const index = level.enabled.indexOf(idOf(name));
    return index < 0 ? Infinity : index;
  };
  return files.filter((f) => !level.disabled.includes(idOf(f)))
    .sort((a, b) => (position(a) === position(b) ? 0 : position(b) - position(a)));
}

async function describe(dir, name, kind) {
  try {
    const info = await packinfo.info(path.join(dir, name));
    return {
      name,
      kinds: info.kinds,
      description: info.description,
      icon: info.icon,
      warning: kind === "shader" ? "" : kind === "data" ? info.dataWarning : info.resourceWarning,
    };
  } catch (error) {
    return { name, kinds: [], description: "", icon: "", warning: error.message, broken: true };
  }
}

/** Gehört das Pack in diesen Tab? Kaputte und leere Packs stehen bei den Resource Packs, damit man sie löschen kann. */
function belongsTo(kind, pack) {
  return !isResource(kind) || (kind === "texture") === pack.kinds.includes("texture");
}

async function list(gameDir, kind, world) {
  const dir = folder(gameDir, kind, world);
  const files = await listFiles(dir);
  const enabled = await enabledNames(gameDir, kind, world, files);
  const order = [...enabled, ...files.filter((f) => !enabled.includes(f))];
  const packs = [];
  for (const name of order) {
    const pack = await describe(dir, name, kind);
    if (belongsTo(kind, pack)) {
      packs.push({ ...pack, enabled: enabled.includes(name) });
    }
  }
  if (kind !== "data" || world === LIBRARY) {
    return { packs };
  }
  const auto = await readAuto(gameDir);
  const others = [];
  const libraryDir = folder(gameDir, "data", LIBRARY);
  for (const name of (await listFiles(libraryDir)).filter((f) => !files.includes(f))) {
    others.push(await describe(libraryDir, name, kind));
  }
  return { packs: packs.map((p) => ({ ...p, auto: auto.includes(p.name) })), library: others };
}

/**
 * Speichert, welche Packs an sind. names: das oberste zuerst, nur Packs aus dem Ordner.
 * gone: gerade gelöschte Packs, deren Einträge mit verschwinden sollen
 */
async function saveEnabled(gameDir, kind, world, names, files, gone = []) {
  const bottomFirst = [...names].reverse().map(idOf);
  const own = new Set([...files, ...gone].flatMap((f) => [f, idOf(f)]));
  if (isResource(kind)) {
    const options = await readOptions(gameDir);
    options.selected = [...options.selected.filter((id) => !own.has(id)), ...bottomFirst];
    options.incompatible = options.incompatible.filter((id) => !own.has(id));
    for (const name of names) {
      // Ohne diesen Eintrag wirft Minecraft Packs mit anderer Version beim Start wieder raus
      if ((await describe(folder(gameDir, kind), name, kind)).warning) {
        options.incompatible.push(idOf(name));
      }
    }
    await writeOptions(gameDir, options);
  } else if (kind === "shader") {
    await writeIris(gameDir, names[0] || "");
  } else if (world === LIBRARY) {
    await writeAuto(gameDir, names);
  } else {
    const level = await readLevel(gameDir, world);
    level.enabled = [...level.enabled.filter((id) => !own.has(id)), ...bottomFirst];
    level.disabled = [...level.disabled.filter((id) => !own.has(id)),
      ...files.filter((f) => !names.includes(f)).map(idOf)];
    await writeLevel(gameDir, world, level);
  }
}

/** Darf gerade geändert werden, was eingeschaltet ist? */
async function requireChangeable(gameDir, kind, world) {
  if (kind !== "data") {
    await game.requireClosed(gameDir);
  } else if (world !== LIBRARY) {
    await requireWorldClosed(gameDir, world);
  }
}

async function change(gameDir, kind, world, name, edit) {
  checkName(name);
  await requireChangeable(gameDir, kind, world);
  const files = await listFiles(folder(gameDir, kind, world));
  if (!files.includes(name)) {
    throw new Error(t("Dieses Pack gibt es nicht mehr."));
  }
  const enabled = await enabledNames(gameDir, kind, world, files);
  await saveEnabled(gameDir, kind, world, await edit(enabled), files);
}

const setEnabled = (gameDir, kind, world, name, on) => change(gameDir, kind, world, name, (enabled) => {
  const others = kind === "shader" ? [] : enabled.filter((n) => n !== name);
  return on ? [name, ...others] : others;
});

/** Verschiebt ein eingeschaltetes Pack um einen Platz, gezählt nur unter den Packs desselben Tabs. */
const move = (gameDir, kind, world, name, direction) => change(gameDir, kind, world, name, async (enabled) => {
  const dir = folder(gameDir, kind, world);
  const visible = [];
  for (const n of enabled) {
    if (belongsTo(kind, await describe(dir, n, kind))) {
      visible.push(n);
    }
  }
  const other = visible[visible.indexOf(name) + (direction < 0 ? -1 : 1)];
  if (!visible.includes(name) || !other) {
    return enabled;
  }
  return enabled.map((n) => (n === name ? other : n === other ? name : n));
});

// --- Hinzufügen und Entfernen

async function exists(file) {
  try {
    await fs.access(file);
    return true;
  } catch {
    return false;
  }
}

/** Kopiert unter einem Zwischennamen, den Minecraft nicht als Pack erkennt. */
async function copyPack(source, dir, name) {
  await fs.mkdir(dir, { recursive: true });
  const temp = path.join(dir, name + ".neu");
  try {
    await fs.cp(source, temp, { recursive: true });
    await fs.rename(temp, path.join(dir, name));
  } finally {
    await fs.rm(temp, { recursive: true, force: true });
  }
}

/**
 * Fügt Packs hinzu. Gehört eins in einen anderen Tab, landet es dort.
 * @returns {Promise<{message: string}>}
 */
async function add(gameDir, kind, world, sources) {
  checkKind(kind);
  const added = [];
  const problems = [];
  for (const source of sources) {
    const name = path.basename(source);
    try {
      const isFolder = (await fs.stat(source)).isDirectory();
      if (!isFolder && !/\.zip$/i.test(name)) {
        throw new Error(t("Nur ZIP-Dateien und Ordner sind Packs."));
      }
      const { kinds } = await packinfo.info(source);
      if (kinds.length === 0) {
        throw new Error(t("Darin ist kein Pack zu erkennen."));
      }
      const target = kinds.includes(kind) ? kind : kinds[0];
      const dir = folder(gameDir, target, target === "data" ? world : undefined);
      const targetName = isFolder ? name : name.replace(/\.zip$/i, ".zip"); // Minecraft erkennt nur kleines .zip
      if (path.resolve(source) === path.resolve(dir, targetName) || await exists(path.join(dir, targetName))) {
        throw new Error(t("Ein Pack mit diesem Namen gibt es dort schon."));
      }
      if (path.resolve(dir).startsWith(path.resolve(source) + path.sep)) {
        throw new Error(t("Dieser Ordner enthält den Spielordner."));
      }
      await copyPack(source, dir, targetName);
      added.push(target === kind ? targetName : t("%s (unter %s)", targetName, KIND_NAMES[target]));
    } catch (error) {
      problems.push(`${name}: ${error.message}`);
    }
  }
  if (added.length === 0) {
    throw new Error(problems.join(" ") || t("Nichts ausgewählt."));
  }
  return { message: [t("Hinzugefügt: %s.", added.join(", ")), ...problems].join(" ") };
}

/**
 * Legt ein heruntergeladenes Pack in den Ordner. Alte Versionen werden ersetzt, das neue Pack behält dann deren Platz
 * und bleibt an oder aus.
 * @param {string[]} oldNames Dateien, die es ersetzt
 * @param {boolean} on ein neues Pack gleich einschalten
 * @param {(file: string) => Promise<void>} load lädt das Pack in die angegebene Datei
 * @returns {Promise<string>} Hinweis für den Nutzer oder ""
 */
async function install(gameDir, kind, world, name, oldNames, on, load) {
  const dir = folder(gameDir, kind, world);
  const files = await listFiles(dir);
  if (files.includes(checkName(name)) && !oldNames.includes(name)) {
    throw new Error(t("Ein Pack mit diesem Namen gibt es dort schon."));
  }
  if (oldNames.length > 0) {
    await requireChangeable(gameDir, kind, world);
  }
  const enabled = await enabledNames(gameDir, kind, world, files);
  await fs.mkdir(dir, { recursive: true });
  const temp = path.join(dir, name + ".neu"); // so erkennt Minecraft es noch nicht als Pack
  let kinds;
  try {
    await load(temp);
    ({ kinds } = await packinfo.info(temp));
    // Leer heißt: alles liegt in Overlay-Ordnern. Welche Art es ist, weiß Modrinth dann trotzdem
    const fits = kinds.length === 0 ? kind !== "shader" : kinds.includes(kind) || (isResource(kind) && kinds.some(isResource));
    if (!fits) {
      throw new Error(t("Darin ist kein passendes Pack zu erkennen."));
    }
    await replaceFiles(dir, oldNames, temp, name);
  } finally {
    await fs.rm(temp, { force: true });
  }

  const gone = oldNames.filter((n) => n !== name);
  const present = await listFiles(dir);
  if (oldNames.length > 0) {
    const first = enabled.find((n) => oldNames.includes(n));
    const names = enabled.filter((n) => n === first || !oldNames.includes(n)).map((n) => (n === first ? name : n));
    await saveEnabled(gameDir, kind, world, names, present, gone);
    return "";
  }
  const note = await activate(gameDir, kind, world, name, enabled, present, on);
  return [otherTab(kind, kinds), note].filter(Boolean).join(" ");
}

/** Schaltet ein gerade installiertes Pack ein, oder ein Data Pack ausdrücklich aus. Gibt einen Hinweis zurück. */
async function activate(gameDir, kind, world, name, enabled, files, on) {
  // Minecraft schaltet neue Data Packs in einer Welt von selbst ein
  const startsOn = kind === "data" && world !== LIBRARY;
  if (!on && !startsOn) {
    return "";
  }
  try {
    await requireChangeable(gameDir, kind, world);
  } catch (error) {
    console.error("Pack einschalten", error.message);
    return startsOn
      ? t("Die Welt ist gerade offen, das Pack gilt ab dem nächsten Laden.")
      : t("Minecraft läuft gerade. Schalte das Pack im Spiel ein (Rechts-Shift → Packs).");
  }
  const others = kind === "shader" ? [] : enabled;
  await saveEnabled(gameDir, kind, world, on ? [name, ...others] : others, files);
  return on ? t("Es ist eingeschaltet.") : "";
}

/** Texture und Resource Packs teilen sich einen Ordner. Welcher Tab es ist, entscheidet der Inhalt. */
function otherTab(kind, kinds) {
  const real = kinds.includes("texture") ? "texture" : "resource";
  return isResource(kind) && real !== kind ? t("Es steht unter %s.", KIND_NAMES[real]) : "";
}

/** Tauscht Dateien aus. Klappt etwas nicht, liegen die alten wieder da. */
async function replaceFiles(dir, oldNames, temp, name) {
  const moved = [];
  try {
    for (const old of oldNames) {
      await fs.rename(path.join(dir, old), path.join(dir, old + ".alt"));
      moved.push(old);
    }
    await fs.rename(temp, path.join(dir, name));
  } catch (error) {
    for (const old of moved) {
      await fs.rename(path.join(dir, old + ".alt"), path.join(dir, old));
    }
    throw error;
  }
  for (const old of moved) {
    await fs.rm(path.join(dir, old + ".alt"), { force: true });
  }
}

/** Kopiert ein Data Pack aus der Sammlung in eine Welt. */
async function addFromLibrary(gameDir, world, name) {
  checkName(world);
  const dir = folder(gameDir, "data", world);
  if (await exists(path.join(dir, checkName(name)))) {
    throw new Error(t("Dieses Pack ist schon in der Welt."));
  }
  await copyPack(path.join(folder(gameDir, "data", LIBRARY), name), dir, name);
}

/** Legt fest, ob neue Welten dieses Data Pack bekommen. Packs aus einer Welt kommen dafür in die Sammlung. */
async function setAuto(gameDir, world, name, on) {
  const libraryDir = folder(gameDir, "data", LIBRARY);
  if (on && !(await exists(path.join(libraryDir, checkName(name))))) {
    await copyPack(path.join(folder(gameDir, "data", world), name), libraryDir, name);
  }
  const others = (await readAuto(gameDir)).filter((n) => n !== name);
  await writeAuto(gameDir, on ? [name, ...others] : others);
}

/** @param {(file: string) => Promise<void>} trash verschiebt in den Papierkorb */
async function remove(gameDir, kind, world, name, trash) {
  checkName(name);
  const dir = folder(gameDir, kind, world);
  const files = await listFiles(dir);
  if (!files.includes(name)) {
    return;
  }
  if (kind === "data" && world !== LIBRARY) {
    await requireWorldClosed(gameDir, world);
  }
  const enabled = await enabledNames(gameDir, kind, world, files);
  if (enabled.includes(name)) {
    await change(gameDir, kind, world, name, () => enabled.filter((n) => n !== name));
  }
  try {
    await trash(path.join(dir, name));
  } catch {
    throw new Error(t("Das Pack ließ sich nicht löschen. Vielleicht benutzt Minecraft es gerade."));
  }
}

module.exports = {
  LIBRARY, folder, worlds, list, setEnabled, move, add, install, addFromLibrary, setAuto, remove, listFiles, copyPack, exists,
  writeSafely, readOptions, keepSelected,
};
