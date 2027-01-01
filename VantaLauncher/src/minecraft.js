// Alles rund um den offiziellen Minecraft Launcher: Fabric installieren, Mods bereitlegen, Profil anlegen, starten.
const fs = require("fs/promises");
const fsSync = require("fs");
const path = require("path");
const { spawn, execFile } = require("child_process");
const config = require("./config");
const jarinfo = require("./jarinfo");
const { isLocked } = require("./errors");
const { getJson, download } = require("./net");
const { t } = require("./lang");

const versionId = `fabric-loader-${config.loaderVersion}-${config.minecraftVersion}`;

async function exists(target) {
  try {
    await fs.access(target);
    return true;
  } catch {
    return false;
  }
}

async function listDir(dir) {
  try {
    return await fs.readdir(dir);
  } catch {
    return [];
  }
}

// ---------------------------------------------------------------------------------------------------------------
// Fabric
// ---------------------------------------------------------------------------------------------------------------

/** Ist Fabric vollständig da? Eine halbe oder leere JSON-Datei zählt nicht. */
function fabricReady(mcDir) {
  const base = path.join(mcDir, "versions", versionId, versionId);
  try {
    const profile = JSON.parse(fsSync.readFileSync(base + ".json", "utf8"));
    return Array.isArray(profile.libraries) && !!profile.mainClass && fsSync.existsSync(base + ".jar");
  } catch {
    return false;
  }
}

/**
 * Legt die Fabric-Version im Ordner versions an, genau wie der offizielle Fabric-Installer: Profil-JSON von
 * meta.fabricmc.net speichern plus eine leere Jar. Vanilla 26.1.2 und die Bibliotheken lädt der Minecraft Launcher
 * beim ersten Start selbst.
 * @returns {Promise<boolean>} true, wenn neu installiert
 */
async function installFabric(mcDir) {
  const dir = path.join(mcDir, "versions", versionId);
  const jsonFile = path.join(dir, versionId + ".json");
  if (fabricReady(mcDir)) {
    return false;
  }
  const url = `https://meta.fabricmc.net/v2/versions/loader/${config.minecraftVersion}/${config.loaderVersion}/profile/json`;
  const profile = await getJson(url);
  await fs.mkdir(dir, { recursive: true });
  await fs.writeFile(jsonFile, JSON.stringify(profile, null, 2));
  await fs.writeFile(path.join(dir, versionId + ".jar"), "");
  return true;
}

// ---------------------------------------------------------------------------------------------------------------
// Fabric API
// ---------------------------------------------------------------------------------------------------------------

/** Gibt es die Jar, und lässt sie sich lesen? */
async function isIntact(file) {
  return await exists(file) && !!(await jarinfo.read(file));
}

/**
 * Bringt die Fabric API auf den neuesten Stand. Klappt das nicht, reicht zum Spielen auch die vorhandene.
 * @returns {Promise<boolean>} true, wenn eine neue Datei geladen wurde
 */
async function installFabricApi(modsDir) {
  const present = (await jarinfo.readAll(modsDir)).some((jar) => config.fabricApiJarPattern.test(jar.fileName));
  try {
    return await loadFabricApi(modsDir, present ? 5000 : undefined);
  } catch (error) {
    if (!present) {
      throw error;
    }
    console.error("Fabric API", error);
    return false;
  }
}

/** Holt die neueste Fabric API für die Minecraft-Version von Modrinth. Ältere Fabric-API-Jars werden entfernt. */
async function loadFabricApi(modsDir, timeout) {
  const query = new URLSearchParams({
    game_versions: JSON.stringify([config.minecraftVersion]),
    loaders: JSON.stringify(["fabric"]),
  });
  const versions = await getJson(`https://api.modrinth.com/v2/project/fabric-api/version?${query}`, { timeout });
  if (!Array.isArray(versions) || versions.length === 0) {
    throw new Error(t("Keine Fabric API für Minecraft %s gefunden.", config.minecraftVersion));
  }
  const file = versions[0].files.find((f) => f.primary) || versions[0].files[0];
  const fileName = path.basename(file.filename);
  const target = path.join(modsDir, fileName);
  const isNew = !(await isIntact(target));
  if (isNew) {
    await download(file.url, target, { name: "Fabric API", hash: `sha512:${file.hashes.sha512}` });
  }
  for (const old of await listDir(modsDir)) {
    if (old !== fileName && config.fabricApiJarPattern.test(old)) {
      await fs.rm(path.join(modsDir, old), { force: true });
    }
  }
  return isNew;
}

