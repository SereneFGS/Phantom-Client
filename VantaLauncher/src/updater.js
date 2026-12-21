// Automatische Updates des Launchers über die GitHub-Releases. Woher sie kommen, steht in package.json unter
// build.publish. electron-updater liest dort latest.yml und prüft den Installer gegen die Prüfsumme darin.
const { app } = require("electron");
const { autoUpdater } = require("electron-updater");

let readyVersion = null;

/**
 * Sucht einmal nach einer neuen Version und lädt sie im Hintergrund. Fehler (z. B. kein Internet) stören nicht, der
 * nächste Start versucht es wieder.
 * @param {(version: string) => void} onReady wird aufgerufen, wenn das Update fertig geladen ist
 */
async function start(onReady) {
  if (!app.isPackaged) {
    return; // npm start: nichts zu aktualisieren
  }
  autoUpdater.autoDownload = true;
  autoUpdater.autoInstallOnAppQuit = true; // "Später" installiert beim Schließen
  autoUpdater.on("error", (error) => console.error("Update", error));
  autoUpdater.on("update-downloaded", ({ version }) => {
    readyVersion = version;
    onReady(version);
  });
  try {
    await autoUpdater.checkForUpdates();
  } catch {
    // steht schon im error-Ereignis
  }
}

/** Version des fertig geladenen Updates oder null. */
function ready() {
  return readyVersion;
}

/** Beendet den Launcher, installiert ohne Nachfragen und startet ihn neu. */
function installNow() {
  autoUpdater.quitAndInstall(true, true);
}

module.exports = { start, ready, installNow };
