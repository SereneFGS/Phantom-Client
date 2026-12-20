// Übernimmt mit einem Klick Einstellungen, Packs und Server aus der normalen .minecraft. Dort wird nichts verändert, und
// vorhandene Packs werden nie überschrieben.
const fs = require("fs/promises");
const path = require("path");
const game = require("./game");
const nbt = require("./nbt");
const packs = require("./packs");
const { t } = require("./lang");

/** Jede Sicherung bekommt ihr Datum, sonst überschriebe ein zweiter Import die erste. */
const backup = (file) =>
  fs.copyFile(file, `${file}.${new Date().toISOString().replace(/[:T]/g, "-").slice(0, 19)}.phantom-backup`);

const count = (number, one, many) => `${number} ${number === 1 ? one : many}`;

async function copyMissing(from, to) {
  const present = await packs.listFiles(to);
  let copied = 0;
  for (const name of await packs.listFiles(from)) {
    if (!present.includes(name)) {
      await packs.copyPack(path.join(from, name), to, name);
      copied++;
    }
  }
  return copied;
}

async function readServers(file) {
  if (!(await packs.exists(file))) {
    return null;
  }
  const data = nbt.parse(await fs.readFile(file));
  const servers = data.root.get("servers");
  return { data, list: servers && servers.type === nbt.LIST && servers.value.item === nbt.COMPOUND ? servers.value.values : [] };
}

/** Hängt Server an die Liste an, deren Adresse noch fehlt. */
async function importServers(mcDir, gameDir) {
  const source = await readServers(path.join(mcDir, "servers.dat"));
  if (!source) {
    return 0;
  }
  const file = path.join(gameDir, "servers.dat");
  const target = await readServers(file);
  const address = (server) => nbt.text(server.get("ip")).trim().toLowerCase();
  const known = new Set((target ? target.list : []).map(address));
  const missing = source.list.filter((server) => !known.has(address(server)));
  if (missing.length === 0) {
    return 0;
  }
  const result = (target || source).data;
  result.root.set("servers", {
    type: nbt.LIST, value: { item: nbt.COMPOUND, values: [...(target ? target.list : []), ...missing] },
  });
  if (target) {
    await backup(file);
  }
  await packs.writeSafely(file, nbt.serialize(result));
  return missing.length;
}

/** Data Packs kommen in die gleichnamige Welt, sonst in die Sammlung. */
async function importDataPacks(mcDir, gameDir) {
  const saves = path.join(mcDir, "saves");
  let worlds = 0;
  let library = 0;
  let entries = [];
  try {
    entries = (await fs.readdir(saves, { withFileTypes: true })).filter((e) => e.isDirectory());
  } catch {
    // keine Welten
  }
  for (const { name } of entries) {
    const from = path.join(saves, name, "datapacks");
    if (await packs.exists(path.join(gameDir, "saves", name, "level.dat"))) {
      worlds += await copyMissing(from, packs.folder(gameDir, "data", name));
    } else {
      library += await copyMissing(from, packs.folder(gameDir, "data", packs.LIBRARY));
    }
  }
  return { worlds, library };
}

async function importAll(mcDir, gameDir) {
  await game.requireClosed(gameDir);
  const done = [];
  const failed = [];
  const step = async (name, action) => {
    try {
      const text = await action();
      if (text) {
        done.push(text);
      }
    } catch (error) {
      console.error("Import", name, error);
      failed.push(name);
    }
  };

  await step("Packs", async () => {
    const number = await copyMissing(path.join(mcDir, "resourcepacks"), packs.folder(gameDir, "resource"));
    return number && count(number, "Texture/Resource Pack", "Texture/Resource Packs");
  });
  await step("Shader", async () => {
    const number = await copyMissing(path.join(mcDir, "shaderpacks"), packs.folder(gameDir, "shader"));
    return number && count(number, "Shader Pack", "Shader Packs");
  });
  await step("Data Packs", async () => {
    const { worlds, library } = await importDataPacks(mcDir, gameDir);
    return [worlds && t("%s in gleichnamigen Welten", count(worlds, "Data Pack", "Data Packs")),
      library && t("%s in der Sammlung", count(library, "Data Pack", "Data Packs"))].filter(Boolean).join(", ");
  });
  await step(t("Serverliste"), async () => {
    const number = await importServers(mcDir, gameDir);
    return number && count(number, "Server", "Server");
  });
  // Zuletzt, damit die dort eingeschalteten Packs schon da sind
  await step(t("Einstellungen"), async () => {
    const source = path.join(mcDir, "options.txt");
    const target = path.join(gameDir, "options.txt");
    if (!(await packs.exists(source))) {
      return "";
    }
    const before = await packs.readOptions(gameDir);
    if (await packs.exists(target)) {
      await backup(target);
    }
    await packs.writeSafely(target, await fs.readFile(source));
    await packs.keepSelected(gameDir, before);
    return t("Minecraft-Einstellungen");
  });

  const message = done.length > 0 ? t("Übernommen: %s.", done.join(", ")) : t("Es gab nichts Neues zu übernehmen.");
  return { message: failed.length > 0 ? `${message} ${t("Nicht geklappt: %s.", failed.join(", "))}` : message };
}

module.exports = { importAll };
