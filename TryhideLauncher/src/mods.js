// Bereich "Mods": installierte Mods erkennen, Mods mit Pflicht-Abhängigkeiten installieren und entfernen.
// Was installiert ist, steht nur im Mods-Ordner selbst: Die Jars werden über ihre Prüfsumme bei Modrinth erkannt.
const crypto = require("crypto");
const fs = require("fs/promises");
const path = require("path");
const config = require("./config");
const modrinth = require("./modrinth");
const { download } = require("./net");

const hashCache = new Map(); // Pfad + Größe + Änderungszeit → SHA-512

async function hashFile(file) {
  const stat = await fs.stat(file);
  const key = `${file}|${stat.size}|${stat.mtimeMs}`;
  if (!hashCache.has(key)) {
    hashCache.set(key, crypto.createHash("sha512").update(await fs.readFile(file)).digest("hex"));
  }
  return hashCache.get(key);
}

async function listJars(modsDir) {
  try {
    return (await fs.readdir(modsDir)).filter((f) => /\.jar$/i.test(f)).sort();
  } catch {
    return [];
  }
}

/** Fabric API und Client hält der Launcher selbst aktuell, sie lassen sich nicht entfernen. */
function isManaged(fileName) {
  return /^fabric-api-.*\.jar$/i.test(fileName) || config.clientJarPattern.test(fileName);
}

/** Alle Jars im Mods-Ordner mit ihrer Modrinth-Version (null, wenn unbekannt). */
async function scan(modsDir) {
  const jars = [];
  for (const fileName of await listJars(modsDir)) {
    jars.push({ fileName, hash: await hashFile(path.join(modsDir, fileName)) });
  }
  const versions = await modrinth.versionsFromHashes(jars.map((jar) => jar.hash));
  return jars.map(({ fileName, hash }) => ({ fileName, version: versions.get(hash) || null }));
}

const dependencies = (version, type) => version.dependencies.filter((d) => d.dependency_type === type);

/** Liste für die Oberfläche. Ohne Internet gibt es nur die Dateinamen. */
async function list(modsDir) {
  let jars;
  let projects = new Map();
  let offline = false;
  try {
    jars = await scan(modsDir);
    projects = await modrinth.getProjects([...new Set(jars.filter((j) => j.version).map((j) => j.version.project_id))]);
  } catch (error) {
    console.error("Mods erkennen", error);
    offline = true;
    jars = (await listJars(modsDir)).map((fileName) => ({ fileName, version: null }));
  }
  const mods = jars.map(({ fileName, version }) => {
    const project = version && projects.get(version.project_id);
    const isClient = config.clientJarPattern.test(fileName);
    return {
      fileName,
      id: version ? version.project_id : null,
      title: project ? project.title : isClient ? "Tryhide Client" : fileName,
      version: version ? version.version_number : "",
      iconUrl: project ? project.iconUrl : "",
      pageUrl: project ? project.pageUrl : "",
      managed: isManaged(fileName),
    };
  });
  return { mods, offline };
}

/** Empfohlene Mods aus config.js mit Titel und Symbol von Modrinth. */
async function recommended() {
  const projects = await modrinth.getProjects(config.recommendedMods.map((mod) => mod.slug));
  return config.recommendedMods
    .filter((mod) => projects.has(mod.slug))
    .map((mod) => ({ ...projects.get(mod.slug), description: mod.description }));
}

