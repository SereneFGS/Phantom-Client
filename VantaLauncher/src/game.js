// Läuft Minecraft gerade mit unserem Spielordner? Dann würde es options.txt und iris.properties beim Beenden mit dem
// alten Stand überschreiben.
const { execFile } = require("child_process");
const path = require("path");
const { t } = require("./lang");

function isRunning(gameDir) {
  if (process.platform !== "win32") {
    return Promise.resolve(false);
  }
  const command = "Get-CimInstance Win32_Process -Filter \"Name='javaw.exe' OR Name='java.exe'\""
    + " | ForEach-Object { $_.CommandLine }";
  const wanted = path.resolve(gameDir).toLowerCase();
  return new Promise((resolve) => {
    execFile("powershell.exe", ["-NoProfile", "-NonInteractive", "-Command", command], { windowsHide: true },
      (error, stdout) => resolve(!error && stdout.toLowerCase().split(/\r?\n/).some((line) => {
        const at = line.indexOf(wanted);
        // Danach muss der Pfad zu Ende sein, sonst wäre es ein anderer Ordner mit längerem Namen
        return at >= 0 && /^(["\s]|$)/.test(line.slice(at + wanted.length));
      })));
  });
}

async function requireClosed(gameDir) {
  if (await isRunning(gameDir)) {
    throw new Error(t("Minecraft läuft gerade. Schließ es zuerst oder wechsle die Packs im Spiel (Rechts-Shift → Packs)."));
  }
}

module.exports = { isRunning, requireClosed };
