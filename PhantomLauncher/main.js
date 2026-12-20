// Hauptprozess des Launchers von Phantom Client (Stufe 1).
//
// Stufe 1: Der Launcher hält Fabric, Fabric API und den Client aktuell, legt im offiziellen Minecraft Launcher das
// Profil "Phantom Client" an und öffnet ihn. Angemeldet und gestartet wird dort.
// Stufe 2 (nach der Freigabe durch Mojang): eigener Microsoft-Login und direkter Start, siehe README.
const { app, BrowserWindow, ipcMain, dialog, shell } = require("electron");
const fs = require("fs/promises");
const path = require("path");
const config = require("./src/config");
const settings = require("./src/settings");
const mc = require("./src/minecraft");
const github = require("./src/github");
const modrinth = require("./src/modrinth");
const modlist = require("./src/modlist");
const mods = require("./src/mods");
const updater = require("./src/updater");
const packs = require("./src/packs");
const shadermods = require("./src/shadermods");
const importer = require("./src/importer");

let win = null;
let busy = false;

const minecraftDir = () => path.join(app.getPath("appData"), ".minecraft");
const gameDir = () => mc.currentGameDir(minecraftDir());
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
  settings.copyOldFiles(app.getPath("appData"), app.getPath("userData"));
  settings.load(app.getPath("userData"));
  modlist.load(app.getPath("userData"));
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
    return `Entwicklermodus: ${current} wird benutzt.`;
  }
  try {
    const release = await github.latestRelease(s.githubRepo);
    if (release && release.asset) {
      progress(`Client ${release.version} wird geprüft …`, 55);
      const updated = await mc.installClient(modsDir(), release.asset);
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

/**
 * Bringt einen schon installierten Client beim Öffnen auf das neueste Release. Alles andere (erste Installation,
 * selbst gewählte Jars, Umzug des Spielordners) bleibt bei play().
 * @returns {Promise<{updated?: string, pending?: string}>} pending: Version, die erst beim nächsten SPIELEN kommt
 */
async function autoUpdateClient() {
  const s = settings.get();
  const current = await mc.installedClientName(modsDir());
  if (!current || (s.devMode && mc.isDevJar(current))) {
    return {};
  }
  const release = await github.latestRelease(s.githubRepo);
  if (!release || !release.asset || release.asset.name === current) {
    return {};
  }
  if (!mc.isReleaseJar(current)) {
    return { pending: release.version };
  }
  try {
    progress(`Client ${release.version} wird geladen …`, 50);
    await mc.installClient(modsDir(), release.asset);
    return { updated: release.version };
  } catch (error) {
    console.error("Client-Update", error); // z. B. weil Minecraft läuft
    return { pending: release.version };
  } finally {
    progress("Bereit", 0);
  }
}

/** Mitgelieferte Mods. Klappt das nicht, startet das Spiel trotzdem, und beim nächsten SPIELEN kommt ein neuer Versuch. */
async function installDefaultMods(s) {
  progress("Mitgelieferte Mods werden geprüft …", 65);
  try {
    const done = await mods.installDefaults(modsDir(), s.installedDefaults);
    if (done.length > s.installedDefaults.length) {
      settings.set({ installedDefaults: done });
    }
    return "";
  } catch (error) {
    console.error("Mitgelieferte Mods", error);
    return "Xaero's Minimap und World Map ließen sich gerade nicht laden.";
  }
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

  progress("Neueste Client-Version wird gesucht …", 50);
  const notes = [await updateClient(s), await installDefaultMods(s)];

  progress("Profil im Minecraft Launcher wird geprüft …", 80);
  if (await mc.profileNeedsUpdate(minecraftDir(), gameDir(), s.ramGb)) {
    if (await mc.officialLauncherRunning()) {
      throw new Error("Bitte schließ zuerst den Minecraft Launcher, damit das Profil "
        + `„${config.profileName}“ gespeichert werden kann. Dann noch einmal auf Spielen.`);
    }
    await mc.writeProfile(minecraftDir(), s.ramGb, iconDataUri());
  }

  progress("Minecraft Launcher wird geöffnet …", 95);
  const opened = mc.openOfficialLauncher(s.launcherPath);
  progress(opened
    ? `Wähle im Minecraft Launcher „${config.profileName}“ und klick dort auf Spielen.`
    : `Öffne den Minecraft Launcher und wähle „${config.profileName}“.`, 100);
  return { ok: true, note: notes.filter(Boolean).join(" ") };
}

// ---------------------------------------------------------------------------------------------------------------
// Verbindung zur Oberfläche
// ---------------------------------------------------------------------------------------------------------------

ipcMain.handle("state", async () => ({
  settings: settings.get(),
  launcherVersion: app.getVersion(),
  minecraftVersion: config.minecraftVersion,
  profileName: config.profileName,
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

ipcMain.handle("client:update", () => exclusive(autoUpdateClient));

ipcMain.handle("mods:list", () => mods.list(modsDir()));
ipcMain.handle("mods:search", (_event, query, offset) => answer(() =>
  modrinth.search(String(query || "").slice(0, 100), Number.isInteger(offset) && offset > 0 ? offset : 0)));

ipcMain.handle("mods:install", (_event, projectId) => exclusive(async () => {
  if (projectId === shadermods.IRIS_PROJECT) {
    return shadermods.setIris(modsDir(), true); // sucht auch die passende Sodium-Version aus
  }
  const { titles, external } = await mods.install(modsDir(), String(projectId));
  const [title, ...others] = titles;
  return {
    message: `${title} wurde installiert${others.length > 0 ? `, dazu ${others.join(", ")}` : ""}.`
      + (external.length > 0 ? ` Fehlt noch, nicht auf Modrinth: ${external.join(", ")}.` : ""),
  };
}));

ipcMain.handle("mods:updates", () => answer(async () => ({ updates: await mods.updates(modsDir()) })));

ipcMain.handle("mods:update", (_event, fileName, versionId) => exclusive(async () => {
  const { titles } = await mods.update(modsDir(), String(fileName), String(versionId));
  const [title, ...others] = titles;
  return { message: `${title} wurde aktualisiert${others.length > 0 ? `, neu dazu ${others.join(", ")}` : ""}.` };
}));

ipcMain.handle("mods:remove", (_event, fileName, force) =>
  exclusive(() => mods.remove(modsDir(), String(fileName), force === true)));

ipcMain.handle("mods:add", (_event, files) => exclusive(() => mods.addLocal(modsDir(), pathList(files))));

ipcMain.handle("mods:pick", async () => {
  const files = await pickFiles("Mods hinzufügen", false, [{ name: "Fabric-Mod", extensions: ["jar"] }]);
  return files.length === 0 ? { ok: true } : exclusive(() => mods.addLocal(modsDir(), files));
});

// --- Packs

const pathList = (files) => (Array.isArray(files) ? files : [])
  .filter((f) => typeof f === "string" && path.isAbsolute(f)).slice(0, 100);

async function pickFiles(title, folders, filters) {
  const result = await dialog.showOpenDialog(win, {
    title, filters, properties: [folders ? "openDirectory" : "openFile", "multiSelections"],
  });
  return result.canceled ? [] : result.filePaths;
}

/** Die Welt kommt als Ordnername, "" ist die Sammlung. */
const worldOf = (world) => String(world || packs.LIBRARY);

ipcMain.handle("packs:worlds", () => answer(async () => ({ worlds: await packs.worlds(gameDir()) })));
ipcMain.handle("packs:list", (_event, kind, world) => answer(() => packs.list(gameDir(), kind, worldOf(world))));
ipcMain.handle("packs:enable", (_event, kind, world, name, on) =>
  exclusive(() => packs.setEnabled(gameDir(), kind, worldOf(world), name, on === true)));
ipcMain.handle("packs:move", (_event, kind, world, name, direction) =>
  exclusive(() => packs.move(gameDir(), kind, worldOf(world), name, direction)));
ipcMain.handle("packs:auto", (_event, world, name, on) =>
  exclusive(() => packs.setAuto(gameDir(), worldOf(world), name, on === true)));
ipcMain.handle("packs:remove", (_event, kind, world, name) =>
  exclusive(() => packs.remove(gameDir(), kind, worldOf(world), name, (file) => shell.trashItem(file))));
ipcMain.handle("packs:from-library", (_event, world, name) =>
  exclusive(() => packs.addFromLibrary(gameDir(), worldOf(world), name)));
ipcMain.handle("packs:add", (_event, kind, world, files) =>
  exclusive(() => packs.add(gameDir(), kind, worldOf(world), pathList(files))));

ipcMain.handle("packs:pick", async (_event, kind, world, folders) => {
  const files = await pickFiles("Packs hinzufügen", folders === true,
    folders === true ? [] : [{ name: "Pack", extensions: ["zip"] }]);
  return files.length === 0 ? { ok: true } : exclusive(() => packs.add(gameDir(), kind, worldOf(world), files));
});

async function openFolder(dir) {
  await fs.mkdir(dir, { recursive: true });
  await shell.openPath(dir);
}

ipcMain.handle("packs:folder", (_event, kind, world) =>
  answer(() => openFolder(packs.folder(gameDir(), kind, worldOf(world)))));
ipcMain.handle("screenshots:open", () => answer(() => openFolder(path.join(gameDir(), "screenshots"))));

ipcMain.handle("shadermods:state", () => answer(() => shadermods.state(modsDir())));
ipcMain.handle("shadermods:iris", (_event, on) => exclusive(() => shadermods.setIris(modsDir(), on === true)));
ipcMain.handle("shadermods:sodium", (_event, on) => exclusive(() => shadermods.setSodium(modsDir(), on === true)));

ipcMain.handle("import", () => exclusive(() => {
  if (path.resolve(gameDir()) === path.resolve(minecraftDir())) {
    throw new Error("Der Client benutzt schon die normale .minecraft, es gibt nichts zu übernehmen.");
  }
  return importer.importAll(minecraftDir(), gameDir());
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

ipcMain.handle("folder:open", () => answer(() => openFolder(modsDir())));

ipcMain.handle("link:open", (_event, url) => {
  const allowed = ["https://github.com/", "https://modrinth.com/mod/"];
  if (typeof url === "string" && allowed.some((prefix) => url.startsWith(prefix))) {
    return shell.openExternal(url);
  }
  return null;
});

ipcMain.on("window:minimize", () => win && win.minimize());
ipcMain.on("window:close", () => win && win.close());
