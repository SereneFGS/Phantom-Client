// Liest aus einer Mod-Jar, was sie ist: die fabric.mod.json mit ID, Version und Abhängigkeiten.
const fs = require("fs/promises");
const path = require("path");
const zip = require("./zip");

const cache = new Map(); // Pfad → { stamp, info }

/** @returns {Promise<{id: string, version: string, depends: object, breaks: object, provides: string[],
 *   nested: string[]} | null>} null = kein Fabric-Mod */
async function read(file) {
  const stat = await fs.stat(file);
  const stamp = `${stat.size}|${stat.mtimeMs}`;
  const known = cache.get(file);
  if (known && known.stamp === stamp) {
    return known.info;
  }
  let info = null;
  let jar = null;
  try {
    jar = await zip.open(file);
    const content = await jar.read("fabric.mod.json", 1024 * 1024);
    // Manche Mods haben echte Zeilenumbrüche in Texten, das ist streng genommen kein JSON
    const mod = content && JSON.parse(content.toString("utf8").replace(/^\uFEFF/, "").replace(/[\r\n\t]+/g, " "));
    if (mod && typeof mod.id === "string") {
      info = { id: mod.id, version: String(mod.version || ""), depends: mod.depends || {}, breaks: mod.breaks || {},
        provides: Array.isArray(mod.provides) ? mod.provides : [],
        nested: (Array.isArray(mod.jars) ? mod.jars : []).map((jar) => String(jar.file)) };
    }
  } catch {
    // keine lesbare Jar
  } finally {
    if (jar) {
      await jar.close();
    }
  }
  cache.set(file, { stamp, info });
  return info;
}

/** Endungen ausgeschalteter Jars. ".aus" stammt aus älteren Versionen des Launchers und zählt weiter. */
const OFF_SUFFIXES = [".disabled", ".aus"];

/** Dateiname, den die Jar eingeschaltet hat. */
const activeName = (fileName) => fileName.replace(/(\.jar)\.(?:disabled|aus)$/i, "$1");

/** Alle ausgeschalteten Jars mit ihren Angaben. activeName: So heißt die Datei eingeschaltet. */
async function readOff(modsDir) {
  const lists = await Promise.all(OFF_SUFFIXES.map((suffix) => readAll(modsDir, suffix)));
  return lists.flat().map((jar) => ({ ...jar, activeName: activeName(jar.fileName) }));
}

/** Alle Jars im Ordner mit ihren Angaben. suffix: "" für aktive, sonst eine Endung aus OFF_SUFFIXES. */
async function readAll(modsDir, suffix = "") {
  let names = [];
  try {
    names = await fs.readdir(modsDir);
  } catch (error) {
    if (error.code !== "ENOENT") {
      throw error;
    }
  }
  const result = [];
  for (const fileName of names.filter((n) => n.toLowerCase().endsWith(".jar" + suffix))) {
    const info = await read(path.join(modsDir, fileName));
    if (info) {
      result.push({ fileName, ...info });
    }
  }
  return result;
}

function compareVersions(a, b) {
  const numbers = (v) => v.split(/[+-]/)[0].split(".").map((n) => parseInt(n, 10) || 0);
  const [x, y] = [numbers(a), numbers(b)];
  for (let i = 0; i < Math.max(x.length, y.length); i++) {
    if ((x[i] || 0) !== (y[i] || 0)) {
      return (x[i] || 0) - (y[i] || 0);
    }
  }
  return 0;
}

/** Trifft eine Versionsangabe aus "breaks" zu? Kennt *, <, <=, >, >= und genaue Versionen. */
function matches(version, predicate) {
  if (Array.isArray(predicate)) {
    return predicate.some((p) => matches(version, p));
  }
  return String(predicate).trim().split(/\s+/).every((part) => {
    const [, operator, wanted] = /^(<=|>=|<|>|=)?(.*)$/.exec(part);
    if (wanted === "*") {
      return true;
    }
    const order = compareVersions(version, wanted);
    return { "<=": order <= 0, ">=": order >= 0, "<": order < 0, ">": order > 0 }[operator] ?? order === 0;
  });
}

/** Verbietet einer der beiden Mods den anderen? */
function conflict(a, b) {
  return (Object.hasOwn(a.breaks, b.id) && matches(b.version, a.breaks[b.id]))
    || (Object.hasOwn(b.breaks, a.id) && matches(a.version, b.breaks[a.id]));
}

module.exports = { activeName, read, readAll, readOff, matches, conflict };
