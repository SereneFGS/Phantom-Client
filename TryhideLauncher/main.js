// Hauptprozess des Tryhide Launchers (Stufe 1).
//
// Stufe 1: Der Launcher hält Fabric, Fabric API und den Client aktuell, legt im offiziellen Minecraft Launcher das
// Profil "Tryhide Client" an und öffnet ihn. Angemeldet und gestartet wird dort.
// Stufe 2 (nach der Freigabe durch Mojang): eigener Microsoft-Login und direkter Start, siehe README.
const { app, BrowserWindow, ipcMain, dialog, shell } = require("electron");
const fs = require("fs/promises");
const path = require("path");
const config = require("./src/config");
const settings = require("./src/settings");
const mc = require("./src/minecraft");
const github = require("./src/github");
const modrinth = require("./src/modrinth");
const mods = require("./src/mods");
const updater = require("./src/updater");

let win = null;
let busy = false;

const minecraftDir = () => path.join(app.getPath("appData"), ".minecraft");
const gameDir = () => path.join(minecraftDir(), config.gameDirName);
const modsDir = () => path.join(gameDir(), "mods");

function iconDataUri() {
  const png = require("fs").readFileSync(path.join(__dirname, "assets", "icon-128.png"));
  return "data:image/png;base64," + png.toString("base64");
}

