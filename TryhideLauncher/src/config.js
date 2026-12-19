// Feste Werte des Launchers. Bei einer neuen Minecraft- oder Fabric-Version nur hier ändern.
const { version } = require("../package.json");

module.exports = {
  minecraftVersion: "26.1.2",
  loaderVersion: "0.20.1",

  // Profil im offiziellen Minecraft Launcher
  profileId: "tryhide-client",
  profileName: "Tryhide Client",
  // Eigener Spielordner unter .minecraft, damit deine anderen Mods nicht stören
  gameDirName: "tryhide",

  // GitHub-Repository mit den Client-Releases (änderbar in den Einstellungen)
  defaultGithubRepo: "SereneFGS/Tryhide-Client",
  // So muss die Jar im Release heißen
  // Nur Jars, auf die eines der nächsten beiden Muster passt, darf SPIELEN ersetzen
  fabricApiJarPattern: /^fabric-api-\d[\w.+-]*\.jar$/i,
  clientJarPattern: /^tryhide-client-[\w.+-]*\.jar$/i,
  // Lokal gebaute Jars, z. B. tryhide-client-1.0.4-dev.jar. Bleiben nur im Entwicklermodus.
  devJarPattern: /^tryhide-client-[\w.+-]*-dev\.jar$/i,

  defaultRamGb: 4,
  // Modrinth verlangt einen eindeutigen User-Agent mit Projekt und Kontaktmöglichkeit
  userAgent: `SereneFGS/Tryhide-Client/${version} (https://github.com/SereneFGS/Tryhide-Client)`,
};
