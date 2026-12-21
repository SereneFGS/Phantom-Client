// SHA-512 einer Datei. Daran erkennt Modrinth Mods und Packs wieder.
const crypto = require("crypto");
const fs = require("fs");
const { pipeline } = require("stream/promises");

const cache = new Map(); // Pfad + Größe + Änderungszeit → SHA-512

async function sha512(file) {
  const stat = await fs.promises.stat(file);
  const key = `${file}|${stat.size}|${stat.mtimeMs}`;
  if (!cache.has(key)) {
    const hash = crypto.createHash("sha512");
    await pipeline(fs.createReadStream(file), hash); // Stück für Stück, Packs können sehr groß sein
    cache.set(key, hash.digest("hex"));
  }
  return cache.get(key);
}

module.exports = { sha512 };