function pickFile(version) {
  const file = version.files.find((f) => f.primary) || version.files[0];
  const url = file && new URL(file.url);
  // Namen und Adresse kommen aus dem Netz: nur eine Jar von Modrinth, nur direkt in den Mods-Ordner
  if (!file || url.protocol !== "https:" || url.host !== "cdn.modrinth.com"
    || !/^[^\\/:*?"<>|]+\.jar$/i.test(file.filename)) {
    throw new Error(`${version.name} enthält keine passende Jar.`);
  }
  return { url: file.url, name: file.filename, sha512: file.hashes.sha512 };
}

/**
 * Installiert einen Mod und alle fehlenden Pflicht-Abhängigkeiten. Erst wird alles geprüft, dann geladen. Klappt ein
 * Download nicht, werden die schon geladenen Dateien wieder entfernt.
 * @returns {Promise<{titles: string[], files: string[], external: string[]}>} external: nicht auf Modrinth vorhanden
 */
async function install(modsDir, projectId) {
  const installed = (await scan(modsDir)).filter((jar) => jar.version).map((jar) => jar.version);
  const have = new Set(installed.map((v) => v.project_id));
  const titleOf = async (id) => ((await modrinth.getProjects([id])).get(id) || { title: id }).title;
  if (have.has(projectId)) {
    throw new Error(`${await titleOf(projectId)} ist schon installiert.`);
  }

  const plan = [];
  const external = [];
  const queue = [{ id: projectId, versionId: null, neededBy: null }];
  while (queue.length > 0) {
    const next = queue.shift();
    if (next.id && have.has(next.id)) {
      continue;
    }
    const version = next.versionId ? await modrinth.getVersion(next.versionId) : await modrinth.latestVersion(next.id);
    if (!version || !version.game_versions.includes(config.minecraftVersion) || !version.loaders.includes("fabric")) {
      const title = await titleOf(next.id || version.project_id);
      throw new Error(`${title} gibt es nicht für Fabric ${config.minecraftVersion}`
        + (next.neededBy ? `, wird aber von ${next.neededBy} gebraucht.` : "."));
    }
    if (have.has(version.project_id)) {
      continue;
    }
    have.add(version.project_id);
    plan.push(version);
    for (const d of dependencies(version, "required")) {
      if (d.project_id || d.version_id) {
        queue.push({ id: d.project_id, versionId: d.version_id, neededBy: version.name });
      } else if (d.file_name) {
        external.push(d.file_name);
      }
    }
  }

  // Unverträglichkeiten in beide Richtungen: neue gegen alle, installierte gegen neue
  const all = [...installed, ...plan];
  for (const version of all) {
    for (const d of dependencies(version, "incompatible")) {
      const other = all.find((v) => v !== version && (plan.includes(v) || plan.includes(version))
        && (d.version_id ? v.id === d.version_id : v.project_id === d.project_id));
      if (other) {
        throw new Error(`${await titleOf(version.project_id)} verträgt sich nicht mit `
          + `${await titleOf(other.project_id)}.`);
      }
    }
  }

  const files = plan.map(pickFile);
  const present = new Set((await listJars(modsDir)).map((f) => f.toLowerCase()));
  const clash = files.find((f) => present.has(f.name.toLowerCase()));
  if (clash) {
    throw new Error(`Im Mods-Ordner liegt schon eine andere Datei namens ${clash.name}.`);
  }
  await fs.mkdir(modsDir, { recursive: true });
  const done = [];
  try {
    for (const file of files) {
      await download(file.url, path.join(modsDir, file.name), file.sha512);
      done.push(file.name);
    }
  } catch (error) {
    for (const name of done) {
      await fs.rm(path.join(modsDir, name), { force: true });
    }
    throw error;
  }
  const titles = plan.map((v) => v.name);
  try {
    const projects = await modrinth.getProjects(plan.map((v) => v.project_id));
    plan.forEach((v, i) => {
      titles[i] = (projects.get(v.project_id) || { title: v.name }).title;
    });
  } catch {
    // Installiert ist alles, nur die schönen Namen fehlen
  }
  return { titles, files: files.map((f) => f.name), external };
}

/**
 * Entfernt eine Jar. Ohne force kommt eine Rückfrage, wenn andere Mods sie brauchen oder sie nicht von Modrinth ist.
 * @returns {Promise<{confirm?: string}>} confirm: Rückfrage, es wurde noch nichts entfernt
 */
async function remove(modsDir, fileName, force) {
  if (!(await listJars(modsDir)).includes(fileName)) {
    return {}; // schon weg
  }
  if (isManaged(fileName)) {
    throw new Error("Diese Datei verwaltet der Launcher selbst.");
  }
  if (!force) {
    let jars;
    try {
      jars = await scan(modsDir);
    } catch {
      return { confirm: "Modrinth ist nicht erreichbar. Ob andere Mods diese Datei brauchen, ist unklar." };
    }
    const target = jars.find((jar) => jar.fileName === fileName);
    if (!target || !target.version) {
      return { confirm: "Diese Datei ist nicht von Modrinth und lässt sich hier nicht wieder installieren." };
    }
    const users = jars.filter((jar) => jar !== target && jar.version && dependencies(jar.version, "required")
      .some((d) => d.project_id === target.version.project_id || d.version_id === target.version.id));
    if (users.length > 0) {
      const projects = await modrinth.getProjects(users.map((jar) => jar.version.project_id));
      const names = users.map((jar) => (projects.get(jar.version.project_id) || { title: jar.fileName }).title);
      return { confirm: `Wird gebraucht von: ${names.join(", ")}.` };
    }
  }
  try {
    await fs.rm(path.join(modsDir, fileName));
  } catch (error) {
    if (["EBUSY", "EPERM", "EACCES"].includes(error.code)) {
      throw new Error("Die Datei wird gerade benutzt. Schließ zuerst Minecraft.");
    }
    throw error;
  }
  return {};
}

module.exports = { list, recommended, install, remove };
