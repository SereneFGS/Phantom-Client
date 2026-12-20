// Liest ein einzelnes Pack (ZIP oder Ordner): Art, Beschreibung, Vorschaubild und ob es zur Minecraft-Version passt.
const fs = require("fs/promises");
const path = require("path");
const config = require("./config");
const zip = require("./zip");
const { t } = require("./lang");

const MAX_FILES = 100_000;
const MAX_ICON = 2 * 1024 * 1024;
const MAX_META = 1024 * 1024;

const cache = new Map(); // Pfad → { stamp, info }

async function openFolder(dir) {
  const names = [];
  async function walk(prefix) {
    for (const entry of await fs.readdir(path.join(dir, prefix), { withFileTypes: true })) {
      if (names.length >= MAX_FILES) {
        return;
      }
      if (entry.isDirectory()) {
        await walk(prefix + entry.name + "/");
      } else if (entry.isFile()) {
        names.push(prefix + entry.name);
      }
    }
  }
  await walk("");
  return {
    names,
    async read(name, maxSize) {
      if (!names.includes(name)) {
        return null;
      }
      const file = path.join(dir, name);
      return (await fs.stat(file)).size > maxSize ? null : fs.readFile(file);
    },
    close: async () => {},
  };
}

/** Macht aus einer Minecraft-Textkomponente einfachen Text ohne Farbcodes. */
function plainText(component) {
  if (Array.isArray(component)) {
    return component.map(plainText).join("");
  }
  if (component && typeof component === "object") {
    const own = component.text ?? component.fallback ?? component.translate ?? "";
    return String(own) + (component.extra ? plainText(component.extra) : "");
  }
  return component === undefined || component === null ? "" : String(component).replace(/§./g, "");
}

// --- Pack-Version, nach denselben Regeln wie Minecraft (PackFormat und PackCompatibility)

function parseFormat(value, defaultMinor) {
  const [major, minor = defaultMinor] = Array.isArray(value) ? value : [value];
  return Number.isInteger(major) && typeof minor === "number" ? [major, minor] : null;
}

const compare = (a, b) => a[0] - b[0] || a[1] - b[1];

/** @returns {[number[], number[]] | null} niedrigste und höchste unterstützte Version, null = nicht lesbar */
function supportedRange(pack, lastOldFormat) {
  if (pack.min_format !== undefined || pack.max_format !== undefined) {
    const min = parseFormat(pack.min_format, 0);
    const max = parseFormat(pack.max_format, Infinity);
    return min && max && compare(min, max) <= 0 ? [min, max] : null;
  }
  const old = pack.supported_formats;
  let range = null;
  if (old !== undefined) {
    range = Array.isArray(old) ? old : typeof old === "object" ? [old.min_inclusive, old.max_inclusive] : [old, old];
  } else if (pack.pack_format !== undefined) {
    range = [pack.pack_format, pack.pack_format];
  }
  // Neuere Formate zählt Minecraft nur mit min_format und max_format
  return range && range.every(Number.isInteger) && range[1] <= lastOldFormat
    ? [[range[0], 0], [range[1], 0]] : null;
}

function versionWarning(meta, isData) {
  const { current, lastOld } = isData ? config.packFormats.data : config.packFormats.resource;
  const range = meta && meta.pack ? supportedRange(meta.pack, lastOld) : null;
  if (!range) {
    return t("Die Pack-Version ist nicht lesbar. Das Pack funktioniert vielleicht nicht richtig.");
  }
  if (compare(range[1], current) < 0) {
    return t("Für eine ältere Minecraft-Version gemacht (Format %s, gebraucht wird %s).", range[1][0], current[0]);
  }
  if (compare(current, range[0]) < 0) {
    return t("Für eine neuere Minecraft-Version gemacht (ab Format %s, hier ist es %s).", range[0][0], current[0]);
  }
  return "";
}

// --- Art des Packs

/** Mehr als Texturen: Sounds, Modelle oder Sprachen. */
const RESOURCE_CONTENT = /^(?:[^/]+\/)?assets\/[^/]+\/(?:sounds\/|sounds\.json$|models\/|blockstates\/|items\/|lang\/|optifine\/cem\/)./;
const SOUNDS_FILE = /^(?:[^/]+\/)?assets\/[^/]+\/sounds\.json$/;

/** @returns {Set<string>} alles, was das Pack sein kann: "texture" oder "resource", "data", "shader" */
function detectKinds(names) {
  const kinds = new Set();
  // Manche Shader haben auch eine pack.mcmeta, aber nie assets oder data
  if (!names.some((n) => /^(?:assets|data)\//.test(n)) && names.some((n) => /(?:^|\/)shaders\//.test(n))) {
    return kinds.add("shader");
  }
  if (names.some((n) => /^assets\//.test(n))) {
    kinds.add(names.some((n) => RESOURCE_CONTENT.test(n) || SOUNDS_FILE.test(n)) ? "resource" : "texture");
  }
  if (names.some((n) => /^data\//.test(n))) {
    kinds.add("data");
  }
  return kinds;
}

async function read(file) {
  const stat = await fs.stat(file);
  const source = stat.isDirectory() ? await openFolder(file) : await zip.open(file);
  try {
    const { names } = source;
    const kinds = detectKinds(names);
    const metaFile = await source.read("pack.mcmeta", MAX_META);
    if (!metaFile && !kinds.has("shader")) {
      if (names.some((n) => /^[^/]+\/pack\.mcmeta$/.test(n))) {
        throw new Error(t("Das Pack liegt in einem Unterordner. Entpacke die Datei und füge den inneren Ordner hinzu."));
      }
      throw new Error(t("Das ist kein Pack, die Datei pack.mcmeta fehlt."));
    }
    let meta = null;
    try {
      meta = metaFile && JSON.parse(metaFile.toString("utf8").replace(/^\uFEFF/, ""));
    } catch {
      // bleibt null und führt zur Warnung
    }
    const icon = await source.read("pack.png", MAX_ICON);
    return {
      kinds: [...kinds],
      description: meta && meta.pack ? plainText(meta.pack.description).trim() : "",
      icon: icon ? "data:image/png;base64," + icon.toString("base64") : "",
      resourceWarning: versionWarning(meta, false),
      dataWarning: versionWarning(meta, true),
    };
  } finally {
    await source.close();
  }
}

/** Wie read, aber unveränderte Packs werden nicht noch einmal gelesen. */
async function info(file) {
  const stat = await fs.stat(file);
  const stamp = `${stat.size}|${stat.mtimeMs}`;
  const known = cache.get(file);
  if (known && known.stamp === stamp) {
    return known.info;
  }
  const result = await read(file);
  cache.set(file, { stamp, info: result });
  return result;
}

module.exports = { info, supportedRange, versionWarning, detectKinds, plainText };
