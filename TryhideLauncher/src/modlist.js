// Liste der erkannten Mods mit ihren Modrinth-IDs, gespeichert in %APPDATA%\Tryhide Launcher\mods.json. Dort übersteht
// sie Neustarts und Launcher-Updates. Ob ein Mod installiert ist, entscheidet immer der Mods-Ordner; die Liste sagt nur,
// was die Jars sind. Geht sie verloren, wird sie über die Prüfsummen neu aufgebaut.
const fs = require("fs");
const path = require("path");

let file = null;
let entries = new Map(); // Dateiname → Eintrag

function load(userDataDir) {
  file = path.join(userDataDir, "mods.json");
  entries = new Map();
  try {
    for (const entry of JSON.parse(fs.readFileSync(file, "utf8")).mods) {
      if (entry.fileName && entry.sha512 && entry.projectId && entry.versionId && Array.isArray(entry.dependencies)) {
        entries.set(entry.fileName, entry);
      }
    }
  } catch {
    // Noch keine Liste oder beschädigt
  }
}

function save() {
  if (!file) {
    return;
  }
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file + ".neu", JSON.stringify({ mods: [...entries.values()] }, null, 2));
  fs.renameSync(file + ".neu", file);
}

/** Eintrag zu einer Jar oder null, wenn sie unbekannt ist oder inzwischen eine andere Datei so heißt. */
function find(fileName, sha512) {
  const entry = entries.get(fileName);
  return entry && entry.sha512 === sha512 ? entry : null;
}

function add(newEntries) {
  for (const entry of newEntries) {
    entries.set(entry.fileName, entry);
  }
  if (newEntries.length > 0) {
    save();
  }
}

/** Vergisst Einträge, deren Jar nicht mehr im Mods-Ordner liegt. */
function keepOnly(fileNames) {
  const gone = [...entries.keys()].filter((name) => !fileNames.includes(name));
  gone.forEach((name) => entries.delete(name));
  if (gone.length > 0) {
    save();
  }
}

module.exports = { load, find, add, keepOnly };