function createWindow() {
  win = new BrowserWindow({
    width: 1040,
    height: 640,
    minWidth: 900,
    minHeight: 560,
    frame: false,
    backgroundColor: "#0b0b10",
    show: false,
    icon: path.join(__dirname, "assets", "icon.png"),
    webPreferences: {
      preload: path.join(__dirname, "preload.js"),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });
  win.webContents.setUserAgent(config.userAgent); // für die Mod-Symbole von Modrinth
  win.loadFile(path.join(__dirname, "renderer", "index.html"));
  win.once("ready-to-show", () => win.show());
  win.webContents.setWindowOpenHandler(() => ({ action: "deny" }));
  win.webContents.on("will-navigate", (event) => event.preventDefault());
}

app.whenReady().then(() => {
  settings.load(app.getPath("userData"));
  createWindow();
  updater.start((version) => {
    if (win && !win.isDestroyed()) {
      win.webContents.send("update:ready", version);
    }
  });
});

app.on("window-all-closed", () => app.quit());

function progress(text, percent) {
  if (win && !win.isDestroyed()) {
    win.webContents.send("progress", { text, percent });
  }
}

// ---------------------------------------------------------------------------------------------------------------
// Spielen
// ---------------------------------------------------------------------------------------------------------------

async function updateClient(s) {
  const current = await mc.selectClient(modsDir(), s.devMode);
  if (s.devMode && current && mc.isDevJar(current)) {
    settings.set({ installedClientVersion: "lokal" });
    return `Entwicklermodus: ${current} wird benutzt.`;
  }
  try {
    const release = await github.latestRelease(s.githubRepo);
    if (release && release.asset) {
      progress(`Client ${release.version} wird geprüft …`, 55);
      const updated = await mc.installClient(modsDir(), release.asset);
      settings.set({ installedClientVersion: release.version });
      return updated ? `Client ${release.version} wurde installiert.` : "";
    }
  } catch (error) {
    if (current) {
      return "GitHub ist gerade nicht erreichbar, der installierte Client wird benutzt.";
    }
    if (await mc.installedClientName(modsDir())) {
      throw new Error("Das Release ist gerade nicht ladbar, und im Mods-Ordner liegt nur eine Dev-Jar. "
        + "Versuch es später noch einmal oder schalte den Entwicklermodus ein.");
    }
    throw error;
  }
  if (current) {
    return "";
  }
  throw new Error("Kein Client gefunden. Lege auf GitHub ein Release mit der Jar an "
    + "oder wähle die Jar unter Einstellungen aus.");
}

/** Lädt die eingeschalteten Zusatz-Mods und entfernt die ausgeschalteten. Fehler verhindern das Spielen nicht. */
async function updateExtraMods(s) {
  const failed = [];
  for (const mod of config.extraMods) {
    try {
      if (s[mod.setting]) {
        progress(`${mod.name} wird geprüft …`, 40);
        await mc.installModrinthMod(modsDir(), mod);
      } else {
        await mc.removeMod(modsDir(), mod);
      }
    } catch (error) {
      console.error(mod.name, error);
      failed.push(mod.name);
    }
  }
  return failed.length > 0 ? `Nicht aktualisiert: ${failed.join(", ")}.` : "";
}

async function play() {
  const s = settings.get();
  if (!(await mc.exists(minecraftDir()))) {
    throw new Error("Kein Minecraft-Ordner gefunden. Starte einmal den offiziellen Minecraft Launcher "
      + "und melde dich an.");
  }
  await fs.mkdir(modsDir(), { recursive: true });

  progress("Fabric wird geprüft …", 10);
  await mc.installFabric(minecraftDir());

  progress("Fabric API wird geprüft …", 30);
  await mc.installFabricApi(modsDir());

  const modsNote = await updateExtraMods(s);

  progress("Neueste Client-Version wird gesucht …", 50);
  const clientNote = await updateClient(s);
  const note = [modsNote, clientNote].filter(Boolean).join(" ");

  progress("Profil im Minecraft Launcher wird geprüft …", 80);
  if (await mc.profileNeedsUpdate(minecraftDir(), gameDir(), s.ramGb)) {
    if (await mc.officialLauncherRunning()) {
      throw new Error("Bitte schließ zuerst den Minecraft Launcher, damit das Profil "
        + `„${config.profileName}“ gespeichert werden kann. Dann noch einmal auf Spielen.`);
    }
    await mc.writeProfile(minecraftDir(), gameDir(), s.ramGb, iconDataUri());
  }

  progress("Minecraft Launcher wird geöffnet …", 95);
  const opened = mc.openOfficialLauncher(s.launcherPath);
  progress(opened
    ? `Wähle im Minecraft Launcher „${config.profileName}“ und klick dort auf Spielen.`
    : `Öffne den Minecraft Launcher und wähle „${config.profileName}“.`, 100);
  return { ok: true, note };
}

// ---------------------------------------------------------------------------------------------------------------
// Verbindung zur Oberfläche
// ---------------------------------------------------------------------------------------------------------------

ipcMain.handle("state", async () => ({
  settings: settings.get(),
  launcherVersion: app.getVersion(),
  minecraftVersion: config.minecraftVersion,
  profileName: config.profileName,
  extraMods: config.extraMods.map((mod) => ({
    setting: mod.setting,
    name: mod.name,
    url: `https://modrinth.com/mod/${mod.slug}`,
  })),
  minecraftFound: await mc.exists(minecraftDir()),
  installedClient: await mc.installedClientName(modsDir()),
}));

ipcMain.handle("release", async () => {
  try {
    return { ok: true, release: await github.latestRelease(settings.get().githubRepo) };
  } catch (error) {
    return { ok: false, error: error.message };
  }
});

/** Fehler als { ok: false, error } an die Oberfläche geben. */
async function answer(action) {
  try {
    return { ok: true, ...(await action()) };
  } catch (error) {
    // fetch meldet ohne Internet nur "fetch failed"
    return { ok: false, error: error.message === "fetch failed" ? "Keine Verbindung zum Internet." : error.message };
  }
}

/** Wie answer, aber nie zwei Aktionen gleichzeitig am Mods-Ordner. */
async function exclusive(action) {
  if (busy) {
    return { ok: false, error: "Es läuft schon etwas, einen Moment …" };
  }
  busy = true;
  try {
    return await answer(action);
  } finally {
    busy = false;
  }
}

ipcMain.handle("play", async () => {
  const result = await exclusive(play);
  if (!result.ok) {
    progress("", 0);
  }
  return result;
});

/** Die Schalter in den Einstellungen mitziehen, sonst macht das nächste Spielen die Änderung rückgängig. */
function syncExtraMods(fileNames, enabled) {
  for (const mod of config.extraMods) {
    if (fileNames.some((name) => mod.jarPattern.test(name))) {
      settings.set({ [mod.setting]: enabled });
    }
  }
}

ipcMain.handle("mods:list", () => mods.list(modsDir()));
ipcMain.handle("mods:recommended", () => answer(async () => ({ mods: await mods.recommended() })));
ipcMain.handle("mods:search", (_event, query, offset) => answer(() =>
  modrinth.search(String(query || "").slice(0, 100), Number.isInteger(offset) && offset > 0 ? offset : 0)));

ipcMain.handle("mods:install", (_event, projectId) => exclusive(async () => {
  const { titles, files, external } = await mods.install(modsDir(), String(projectId));
  syncExtraMods(files, true);
  const [title, ...others] = titles;
  return {
    message: `${title} wurde installiert${others.length > 0 ? `, dazu ${others.join(", ")}` : ""}.`
      + (external.length > 0 ? ` Fehlt noch, nicht auf Modrinth: ${external.join(", ")}.` : ""),
  };
}));

ipcMain.handle("mods:remove", (_event, fileName, force) => exclusive(async () => {
  const result = await mods.remove(modsDir(), String(fileName), force === true);
  if (!result.confirm) {
    syncExtraMods([String(fileName)], false);
  }
  return result;
}));

ipcMain.handle("update:version", () => updater.ready());

ipcMain.handle("update:install", () => {
  if (busy) {
    return { ok: false, error: "Es läuft noch etwas. Versuch es gleich noch einmal." };
  }
  updater.installNow();
  return { ok: true };
});

ipcMain.handle("settings:save", (_event, changes) => settings.set(changes || {}));

ipcMain.handle("jar:pick", async () => {
  const result = await dialog.showOpenDialog(win, {
    title: "Client-Jar auswählen",
    filters: [{ name: "Java-Archiv", extensions: ["jar"] }],
    properties: ["openFile"],
  });
  if (result.canceled || result.filePaths.length === 0) {
    return { ok: false };
  }
  const name = await mc.installLocalJar(modsDir(), result.filePaths[0]);
  settings.set({ installedClientVersion: "lokal" });
  const replaced = mc.isDevJar(name) && !settings.get().devMode;
  return { ok: true, name, hint: replaced ? "Ohne Entwicklermodus wird sie beim Spielen durch das Release ersetzt." : "" };
});

ipcMain.handle("launcher:pick", async () => {
  const result = await dialog.showOpenDialog(win, {
    title: "MinecraftLauncher.exe auswählen",
    filters: [{ name: "Programm", extensions: ["exe"] }],
    properties: ["openFile"],
  });
  if (result.canceled || result.filePaths.length === 0) {
    return settings.get();
  }
  return settings.set({ launcherPath: result.filePaths[0] });
});

ipcMain.handle("folder:open", async () => {
  await fs.mkdir(modsDir(), { recursive: true });
  return shell.openPath(modsDir());
});

ipcMain.handle("link:open", (_event, url) => {
  const allowed = ["https://github.com/", "https://modrinth.com/mod/"];
  if (typeof url === "string" && allowed.some((prefix) => url.startsWith(prefix))) {
    return shell.openExternal(url);
  }
  return null;
});

ipcMain.on("window:minimize", () => win && win.minimize());
ipcMain.on("window:close", () => win && win.close());
