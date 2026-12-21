// Kleiner ZIP-Leser für Packs und Mod-Jars: Inhaltsverzeichnis lesen und einzelne kleine Dateien entpacken.
const fs = require("fs/promises");
const zlib = require("zlib");
const { t } = require("./lang");

const END_SIGNATURE = 0x06054b50;
const ENTRY_SIGNATURE = 0x02014b50;
const MAX_ENTRIES = 200_000;

async function readAt(handle, position, length) {
  const buffer = Buffer.alloc(length);
  const { bytesRead } = await handle.read(buffer, 0, length, position);
  if (bytesRead !== length) {
    throw new Error(t("Die ZIP-Datei ist unvollständig."));
  }
  return buffer;
}

/**
 * Öffnet eine ZIP-Datei. Es wird nur das Verzeichnis am Ende gelesen, auch große Packs sind deshalb sofort offen.
 * @returns {Promise<{names: string[], read: (name: string, maxSize: number) => Promise<Buffer|null>, close: Function}>}
 */
async function open(file) {
  const handle = await fs.open(file, "r");
  try {
    const { size } = await handle.stat();
    const tailLength = Math.min(size, 65_557); // Endeintrag plus längster möglicher Kommentar
    const tail = await readAt(handle, size - tailLength, tailLength);
    let end = tailLength - 22;
    while (end >= 0 && tail.readUInt32LE(end) !== END_SIGNATURE) {
      end--;
    }
    if (end < 0) {
      throw new Error(t("Das ist keine gültige ZIP-Datei."));
    }
    const directorySize = tail.readUInt32LE(end + 12);
    const directoryOffset = tail.readUInt32LE(end + 16);
    if (directoryOffset + directorySize > size) {
      throw new Error(t("Diese ZIP-Datei ist beschädigt oder zu groß."));
    }
    const directory = await readAt(handle, directoryOffset, directorySize);
    const entries = new Map();
    let pos = 0;
    while (pos + 46 <= directory.length && directory.readUInt32LE(pos) === ENTRY_SIGNATURE) {
      const nameLength = directory.readUInt16LE(pos + 28);
      const name = directory.toString("utf8", pos + 46, pos + 46 + nameLength).replace(/\\/g, "/");
      entries.set(name, {
        method: directory.readUInt16LE(pos + 10),
        packed: directory.readUInt32LE(pos + 20),
        size: directory.readUInt32LE(pos + 24),
        offset: directory.readUInt32LE(pos + 42),
      });
      if (entries.size > MAX_ENTRIES) {
        throw new Error(t("Die ZIP-Datei enthält zu viele Dateien."));
      }
      pos += 46 + nameLength + directory.readUInt16LE(pos + 30) + directory.readUInt16LE(pos + 32);
    }
    return {
      names: [...entries.keys()],
      /** Inhalt einer Datei oder null, wenn es sie nicht gibt oder sie größer als maxSize ist. */
      async read(name, maxSize) {
        const entry = entries.get(name);
        if (!entry || entry.size > maxSize || entry.packed > maxSize) {
          return null;
        }
        const header = await readAt(handle, entry.offset, 30);
        const start = entry.offset + 30 + header.readUInt16LE(26) + header.readUInt16LE(28);
        const data = await readAt(handle, start, entry.packed);
        if (entry.method === 0) {
          return data;
        }
        return entry.method === 8 ? zlib.inflateRawSync(data, { maxOutputLength: Math.max(1, maxSize) }) : null;
      },
      close: () => handle.close(),
    };
  } catch (error) {
    await handle.close();
    throw error;
  }
}

module.exports = { open };
