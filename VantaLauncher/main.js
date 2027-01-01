// Hauptprozess des Launchers von Vanta Client (Stufe 1).
//
// Stufe 1: Der Launcher hält Fabric, Fabric API und den Client aktuell, legt im offiziellen Minecraft Launcher das
// Profil "Vanta Client" an und öffnet ihn. Angemeldet und gestartet wird dort.
// Stufe 2 (nach der Freigabe durch Mojang): eigener Microsoft-Login und direkter Start, siehe README.
const { app, BrowserWindow, ipcMain, dialog, shell } = require("electron");
const fs = require("fs/promises");
const os = require("os");
const path = require("path");
const config = require("./src/config");
const { clock, t, current: currentLanguage } = require("./src/lang");
const check = require("./src/check");
const defaults = require("./src/defaults");
const { explain } = require("./src/errors");
const log = require("./src/log");
const net = require("./src/net");
const settings = require("./src/settings");
const mc = require("./src/minecraft");
const github = require("./src/github");
const modrinth = require("./src/modrinth");
const modlist = require("./src/modlist");
const mods = require("./src/mods");
const modswitch = require("./src/modswitch");
const game = require("./src/game");
const updater = require("./src/updater");
const packs = require("./src/packs");
const packstore = require("./src/packstore");
const shadermods = require("./src/shadermods");
const importer = require("./src/importer");

/** So startet der Client im Spiel den Launcher, wenn er neu gestartet werden will. */
const RESTART_FLAG = "--restart-game";

let win = null;
let busy = false;
let restartWanted = process.argv.includes(RESTART_FLAG);

// Nur ein Launcher gleichzeitig, zwei würden sich am Mods-Ordner in die Quere kommen
if (!app.requestSingleInstanceLock()) {
  app.exit();
}
app.on("second-instance", (_event, argv) => {
  if (!win || win.isDestroyed()) {
    return;
  }
  if (win.isMinimized()) {
    win.restore();
  }
  win.focus();
  if (argv.includes(RESTART_FLAG)) {
    restartWanted = true;
    win.webContents.send("restart");
  }
});

const minecraftDir = () => path.join(app.getPath("appData"), ".minecraft");
const gameDir = () => mc.currentGameDir(minecraftDir());
const modsDir = () => path.join(gameDir(), "mods");

function iconDataUri() {
  const png = require("fs").readFileSync(path.join(__dirname, "assets", "icon-128.png"));
  return "data:image/png;base64," + png.toString("base64");
}

