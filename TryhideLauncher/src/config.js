// Feste Werte des Launchers. Bei einer neuen Minecraft- oder Fabric-Version nur hier ändern.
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
  clientJarPattern: /^tryhide-client-[\w.+-]*\.jar$/i,

  // Zusätzliche Mods von Modrinth. Jeder hat unter "setting" einen Schalter in den Einstellungen.
  extraMods: [
    {
      setting: "xaerosMinimap",
      slug: "xaeros-minimap",
      name: "Xaero's Minimap",
      jarPattern: /^xaerominimap-.*\.jar$/i,
    },
    {
      setting: "xaerosWorldMap",
      slug: "xaeros-world-map",
      name: "Xaero's World Map",
      jarPattern: /^xaeroworldmap-.*\.jar$/i,
    },
  ],

  defaultRamGb: 4,
  userAgent: "TryhideLauncher/0.1 (github.com/SereneFGS)",
};
