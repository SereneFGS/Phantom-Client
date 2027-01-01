// Automatische Updates des Launchers über die GitHub-Releases. Ob es eine neue Version gibt, sagt github.js. Erst dann
// liest electron-updater die latest.yml aus genau diesem Release und prüft den Installer gegen die Prüfsumme darin.
const { app } = require("electron");
const { autoUpdater } = require("electron-updater");
const config = require("./config");
const github = require("./github");

let readyVersion = null;

/** Ist die Version a neuer als b? Beide wie "1.0.20". */
function isNewer(a, b) {
  return a.localeCompare(b, "en", { numeric: true }) > 0;
}

/**
 * Sucht einmal nach einer neuen Version und lädt sie im Hintergrund. Fehler (z. B. kein Internet) stören nicht, der
 * nächste Start versucht es wieder.
 * @param {(version: string) => void} onReady wird aufgerufen, wenn das Update fertig geladen ist
 */
async function start(onReady) {
  if (!app.isPackaged) {
    return; // npm start: nichts zu aktualisieren
  }
  const { release } = await github.latestRelease(config.defaultGithubRepo);
  const version = release ? release.version.replace(/^v/, "") : "";
  if (!version || !isNewer(version, app.getVersion())) {
    return;
  }
  autoUpdater.setFeedURL({
    provider: "generic",
    url: github.releaseFolder(config.defaultGithubRepo, version),
    useMultipleRangeRequest: false, // kann GitHub nicht
  });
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