function createWindow() {
  win = new BrowserWindow({
    width: 1080,
    height: 660,
    minWidth: 940,
    minHeight: 560,
    frame: false,
    backgroundColor: "#050505",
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
  win.webContents.on("render-process-gone", (_event, details) => {
    console.error("Oberfläche abgestürzt", details);
    if (details.reason !== "clean-exit" && !win.isDestroyed()) {
      win.reload();
    }
  });
}

/** Unerwartete Fehler beenden den Launcher nicht, sie kommen ins Log und als Hinweis ins Fenster. */
function reportCrash(error) {
  const known = error instanceof Error ? error : new Error(String(error));
  console.error("Unerwarteter Fehler", known);
  if (win && !win.isDestroyed()) {
    win.webContents.send("error", explain(known));
  }
}

process.on("uncaughtException", reportCrash);
process.on("unhandledRejection", reportCrash);

app.whenReady().then(() => {
  log.start(app.getPath("userData"));
  net.setProgressListener(downloadProgress);
  settings.copyOldFiles(app.getPath("appData"), app.getPath("userData"));
  settings.load(app.getPath("userData"));
  modlist.load(app.getPath("userData"));
  github.load(app.getPath("userData"));
  createWindow();
  modswitch.rememberLauncher(gameDir(), process.execPath, app.isPackaged ? [] : [app.getAppPath()]);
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

/** Ladebalken zu jedem Download. Der Anzeigename kommt von dem, der die Datei lädt. */
function downloadProgress(name, received, total) {
  const mb = (bytes) => (bytes / 1024 / 1024).toLocaleString(currentLanguage().language, { minimumFractionDigits: 1, maximumFractionDigits: 1 });
  const text = total > 0
    ? t("%s wird geladen: %s von %s MB", name, mb(received), mb(total))
    : t("%s wird geladen: %s MB", name, mb(received));
  if (win && !win.isDestroyed()) {
    win.webContents.send("progress", { text, percent: total > 0 ? received / total * 100 : 100, download: true });
  }
}

// ---------------------------------------------------------------------------------------------------------------
// Spielen
// ---------------------------------------------------------------------------------------------------------------

/** Kurzer Hinweis, warum der installierte Client ohne Update startet. */
function withoutUpdate(error) {
  return error.limited && error.retryAt
    ? t("GitHub-Limit erreicht, ab %s geht es wieder. Der installierte Client wird benutzt.", clock(error.retryAt))
    : t("GitHub ist gerade nicht erreichbar, der installierte Client wird benutzt.");
}

async function updateClient(s) {
  const current = await mc.selectClient(modsDir(), s.devMode);
  if (s.devMode && current && mc.isDevJar(current)) {
    return t("Entwicklermodus: %s wird benutzt.", current);
  }
  try {
    const { release, error } = await github.latestRelease(s.githubRepo, { needed: !current });
    if (error && current) {
      return withoutUpdate(error);
    }
    if (release && release.asset) {
      progress(t("Client %s wird geprüft …", release.version), 55);
      const updated = await mc.installClient(modsDir(), release.asset);
      return updated ? t("Client %s wurde installiert.", release.version) : "";
    }
    if (error) {
      throw error;
    }
  } catch (error) {
    if (current) {
      console.error("Client-Update", error);
      return withoutUpdate(error);
    }
    if (await mc.installedClientName(modsDir())) {
      throw new Error(t("Das Release ist gerade nicht ladbar, und im Mods-Ordner liegt nur eine Dev-Jar. Versuch es später noch einmal oder schalte den Entwicklermodus ein."));
    }
    throw error;
  }
  if (current) {
    return "";
  }
  throw new Error(t("Kein Client gefunden. Lege auf GitHub ein Release mit der Jar an oder wähle die Jar unter Einstellungen aus."));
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
  const { release, error: unreachable } = await github.latestRelease(s.githubRepo);
  if (!release || !release.asset || release.asset.name === current) {
    return {};
  }
  if (unreachable || !mc.isReleaseJar(current)) {
    return { pending: release.version };
  }
  try {
    progress(t("Client %s wird geladen …", release.version), 50);
    await mc.installClient(modsDir(), release.asset);
    return { updated: release.version };
  } catch (error) {
    console.error("Client-Update", error); // z. B. weil Minecraft läuft
    return { pending: release.version };
  } finally {
    progress(t("Bereit"), 0);
  }
}

/** Mitgelieferte Mods. Klappt das nicht, startet das Spiel trotzdem, und beim nächsten SPIELEN kommt ein neuer Versuch. */
async function installDefaultMods(s) {
  progress(t("Mitgelieferte Mods werden geprüft …"), 65);
  try {
    const { done, notes } = await defaults.install(modsDir(), s.installedDefaults);
    settings.set({ installedDefaults: done });
    return notes.join(" ");
  } catch (error) {
    console.error("Mitgelieferte Mods", error);
    return t("Die mitgelieferten Mods ließen sich gerade nicht laden.");
  }
}

async function play() {
  const s = settings.get();
  if (!(await mc.exists(minecraftDir()))) {
    throw new Error(t("Kein Minecraft-Ordner gefunden. Starte einmal den offiziellen Minecraft Launcher und melde dich an."));
  }
  await fs.mkdir(modsDir(), { recursive: true });
  await modswitch.rememberLauncher(gameDir(), process.execPath, app.isPackaged ? [] : [app.getAppPath()]);

  progress(t("Mods werden umgeschaltet …"), 5);
  const switched = await modswitch.applyPending(modsDir(), gameDir());

  progress(t("Fabric wird geprüft …"), 10);
  await mc.installFabric(minecraftDir());

  progress(t("Fabric API wird geprüft …"), 30);
  await mc.installFabricApi(modsDir());

  progress(t("Neueste Client-Version wird gesucht …"), 50);
  const notes = [switched, await updateClient(s), await installDefaultMods(s)];

  progress(t("Profil im Minecraft Launcher wird geprüft …"), 80);
  if (await mc.profileNeedsUpdate(minecraftDir(), gameDir(), s)) {
    if (await mc.officialLauncherRunning()) {
      throw new Error(t("Bitte schließ zuerst den Minecraft Launcher, damit das Profil „%s“ gespeichert werden kann. Dann noch einmal auf Spielen.", config.profileName));
    }
    await mc.writeProfile(minecraftDir(), s, iconDataUri());
  }

  progress(t("Minecraft Launcher wird geöffnet …"), 95);
  const opened = mc.openOfficialLauncher(s.launcherPath);
  progress(opened
    ? t("Wähle im Minecraft Launcher „%s“ und klick dort auf Spielen.", config.profileName)
    : t("Kein Minecraft Launcher gefunden. Öffne ihn selbst und wähle „%s“.", config.profileName), 100);
  return { ok: true, note: notes.filter(Boolean).join(" ") };
}

// ---------------------------------------------------------------------------------------------------------------
// Verbindung zur Oberfläche
// ---------------------------------------------------------------------------------------------------------------

ipcMain.handle("language", () => currentLanguage());

ipcMain.handle("state", async () => ({
  // Windows und andere Programme brauchen auch Platz
  maxRamGb: Math.max(4, Math.min(16, Math.round(os.totalmem() / 1024 ** 3) - 4)),
  totalRamGb: Math.round(os.totalmem() / 1024 ** 3),
  settings: settings.get(),
  launcherVersion: app.getVersion(),
  minecraftVersion: config.minecraftVersion,
  profileName: config.profileName,
  minecraftFound: await mc.exists(minecraftDir()),
  installedClient: await mc.installedClientName(modsDir()),
}));

/** hint: Warum gerade nicht nach Neuem gesucht werden konnte. release ist dann das zuletzt bekannte oder fehlt. */
ipcMain.handle("release", async (_event, fresh) => {
  const { release, error } = await github.latestRelease(settings.get().githubRepo, { fresh: fresh === true });
  if (!error) {
    return { release, hint: "" };
  }
  return { release, hint: error.limited && error.retryAt
    ? t("GitHub-Limit erreicht, ab %s geht es wieder.", clock(error.retryAt)) : explain(error) };
});

ipcMain.handle("check", () => answer(async () => ({
  items: await check.run(minecraftDir(), modsDir(), settings.get().launcherPath),
})));

ipcMain.handle("log:open", () => answer(async () => {
  if (!(await mc.exists(log.path()))) {
    throw new Error(t("Das Log ist leer, es gab noch keine Fehler."));
  }
  await shell.openPath(log.path());
}));

/** Fehler als { ok: false, error } an die Oberfläche geben. */
async function answer(action) {
  try {
    return { ok: true, ...(await action()) };
  } catch (error) {
    console.error(error);
    return { ok: false, error: explain(error) };
  }
}

/** Wie answer, aber nie zwei Aktionen gleichzeitig am Mods-Ordner. */
async function exclusive(action) {
  if (busy) {
    return { ok: false, error: t("Es läuft schon etwas, einen Moment …") };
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

/** Wurde der Launcher aus dem Spiel heraus zum Neustarten geöffnet? Antwortet nur einmal mit ja. */
ipcMain.handle("restart:wanted", () => {
  const wanted = restartWanted;
  restartWanted = false;
  return wanted;
});

/** Wartet, bis das Spiel zu ist und seine Dateien frei sind. */
ipcMain.handle("restart:wait", () => answer(async () => {
  const until = Date.now() + 90_000;
  while (await game.isRunning(gameDir())) {
    if (Date.now() > until) {
      throw new Error(t("Minecraft läuft noch. Schließ es und klick dann auf Spielen."));
    }
    await new Promise((resolve) => setTimeout(resolve, 1000));
  }
}));

ipcMain.handle("mods:list", () => answer(() => mods.list(modsDir(), gameDir())));
ipcMain.handle("mods:enable", (_event, fileName, on, force) =>
  exclusive(() => modswitch.setEnabled(modsDir(), gameDir(), String(fileName), on === true, force === true)));
ipcMain.handle("mods:enable-all", (_event, on) => exclusive(() => modswitch.setAll(modsDir(), gameDir(), on === true)));
ipcMain.handle("mods:profile-select", (_event, name) =>
  exclusive(() => modswitch.selectProfile(modsDir(), gameDir(), String(name))));
ipcMain.handle("mods:profile-create", (_event, name) => exclusive(() => modswitch.createProfile(modsDir(), gameDir(), name)));
ipcMain.handle("mods:profile-remove", (_event, name) =>
  exclusive(() => modswitch.removeProfile(modsDir(), gameDir(), String(name))));
ipcMain.handle("mods:search", (_event, query, offset) => answer(() =>
  modrinth.search(String(query || "").slice(0, 100), Number.isInteger(offset) && offset > 0 ? offset : 0)));

ipcMain.handle("mods:install", (_event, projectId) => exclusive(async () => {
  if (projectId === shadermods.IRIS_PROJECT) {
    return shadermods.setIris(modsDir(), true); // sucht auch die passende Sodium-Version aus
  }
  const { titles, external } = await mods.install(modsDir(), String(projectId));
  const [title, ...others] = titles;
  return {
    message: (others.length > 0 ? t("%s wurde installiert, dazu %s.", title, others.join(", ")) : t("%s wurde installiert.", title))
      + (external.length > 0 ? " " + t("Fehlt noch, nicht auf Modrinth: %s.", external.join(", ")) : ""),
  };
}));

ipcMain.handle("mods:updates", () => answer(async () => ({ updates: await mods.updates(modsDir()) })));

ipcMain.handle("mods:update", (_event, fileName, versionId) => exclusive(async () => {
  const { titles } = await mods.update(modsDir(), String(fileName), String(versionId));
  const [title, ...others] = titles;
  return { message: others.length > 0
    ? t("%s wurde aktualisiert, neu dazu %s.", title, others.join(", ")) : t("%s wurde aktualisiert.", title) };
}));

ipcMain.handle("mods:remove", (_event, fileName, force) =>
  exclusive(() => mods.remove(modsDir(), String(fileName), force === true)));

ipcMain.handle("mods:add", (_event, files) => exclusive(() => mods.addLocal(modsDir(), pathList(files))));

ipcMain.handle("mods:pick", async () => {
  const files = await pickFiles(t("Mods hinzufügen"), false, [{ name: "Fabric-Mod", extensions: ["jar"] }]);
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

ipcMain.handle("packs:search", (_event, kind, options) => answer(() => packstore.search(kind, options || {})));
ipcMain.handle("packs:details", (_event, kind, projectId) => answer(() => packstore.details(kind, String(projectId))));
ipcMain.handle("packs:installed", (_event, kind, world) =>
  answer(async () => ({ installed: await packstore.installed(gameDir(), kind, worldOf(world)) })));
ipcMain.handle("packs:install", (_event, kind, world, projectId, versionId, on) => exclusive(() =>
  packstore.install(gameDir(), kind, worldOf(world), String(projectId), versionId ? String(versionId) : null, on === true)));

ipcMain.handle("packs:pick", async (_event, kind, world, folders) => {
  const files = await pickFiles(t("Packs hinzufügen"), folders === true,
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
    throw new Error(t("Der Client benutzt schon die normale .minecraft, es gibt nichts zu übernehmen."));
  }
  return importer.importAll(minecraftDir(), gameDir());
}));

ipcMain.handle("update:version", () => updater.ready());

ipcMain.handle("update:install", () => {
  if (busy) {
    return { ok: false, error: t("Es läuft noch etwas. Versuch es gleich noch einmal.") };
  }
  updater.installNow();
  return { ok: true };
});

ipcMain.handle("settings:save", (_event, changes) => answer(() => {
  const { language } = settings.get();
  const saved = settings.set(changes || {});
  if (saved.language !== language) {
    win.reload(); // location.reload() in der Seite hält die Navigationssperre auf
  }
  return { settings: saved };
}));

ipcMain.handle("jar:pick", async () => {
  const result = await dialog.showOpenDialog(win, {
    title: t("Client-Jar auswählen"),
    filters: [{ name: t("Java-Archiv"), extensions: ["jar"] }],
    properties: ["openFile"],
  });
  if (result.canceled || result.filePaths.length === 0) {
    return { ok: true };
  }
  return exclusive(async () => {
    const name = await mc.installLocalJar(modsDir(), result.filePaths[0]);
    const replaced = mc.isDevJar(name) && !settings.get().devMode;
    return { name, hint: replaced ? t("Ohne Entwicklermodus wird sie beim Spielen durch das Release ersetzt.") : "" };
  });
});

ipcMain.handle("launcher:pick", async () => {
  const result = await dialog.showOpenDialog(win, {
    title: t("MinecraftLauncher.exe auswählen"),
    filters: [{ name: t("Programm"), extensions: ["exe"] }],
    properties: ["openFile"],
  });
  if (result.canceled || result.filePaths.length === 0) {
    return settings.get();
  }
  return settings.set({ launcherPath: result.filePaths[0] });
});

ipcMain.handle("folder:open", () => answer(() => openFolder(modsDir())));

ipcMain.handle("link:open", (_event, url) => {
  const allowed = ["https://github.com/", "https://modrinth.com/mod/", "https://modrinth.com/resourcepack/",
    "https://modrinth.com/shader/", "https://modrinth.com/datapack/"];
  if (typeof url === "string" && allowed.some((prefix) => url.startsWith(prefix))) {
    return shell.openExternal(url);
  }
  return null;
});

ipcMain.on("window:minimize", () => win && win.minimize());
ipcMain.on("window:close", () => win && win.close());