// ---------------------------------------------------------------------------------------------------------------
// Vanta Client
// ---------------------------------------------------------------------------------------------------------------

/** Name der installierten Client-Jar im Mods-Ordner oder null. */
async function installedClientName(modsDir) {
  return (await listDir(modsDir)).find((f) => config.clientJarPattern.test(f)) || null;
}

const isDevJar = (fileName) => config.devJarPattern.test(fileName);
const isReleaseJar = (fileName) => config.releaseJarPattern.test(fileName);

/** Entfernt alle Client-Jars außer keep. Es darf immer nur eine geben, sonst startet Minecraft nicht. */
async function removeOtherClients(modsDir, keep) {
  for (const f of await listDir(modsDir)) {
    if (f !== keep && config.clientJarPattern.test(f)) {
      try {
        await fs.rm(path.join(modsDir, f), { force: true });
      } catch (error) {
        if (isLocked(error)) {
          throw new Error(t("%s wird gerade benutzt. Schließ zuerst Minecraft.", f));
        }
        throw error;
      }
    }
  }
}

/**
 * Räumt auf, bis höchstens eine Client-Jar übrig ist: im Entwicklermodus die neueste Dev-Jar, sonst die neueste
 * Release-Jar. Liegt ohne Entwicklermodus nur eine Dev-Jar da, bleibt sie, bis das Release sie ersetzt.
 * @returns {Promise<string|null>} Jar, die benutzt werden darf
 */
async function selectClient(modsDir, devMode) {
  const clients = [];
  for (const name of (await listDir(modsDir)).filter((f) => config.clientJarPattern.test(f))) {
    clients.push({ name, time: (await fs.stat(path.join(modsDir, name))).mtimeMs });
  }
  clients.sort((a, b) => b.time - a.time);
  const devJar = clients.find((c) => isDevJar(c.name));
  const releaseJar = clients.find((c) => !isDevJar(c.name));
  const selected = (devMode && devJar) || releaseJar;
  if (!selected) {
    return null;
  }
  await removeOtherClients(modsDir, selected.name);
  return selected.name;
}

/**
 * Tauscht die Client-Jar aus. write legt die neue Datei unter einem Zwischennamen ab, den Fabric nicht lädt. Erst
 * wenn die alten Jars weg sind, bekommt sie ihren richtigen Namen. So liegen nie zwei Client-Jars im Ordner.
 */
async function replaceClient(modsDir, name, write) {
  const temp = path.join(modsDir, name + ".neu");
  try {
    await write(temp);
    await removeOtherClients(modsDir, name);
    await fs.rename(temp, path.join(modsDir, name));
  } finally {
    await fs.rm(temp, { force: true });
  }
}

/**
 * Lädt die Client-Jar aus einem GitHub-Release, falls sie noch nicht da oder beschädigt ist.
 * @returns {Promise<boolean>} true, wenn eine neue Version geladen wurde
 */
async function installClient(modsDir, asset) {
  const name = path.basename(asset.name);
  if (!config.clientJarPattern.test(name)) {
    throw new Error(t("Die Jar im Release muss \"vanta-client-<version>.jar\" heißen, nicht \"%s\".", asset.name));
  }
  if (await isIntact(path.join(modsDir, name))) {
    await removeOtherClients(modsDir, name);
    return false;
  }
  await replaceClient(modsDir, name, (temp) =>
    download(asset.url, temp, { name: `Vanta Client ${name.replace(/^.*?-client-|\.jar$/gi, "")}`, hash: asset.hash }));
  return true;
}

