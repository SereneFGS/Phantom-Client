// Kleine Helfer fürs Internet: JSON abrufen und Dateien herunterladen.
const fs = require("fs/promises");
const { userAgent } = require("./config");

async function request(url, accept) {
  return fetch(url, {
    headers: { "User-Agent": userAgent, Accept: accept || "*/*" },
    redirect: "follow",
  });
}

async function getJson(url, accept) {
  const res = await request(url, accept || "application/json");
  if (!res.ok) {
    const error = new Error(`Fehler ${res.status} bei ${new URL(url).host}`);
    error.status = res.status;
    throw error;
  }
  return res.json();
}

/** Lädt eine Datei herunter. Erst in eine .part-Datei, damit nie eine halbe Jar im Mods-Ordner liegt. */
async function download(url, dest) {
  const res = await request(url);
  if (!res.ok) {
    throw new Error(`Download fehlgeschlagen (${res.status}) bei ${new URL(url).host}`);
  }
  const data = Buffer.from(await res.arrayBuffer());
  const temp = dest + ".part";
  await fs.writeFile(temp, data);
  await fs.rename(temp, dest);
  return data.length;
}

module.exports = { getJson, download };
