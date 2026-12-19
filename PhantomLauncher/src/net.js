// Kleine Helfer fürs Internet: JSON abrufen und Dateien herunterladen.
const crypto = require("crypto");
const fs = require("fs/promises");
const { userAgent } = require("./config");

async function request(url, accept, body) {
  const res = await fetch(url, {
    method: body ? "POST" : "GET",
    headers: {
      "User-Agent": userAgent,
      Accept: accept || "*/*",
      ...(body ? { "Content-Type": "application/json" } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
    redirect: "follow",
  });
  if (res.status === 429) {
    // Anfragelimit erreicht: nicht weiter anfragen, sondern sagen, wann es wieder geht
    const seconds = parseInt(res.headers.get("x-ratelimit-reset"), 10);
    const error = new Error(`Zu viele Anfragen an ${new URL(url).host}. Versuch es in `
      + (seconds > 0 && seconds <= 60 ? `${seconds} Sekunden` : "ein paar Minuten") + " noch einmal.");
    error.status = 429;
    throw error;
  }
  return res;
}

async function readJson(url, res) {
  if (!res.ok) {
    const error = new Error(`Fehler ${res.status} bei ${new URL(url).host}`);
    error.status = res.status;
    throw error;
  }
  return res.json();
}

async function getJson(url, accept) {
  return readJson(url, await request(url, accept || "application/json"));
}

async function postJson(url, body) {
  return readJson(url, await request(url, "application/json", body));
}

/**
 * Lädt eine Datei herunter. Erst in eine .part-Datei, damit nie eine halbe Jar im Mods-Ordner liegt.
 * Mit sha512 wird vorher die Prüfsumme verglichen.
 */
async function download(url, dest, sha512) {
  const res = await request(url);
  if (!res.ok) {
    throw new Error(`Download fehlgeschlagen (${res.status}) bei ${new URL(url).host}`);
  }
  const data = Buffer.from(await res.arrayBuffer());
  if (sha512 && crypto.createHash("sha512").update(data).digest("hex") !== sha512) {
    throw new Error("Die heruntergeladene Datei ist beschädigt. Versuch es noch einmal.");
  }
  const temp = dest + ".part";
  await fs.writeFile(temp, data);
  await fs.rename(temp, dest);
  return data.length;
}

module.exports = { getJson, postJson, download };