/** Kopiert eine selbst gebaute Jar in den Mods-Ordner (für die Zeit ohne GitHub-Release). */
async function installLocalJar(modsDir, sourceFile) {
  const name = path.basename(sourceFile);
  const target = config.clientJarPattern.test(name) ? name : "vanta-client-lokal.jar";
  await fs.mkdir(modsDir, { recursive: true });
  await replaceClient(modsDir, target, (temp) => fs.copyFile(sourceFile, temp));
  return target;
}

// ---------------------------------------------------------------------------------------------------------------
// Profil im offiziellen Launcher
// ---------------------------------------------------------------------------------------------------------------

/** Spielordner. Bis zum Umzug in writeProfile ist das noch der alte aus der Phantom- oder Tryhide-Zeit. */
function currentGameDir(mcDir) {
  const dir = path.join(mcDir, config.gameDirName);
  if (fsSync.existsSync(dir)) {
    return dir;
  }
  return config.old.gameDirNames.map((name) => path.join(mcDir, name)).find(fsSync.existsSync) || dir;
}

function javaArgs({ ramGb, language }) {
  return [
    // Gleich die Hälfte holen, damit der Speicher nicht mitten im Spiel wachsen muss
    `-Xms${Math.max(1, Math.floor(ramGb / 2))}G`,
    `-Xmx${ramGb}G`,
    "-XX:+UnlockExperimentalVMOptions",
    "-XX:+IgnoreUnrecognizedVMOptions", // ein anderes Java startet dann trotzdem
    "-XX:+UseG1GC",
    "-XX:MaxGCPauseMillis=50",
    "-XX:G1NewSizePercent=20",
    "-XX:G1ReservePercent=20",
    // 32 MB, der Wert des Minecraft Launchers, teilt wenig Speicher in zu wenige Stücke
    `-XX:G1HeapRegionSize=${ramGb > 8 ? 16 : 8}M`,
    "-XX:+UseCompactObjectHeaders", // Objekte brauchen weniger Platz, ab Java 25
    "-XX:+PerfDisableSharedMem", // keine Ruckler durch die Messdatei von Java auf der Festplatte
    ...(language === "en" ? ["-Dvanta.language=en"] : []), // Vorgabe für den ersten Start des Clients
  ].join(" ");
}

async function readProfiles(mcDir) {
  const file = path.join(mcDir, "launcher_profiles.json");
  try {
    return JSON.parse(await fs.readFile(file, "utf8"));
  } catch {
    return null;
  }
}

/** Muss das Profil neu geschrieben werden (fehlt, andere Version, anderer Arbeitsspeicher ...)? */
async function profileNeedsUpdate(mcDir, gameDir, options) {
  const data = await readProfiles(mcDir);
  const profile = data && data.profiles && data.profiles[config.profileId];
  return !profile
    || profile.lastVersionId !== versionId
    || profile.gameDir !== gameDir
    || profile.javaArgs !== javaArgs(options)
    || !profile.icon;
}

/**
 * Legt das Profil "Vanta Client" in launcher_profiles.json an oder aktualisiert es. Vorher wird eine Sicherung
 * angelegt. Andere Profile bleiben unverändert. Ein altes Phantom- oder Tryhide-Profil wird samt Spielordner (Welten,
 * Server, Mods) übernommen: Ordner und Profil wechseln zusammen, damit das Profil nie auf einen falschen Ordner zeigt.
 */
async function writeProfile(mcDir, options, iconDataUri) {
  const gameDir = path.join(mcDir, config.gameDirName);
  const oldDir = currentGameDir(mcDir);
  if (oldDir !== gameDir) {
    try {
      await fs.rename(oldDir, gameDir);
    } catch (error) {
      if (isLocked(error)) {
        throw new Error(t("Der Spielordner wird gerade benutzt. Schließ zuerst Minecraft und offene Ordnerfenster."));
      }
      throw error;
    }
  }
  try {
    await saveProfile(mcDir, gameDir, options, iconDataUri);
  } catch (error) {
    if (oldDir !== gameDir) {
      await fs.rename(gameDir, oldDir);
    }
    throw error;
  }
}

