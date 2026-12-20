// Feste Werte des Launchers. Bei einer neuen Minecraft- oder Fabric-Version nur hier ändern.
const { version } = require("../package.json");

module.exports = {
  minecraftVersion: "26.1.2",
  loaderVersion: "0.20.1",

  // Profil im offiziellen Minecraft Launcher
  profileId: "phantom-client",
  profileName: "Phantom Client",
  // Eigener Spielordner unter .minecraft, damit deine anderen Mods nicht stören
  gameDirName: "phantom",

  // So hieß alles, als der Client noch Tryhide war. Wird beim Umzug auf die neuen Namen gebraucht.
  old: {
    profileId: "tryhide-client",
    gameDirName: "tryhide",
    userDataName: "Tryhide Launcher",
    githubRepo: "SereneFGS/Tryhide-Client",
  },

  // GitHub-Repository mit den Client-Releases (änderbar in den Einstellungen)
  defaultGithubRepo: "SereneFGS/Phantom-Client",
  // Nur Jars, auf die eines der nächsten beiden Muster passt, darf SPIELEN ersetzen
  fabricApiJarPattern: /^fabric-api-\d[\w.+-]*\.jar$/i,
  // Alte Tryhide-Jars zählen mit, damit nie beide nebeneinander liegen
  clientJarPattern: /^(?:phantom|tryhide)-client-[\w.+-]*\.jar$/i,
  // Lokal gebaute Jars, z. B. phantom-client-1.0.4-dev.jar. Bleiben nur im Entwicklermodus.
  devJarPattern: /^(?:phantom|tryhide)-client-[\w.+-]*-dev\.jar$/i,

  // Jars aus einem Release, z. B. phantom-client-1.0.4.jar. Nur sie werden schon beim Öffnen aktualisiert.
  releaseJarPattern: /^(?:phantom|tryhide)-client-\d+\.\d+\.\d+\.jar$/i,

  defaultRamGb: 4,
  // Modrinth verlangt einen eindeutigen User-Agent mit Projekt und Kontaktmöglichkeit
  userAgent: `SereneFGS/Phantom-Client/${version} (https://github.com/SereneFGS/Phantom-Client)`,
};
