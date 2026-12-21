// Liest und schreibt NBT, das Dateiformat von level.dat und servers.dat.
//
// Zahlen und Texte bleiben rohe Bytes, dadurch kommt beim Speichern alles unverändert heraus, was wir nicht anfassen.
// Ein Wert ist { type, value }: compound (10) → Map, list (9) → { item, values }, sonst Buffer.
// Schlüssel der Maps sind byteweise gelesen (latin1); die von Minecraft bestehen nur aus einfachen Buchstaben.
const zlib = require("zlib");
const { t } = require("./lang");

const BYTE = 1;
const STRING = 8;
const LIST = 9;
const COMPOUND = 10;
const FIXED_SIZES = { 1: 1, 2: 2, 3: 4, 4: 8, 5: 4, 6: 8 };
const ARRAY_ITEM_SIZES = { 7: 1, 11: 4, 12: 8 };

function parse(file) {
  const gzipped = file[0] === 0x1f && file[1] === 0x8b;
  const data = gzipped ? zlib.gunzipSync(file) : file;
  let pos = 0;

  const take = (length) => {
    if (length < 0 || pos + length > data.length) {
      throw new Error(t("Die NBT-Datei ist beschädigt."));
    }
    pos += length;
    return data.subarray(pos - length, pos);
  };
  const takeName = () => take(take(2).readUInt16BE()).toString("latin1");

  function readValue(type) {
    if (FIXED_SIZES[type]) {
      return take(FIXED_SIZES[type]);
    }
    if (ARRAY_ITEM_SIZES[type]) {
      const start = pos;
      take(take(4).readInt32BE() * ARRAY_ITEM_SIZES[type]);
      return data.subarray(start, pos);
    }
    if (type === STRING) {
      return take(take(2).readUInt16BE());
    }
    if (type === LIST) {
      const item = take(1)[0];
      const length = take(4).readInt32BE();
      const values = [];
      for (let i = 0; i < length; i++) {
        values.push(readValue(item));
      }
      return { item, values };
    }
    if (type === COMPOUND) {
      const map = new Map();
      for (let child = take(1)[0]; child !== 0; child = take(1)[0]) {
        const name = takeName();
        map.set(name, { type: child, value: readValue(child) });
      }
      return map;
    }
    throw new Error(t("Die NBT-Datei ist beschädigt."));
  }

  if (take(1)[0] !== COMPOUND) {
    throw new Error(t("Das ist keine NBT-Datei."));
  }
  const name = takeName();
  return { name, gzipped, root: readValue(COMPOUND) };
}

function serialize({ name, gzipped, root }) {
  const chunks = [];
  const number = (value, size) => {
    const buffer = Buffer.alloc(size);
    buffer.writeUIntBE(value, 0, size);
    chunks.push(buffer);
  };
  const writeName = (text) => {
    const bytes = Buffer.from(text, "latin1");
    number(bytes.length, 2);
    chunks.push(bytes);
  };

  function writeValue(type, value) {
    if (type === STRING) {
      number(value.length, 2);
      chunks.push(value);
    } else if (type === LIST) {
      number(value.item, 1);
      number(value.values.length, 4);
      value.values.forEach((v) => writeValue(value.item, v));
    } else if (type === COMPOUND) {
      for (const [key, child] of value) {
        number(child.type, 1);
        writeName(key);
        writeValue(child.type, child.value);
      }
      number(0, 1);
    } else {
      chunks.push(value);
    }
  }

  number(COMPOUND, 1);
  writeName(name);
  writeValue(COMPOUND, root);
  const data = Buffer.concat(chunks);
  return gzipped ? zlib.gzipSync(data) : data;
}

const text = (tag) => (tag && tag.type === STRING ? tag.value.toString("utf8") : "");
const stringList = (tag) => (tag && tag.type === LIST && tag.value.item === STRING
  ? tag.value.values.map((v) => v.toString("utf8")) : []);
const toStringList = (strings) => ({
  type: LIST,
  value: { item: strings.length > 0 ? STRING : 0, values: strings.map((s) => Buffer.from(s, "utf8")) },
});

module.exports = { BYTE, STRING, LIST, COMPOUND, parse, serialize, text, stringList, toStringList };