async function saveProfile(mcDir, gameDir, options, iconDataUri) {
  const file = path.join(mcDir, "launcher_profiles.json");
  let data = await readProfiles(mcDir);
  if (await exists(file)) {
    await fs.copyFile(file, file + ".vanta-backup");
  }
  if (!data || typeof data !== "object") {
    data = { profiles: {}, version: 3 };
  }
  if (!data.profiles || typeof data.profiles !== "object") {
    data.profiles = {};
  }
  const now = new Date().toISOString();
  const previous = data.profiles[config.profileId] || config.old.profileIds.map((id) => data.profiles[id]).find(Boolean) || {};
  config.old.profileIds.forEach((id) => delete data.profiles[id]);
  data.profiles[config.profileId] = {
    ...previous,
    name: config.profileName,
    type: "custom",
    created: previous.created || now,
    lastUsed: now, // zuletzt benutzt = wird im Launcher vorausgewählt
    lastVersionId: versionId,
    gameDir,
    icon: iconDataUri,
    javaArgs: javaArgs(options),
  };
  await fs.mkdir(gameDir, { recursive: true });
  await fs.writeFile(file, JSON.stringify(data, null, 2));
}

// ---------------------------------------------------------------------------------------------------------------
// Offizieller Launcher
// ---------------------------------------------------------------------------------------------------------------

/** Läuft der offizielle Minecraft Launcher gerade? (Er könnte unser Profil beim Beenden überschreiben.) */
function officialLauncherRunning() {
  if (process.platform !== "win32") {
    return Promise.resolve(false);
  }
  return new Promise((resolve) => {
    execFile("tasklist", ["/FO", "CSV", "/NH"], { windowsHide: true }, (error, stdout) => {
      resolve(!error && stdout.toLowerCase().includes("minecraftlauncher.exe"));
    });
  });
}

const STORE_PACKAGE = "Microsoft.4297127D64EC6_8wekyb3d8bbwe";

function launcherCandidates() {
  const programFilesX86 = process.env["ProgramFiles(x86)"] || "C:\\Program Files (x86)";
  const programFiles = process.env.ProgramFiles || "C:\\Program Files";
  const localAppData = process.env.LOCALAPPDATA || "";
  return [
    path.join(programFilesX86, "Minecraft Launcher", "MinecraftLauncher.exe"),
    path.join(programFiles, "Minecraft Launcher", "MinecraftLauncher.exe"),
    path.join(localAppData, "Programs", "Minecraft Launcher", "MinecraftLauncher.exe"),
  ];
}

/** Eigener Pfad aus den Einstellungen oder einer der üblichen Orte, sonst null. */
function findOfficialLauncher(customPath) {
  return [customPath, ...launcherCandidates()].find((p) => p && fsSync.existsSync(p)) || null;
}

/** Ist der Launcher aus dem Microsoft Store installiert? */
function hasStoreLauncher() {
  return !!process.env.LOCALAPPDATA && fsSync.existsSync(path.join(process.env.LOCALAPPDATA, "Packages", STORE_PACKAGE));
}

/**
 * Öffnet den offiziellen Minecraft Launcher: eigener Pfad aus den Einstellungen, dann die üblichen
 * Installationsorte, zuletzt die Version aus dem Microsoft Store.
 * @returns {boolean} false, wenn nichts gestartet werden konnte
 */
function openOfficialLauncher(customPath) {
  if (process.platform !== "win32") {
    return false;
  }
  const exe = findOfficialLauncher(customPath);
  if (!exe && !hasStoreLauncher()) {
    return false;
  }
  try {
    if (exe) {
      spawn(exe, [], { detached: true, stdio: "ignore" }).unref();
    } else {
      spawn("explorer.exe", [`shell:AppsFolder\\${STORE_PACKAGE}!Minecraft`], {
        detached: true,
        stdio: "ignore",
      }).unref();
    }
    return true;
  } catch {
    return false;
  }
}

module.exports = {
  versionId,
  exists,
  fabricReady,
  findOfficialLauncher,
  hasStoreLauncher,
  installFabric,
  installFabricApi,
  isDevJar,
  isReleaseJar,
  installedClientName,
  selectClient,
  installClient,
  installLocalJar,
  currentGameDir,
  javaArgs,
  profileNeedsUpdate,
  writeProfile,
  officialLauncherRunning,
  openOfficialLauncher,
};
