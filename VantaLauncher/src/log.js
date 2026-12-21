// Schreibt alle Fehler zusätzlich in launcher.log, damit man nach einem Problem nachsehen kann, was los war.
const fs = require("fs");
const path = require("path");
const util = require("util");

const MAX_SIZE = 512 * 1024;
let file = null;

function write(...parts) {
  if (!file) {
    return;
  }
  try {
    fs.appendFileSync(file, `[${new Date().toISOString()}] ${util.format(...parts)}\n`);
  } catch {
    // kein Platz oder keine Rechte: ohne Log weitermachen
  }
}

/** Ab hier landet jedes console.error auch in der Datei. Eine zu große Datei wird zu launcher.old.log. */
function start(userDataDir) {
  file = path.join(userDataDir, "launcher.log");
  try {
    fs.mkdirSync(userDataDir, { recursive: true });
    if (fs.existsSync(file) && fs.statSync(file).size > MAX_SIZE) {
      fs.renameSync(file, path.join(userDataDir, "launcher.old.log"));
    }
  } catch {
    // dann wird einfach weiter angehängt
  }
  const original = console.error;
  console.error = (...parts) => {
    original(...parts);
    write(...parts);
  };
}

module.exports = { start, path: () => file };
