// Brücke zwischen Oberfläche und Hauptprozess. Die Oberfläche bekommt nur diese Funktionen, keinen Node-Zugriff.
const { contextBridge, ipcRenderer, webUtils } = require("electron");

contextBridge.exposeInMainWorld("phantom", {
  state: () => ipcRenderer.invoke("state"),
  release: () => ipcRenderer.invoke("release"),
  play: () => ipcRenderer.invoke("play"),
  updateClient: () => ipcRenderer.invoke("client:update"),
  saveSettings: (changes) => ipcRenderer.invoke("settings:save", changes),
  pickJar: () => ipcRenderer.invoke("jar:pick"),
  pickLauncher: () => ipcRenderer.invoke("launcher:pick"),
  openModsFolder: () => ipcRenderer.invoke("folder:open"),
  update: {
    version: () => ipcRenderer.invoke("update:version"),
    install: () => ipcRenderer.invoke("update:install"),
    onReady: (callback) => ipcRenderer.on("update:ready", (_event, version) => callback(version)),
  },
  mods: {
    list: () => ipcRenderer.invoke("mods:list"),
    search: (query, offset) => ipcRenderer.invoke("mods:search", query, offset),
    install: (projectId) => ipcRenderer.invoke("mods:install", projectId),
    updates: () => ipcRenderer.invoke("mods:updates"),
    update: (fileName, versionId) => ipcRenderer.invoke("mods:update", fileName, versionId),
    remove: (fileName, force) => ipcRenderer.invoke("mods:remove", fileName, force),
    add: (files) => ipcRenderer.invoke("mods:add", files),
    pick: () => ipcRenderer.invoke("mods:pick"),
  },
  // kind: "texture", "resource", "data" oder "shader". world: Ordnername der Welt, "" = Sammlung
  packs: {
    worlds: () => ipcRenderer.invoke("packs:worlds"),
    list: (kind, world) => ipcRenderer.invoke("packs:list", kind, world),
    setEnabled: (kind, world, name, on) => ipcRenderer.invoke("packs:enable", kind, world, name, on),
    move: (kind, world, name, direction) => ipcRenderer.invoke("packs:move", kind, world, name, direction),
    setAuto: (world, name, on) => ipcRenderer.invoke("packs:auto", world, name, on),
    remove: (kind, world, name) => ipcRenderer.invoke("packs:remove", kind, world, name),
    addFromLibrary: (world, name) => ipcRenderer.invoke("packs:from-library", world, name),
    add: (kind, world, files) => ipcRenderer.invoke("packs:add", kind, world, files),
    pick: (kind, world, folders) => ipcRenderer.invoke("packs:pick", kind, world, folders),
    openFolder: (kind, world) => ipcRenderer.invoke("packs:folder", kind, world),
  },
  shaderMods: {
    state: () => ipcRenderer.invoke("shadermods:state"),
    setIris: (on) => ipcRenderer.invoke("shadermods:iris", on),
    setSodium: (on) => ipcRenderer.invoke("shadermods:sodium", on),
  },
  importMinecraft: () => ipcRenderer.invoke("import"),
  openScreenshots: () => ipcRenderer.invoke("screenshots:open"),
  pathOf: (file) => webUtils.getPathForFile(file),
  openLink: (url) => ipcRenderer.invoke("link:open", url),
  minimize: () => ipcRenderer.send("window:minimize"),
  close: () => ipcRenderer.send("window:close"),
  onProgress: (callback) => ipcRenderer.on("progress", (_event, data) => callback(data)),
});
