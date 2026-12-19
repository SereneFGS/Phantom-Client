// Brücke zwischen Oberfläche und Hauptprozess. Die Oberfläche bekommt nur diese Funktionen, keinen Node-Zugriff.
const { contextBridge, ipcRenderer } = require("electron");

contextBridge.exposeInMainWorld("tryhide", {
  state: () => ipcRenderer.invoke("state"),
  release: () => ipcRenderer.invoke("release"),
  play: () => ipcRenderer.invoke("play"),
  saveSettings: (changes) => ipcRenderer.invoke("settings:save", changes),
  pickJar: () => ipcRenderer.invoke("jar:pick"),
  pickLauncher: () => ipcRenderer.invoke("launcher:pick"),
  openModsFolder: () => ipcRenderer.invoke("folder:open"),
  openLink: (url) => ipcRenderer.invoke("link:open", url),
  minimize: () => ipcRenderer.send("window:minimize"),
  close: () => ipcRenderer.send("window:close"),
  onProgress: (callback) => ipcRenderer.on("progress", (_event, data) => callback(data)),
});
