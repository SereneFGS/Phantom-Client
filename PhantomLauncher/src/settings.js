// Einstellungen des Launchers, gespeichert in %APPDATA%\Phantom Launcher\settings.json
const fs = require("fs");
const path = require("path");
const config = require("./config");

const defaults = {
  ramGb: config.defaultRamGb,
  githubRepo: config.defaultGithubRepo,
  launcherPath: "",
  devMode: false,
  installedDefaults: [], // mitgelieferte Mods, die schon einmal installiert wurden
};

let file = null;
let current = { ...defaults };

/** Übernimmt Einstellungen und Mod-Liste aus dem Ordner des früheren Tryhide Launchers. */
function copyOldFiles(appDataDir, userDataDir) {
  for (const name of ["settings.json", "mods.json"]) {
    const old = path.join(appDataDir, config.old.userDataName, name);
    const target = path.join(userDataDir, name);
    try {
      if (fs.existsSync(old) && !fs.existsSync(target)) {
        fs.mkdirSync(userDataDir, { recursive: true });
        fs.copyFileSync(old, target);
      }
    } catch (error) {
      console.error("Übernehmen von", old, error);
    }
  }
}

function load(userDataDir) {
  file = path.join(userDataDir, "settings.json");
  try {
    current = { ...defaults, ...JSON.parse(fs.readFileSync(file, "utf8")) };
  } catch {
    current = { ...defaults };
  }
  if (current.githubRepo === config.old.githubRepo) {
    current.githubRepo = config.defaultGithubRepo; // das Repository wurde umbenannt
  }
  return current;
}

function get() {
  return { ...current };
}

/** Übernimmt nur bekannte und gültige Werte. */
function set(changes) {
  const next = { ...current };
  if (Number.isInteger(changes.ramGb) && changes.ramGb >= 2 && changes.ramGb <= 16) {
    next.ramGb = changes.ramGb;
  }
  if (typeof changes.githubRepo === "string" && /^[\w.-]+\/[\w.-]+$/.test(changes.githubRepo.trim())) {
    next.githubRepo = changes.githubRepo.trim();
  }
  if (typeof changes.launcherPath === "string") {
    next.launcherPath = changes.launcherPath;
  }
  if (typeof changes.devMode === "boolean") {
    next.devMode = changes.devMode;
  }
  if (Array.isArray(changes.installedDefaults)) {
    next.installedDefaults = config.defaultMods.filter((slug) => changes.installedDefaults.includes(slug));
  }
  current = next;
  if (file) {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, JSON.stringify(current, null, 2));
  }
  return get();
}

module.exports = { copyOldFiles, load, get, set };
