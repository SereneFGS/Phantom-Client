// Einstellungen des Launchers, gespeichert in %APPDATA%\Tryhide Launcher\settings.json
const fs = require("fs");
const path = require("path");
const config = require("./config");

const defaults = {
  ramGb: config.defaultRamGb,
  githubRepo: config.defaultGithubRepo,
  launcherPath: "",
  installedClientVersion: "",
  devMode: false,
  // Zusätzliche Mods sind standardmäßig an
  ...Object.fromEntries(config.extraMods.map((mod) => [mod.setting, true])),
};

let file = null;
let current = { ...defaults };

function load(userDataDir) {
  file = path.join(userDataDir, "settings.json");
  try {
    current = { ...defaults, ...JSON.parse(fs.readFileSync(file, "utf8")) };
  } catch {
    current = { ...defaults };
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
  if (typeof changes.installedClientVersion === "string") {
    next.installedClientVersion = changes.installedClientVersion;
  }
  if (typeof changes.devMode === "boolean") {
    next.devMode = changes.devMode;
  }
  for (const { setting } of config.extraMods) {
    if (typeof changes[setting] === "boolean") {
      next[setting] = changes[setting];
    }
  }
  current = next;
  if (file) {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, JSON.stringify(current, null, 2));
  }
  return get();
}

module.exports = { load, get, set };
