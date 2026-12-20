// Bereich "Mods": installierte Mods erkennen, Mods mit Pflicht-Abhängigkeiten installieren, aktualisieren und entfernen.
// Nur was hier auf Klick passiert, ändert fremde Mods. SPIELEN fasst sie nie an.
const crypto = require("crypto");
const fs = require("fs/promises");
const path = require("path");
const config = require("./config");
const jarinfo = require("./jarinfo");
const modlist = require("./modlist");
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
  } catch (error) {
    if (error.code === "ENOENT") {
      return [];
    }
    throw error;
  }
}

/** Fabric API und Client hält der Launcher selbst aktuell, sie lassen sich nicht entfernen. */
function isManaged(fileName) {
  return config.fabricApiJarPattern.test(fileName) || config.clientJarPattern.test(fileName);
}

/** Eintrag für die gespeicherte Liste aus den Modrinth-Daten. */
function toEntry(fileName, sha512, version, project) {
  return {
    fileName,
    sha512,
    projectId: version.project_id,
    versionId: version.id,
    versionNumber: version.version_number,
    published: version.date_published,
    title: project ? project.title : version.name,
    iconUrl: project ? project.iconUrl : "",
    pageUrl: project ? project.pageUrl : "",
    dependencies: version.dependencies.map((d) => ({
      projectId: d.project_id, versionId: d.version_id, fileName: d.file_name, type: d.dependency_type,
    })),
  };
}

/**
 * Alle Jars im Mods-Ordner mit ihrem Eintrag (null, wenn nicht von Modrinth). Bekannte Jars kommen aus der
 * gespeicherten Liste, nur unbekannte werden bei Modrinth nachgeschlagen.
 * @returns {Promise<{jars: {fileName, entry}[], offline: boolean}>} offline: unbekannte Jars ließen sich nicht prüfen
 */
async function scan(modsDir) {
  const fileNames = await listJars(modsDir);
  modlist.keepOnly(fileNames);
  const jars = [];
  for (const fileName of fileNames) {
    const sha512 = await hashFile(path.join(modsDir, fileName));
    jars.push({ fileName, sha512, entry: modlist.find(fileName, sha512) });
  }
  const unknown = jars.filter((jar) => !jar.entry);
  let offline = false;
  if (unknown.length > 0) {
    try {
      const versions = await modrinth.versionsFromHashes(unknown.map((jar) => jar.sha512));
      const projects = await modrinth.getProjects([...new Set([...versions.values()].map((v) => v.project_id))]);
      for (const jar of unknown) {
        const version = versions.get(jar.sha512);
        jar.entry = version ? toEntry(jar.fileName, jar.sha512, version, projects.get(version.project_id)) : null;
      }
      modlist.add(unknown.filter((jar) => jar.entry).map((jar) => jar.entry));
    } catch (error) {
      console.error("Mods erkennen", error);
      offline = true;
    }
  }
  return { jars, offline };
}

/** Liste für die Oberfläche. */
async function list(modsDir) {
  const { jars, offline } = await scan(modsDir);
  const mods = jars.map(({ fileName, entry }) => ({
    fileName,
    id: entry ? entry.projectId : null,
    title: entry ? entry.title : config.clientJarPattern.test(fileName) ? "Phantom Client" : fileName,
    version: entry ? entry.versionNumber : "",
    iconUrl: entry ? entry.iconUrl : "",
    pageUrl: entry ? entry.pageUrl : "",
    managed: isManaged(fileName),
  }));
  return { mods, offline };
}

/** Neuere Versionen für die installierten Mods. @returns {Promise<{fileName, versionId, version}[]>} */
async function updates(modsDir) {
  const { jars } = await scan(modsDir);
  const active = await jarinfo.readAll(modsDir);
  const fileOf = (id) => (active.find((jar) => jar.id === id) || {}).fileName;
  // Zu Iris gehört eine feste Sodium-Version. Zusammen neu kommen beide, wenn man Iris aktualisiert (siehe update)
  const pinned = fileOf("iris") ? fileOf("sodium") : undefined;
  const own = jars.filter((jar) => jar.entry && !isManaged(jar.fileName) && jar.fileName !== pinned);
  const latest = await modrinth.latestVersions(own.map((jar) => jar.entry));
  return own.filter(({ entry }) => {
    const version = latest.get(entry.sha512);
    return version && version.id !== entry.versionId && Date.parse(version.date_published) > Date.parse(entry.published);
  }).map(({ fileName, entry }) => {
    const version = latest.get(entry.sha512);
    return { fileName, versionId: version.id, version: version.version_number };
  });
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

const fits = (version) => version
  && version.game_versions.includes(config.minecraftVersion) && version.loaders.includes("fabric");

/**
 * Stellt zusammen, was für eine Version geladen werden muss: sie selbst und alle fehlenden Pflicht-Abhängigkeiten.
 * @param {object[]} installed Einträge, die im Ordner bleiben
 */
async function makePlan(installed, root) {
  const titleOf = async (id) => ((await modrinth.getProjects([id])).get(id) || { title: id }).title;
  const have = new Set(installed.map((entry) => entry.projectId));
  const versions = [];
  const external = [];
  const queue = [{ version: root }];
  while (queue.length > 0) {
    const next = queue.shift();
    if (next.id && have.has(next.id)) {
      continue;
    }
    const version = next.version
      || (next.versionId ? await modrinth.getVersion(next.versionId) : await modrinth.latestVersion(next.id));
    if (!fits(version)) {
      throw new Error(`${await titleOf(next.id || version.project_id)} gibt es nicht für Fabric `
        + config.minecraftVersion + (next.neededBy ? `, wird aber von ${next.neededBy} gebraucht.` : "."));
    }
    if (have.has(version.project_id)) {
      continue;
    }
    have.add(version.project_id);
    versions.push(version);
    for (const d of version.dependencies.filter((dep) => dep.dependency_type === "required")) {
      if (d.project_id || d.version_id) {
        queue.push({ id: d.project_id, versionId: d.version_id, neededBy: version.name });
      } else if (d.file_name) {
        external.push(d.file_name);
      }
    }
  }

  const projects = await modrinth.getProjects(versions.map((v) => v.project_id));
  const files = versions.map(pickFile);
  const entries = versions.map((v, i) => toEntry(files[i].name, files[i].sha512, v, projects.get(v.project_id)));

  // Unverträglichkeiten in beide Richtungen: neue gegen alle, installierte gegen neue
  const all = [...installed, ...entries];
  for (const entry of all) {
    for (const d of entry.dependencies.filter((dep) => dep.type === "incompatible")) {
      const other = all.find((e) => e !== entry && (entries.includes(e) || entries.includes(entry))
        && (d.versionId ? e.versionId === d.versionId : e.projectId === d.projectId));
      if (other) {
        throw new Error(`${entry.title} verträgt sich nicht mit ${other.title}.`);
      }
    }
  }
  return { files, entries, external };
}

async function deleteJar(modsDir, fileName) {
  try {
    await fs.rm(path.join(modsDir, fileName), { force: true });
  } catch (error) {
    if (["EBUSY", "EPERM", "EACCES"].includes(error.code)) {
      throw new Error("Die Datei wird gerade benutzt. Schließ zuerst Minecraft.");
    }
    throw error;
  }
}

/**
 * Lädt erst alles unter Zwischennamen, die Fabric nicht beachtet. Klappt etwas nicht, bleibt der Ordner, wie er war.
 * @param {string[]} oldFiles Jars, die durch das Update ersetzt werden
 */
async function applyPlan(modsDir, plan, oldFiles) {
  const present = (await listJars(modsDir)).filter((f) => !oldFiles.includes(f)).map((f) => f.toLowerCase());
  const clash = plan.files.find((f) => present.includes(f.name.toLowerCase()));
  if (clash) {
    throw new Error(`Im Mods-Ordner liegt schon eine andere Datei namens ${clash.name}.`);
  }
  await fs.mkdir(modsDir, { recursive: true });
  const temp = (file) => path.join(modsDir, file.name + ".neu");
  try {
    for (const file of plan.files) {
      await download(file.url, temp(file), file.sha512);
    }
    for (const oldFile of oldFiles) {
      await deleteJar(modsDir, oldFile);
    }
    for (const file of plan.files) {
      await fs.rename(temp(file), path.join(modsDir, file.name));
    }
  } finally {
    for (const file of plan.files) {
      await fs.rm(temp(file), { force: true });
    }
  }
  modlist.add(plan.entries);
  return { titles: plan.entries.map((e) => e.title), external: plan.external };
}

/** Einträge aller installierten Mods. Ohne sichere Erkennung wird nichts installiert, sonst drohen doppelte Mods. */
async function installedEntries(modsDir) {
  const { jars, offline } = await scan(modsDir);
  if (offline) {
    throw new Error("Modrinth ist gerade nicht erreichbar.");
  }
  return jars.filter((jar) => jar.entry).map((jar) => jar.entry);
}

/**
 * Installiert einen Mod und alle fehlenden Pflicht-Abhängigkeiten.
 * @returns {Promise<{titles: string[], external: string[]}>} external: gebraucht, aber nicht auf Modrinth vorhanden
 */
async function install(modsDir, projectId) {
  const installed = await installedEntries(modsDir);
  const existing = installed.find((entry) => entry.projectId === projectId);
  if (existing) {
    throw new Error(`${existing.title} ist schon installiert.`);
  }
  const version = await modrinth.latestVersion(projectId);
  if (!version) {
    throw new Error(`Diesen Mod gibt es nicht für Fabric ${config.minecraftVersion}.`);
  }
  return applyPlan(modsDir, await makePlan(installed, version), []);
}

/** Ersetzt einen installierten Mod durch eine neuere Version aus updates(). */
async function update(modsDir, fileName, versionId) {
  const installed = await installedEntries(modsDir);
  const old = installed.find((entry) => entry.fileName === fileName);
  if (!old || isManaged(fileName)) {
    throw new Error("Dieser Mod lässt sich hier nicht aktualisieren.");
  }
  const version = await modrinth.getVersion(versionId);
  if (version.project_id !== old.projectId) {
    throw new Error("Die neue Version gehört zu einem anderen Mod.");
  }
  const active = await jarinfo.readAll(modsDir);
  const sodium = active.find((jar) => jar.id === "sodium");
  if (sodium && active.some((jar) => jar.id === "iris" && jar.fileName === fileName)) {
    const needed = version.dependencies.find((d) => d.version_id && d.dependency_type === "required"
      && installed.some((entry) => entry.fileName === sodium.fileName && entry.projectId === d.project_id));
    if (needed) {
      return replaceWith(modsDir, [await modrinth.getVersion(needed.version_id), version], [sodium.fileName, fileName]);
    }
  }
  return applyPlan(modsDir, await makePlan(installed.filter((entry) => entry !== old), version), [fileName]);
}

/** Installiert genau diese Modrinth-Versionen samt Abhängigkeiten und entfernt dafür oldFiles. */
async function replaceWith(modsDir, versions, oldFiles) {
  const installed = (await installedEntries(modsDir)).filter((entry) => !oldFiles.includes(entry.fileName));
  const plan = { files: [], entries: [], external: [] };
  for (const version of versions) {
    const part = await makePlan([...installed, ...plan.entries], version);
    Object.keys(plan).forEach((key) => plan[key].push(...part[key]));
  }
  // Passt eine Jar schon, bleibt sie liegen. Sonst fehlte sie, wenn der Download scheitert
  const keep = new Set(plan.files.map((f) => f.name).filter((name) => oldFiles.includes(name)));
  plan.files = plan.files.filter((f) => !keep.has(f.name));
  return applyPlan(modsDir, plan, oldFiles.filter((name) => !keep.has(name)));
}

/** Kopiert eigene Mod-Jars in den Mods-Ordner. */
async function addLocal(modsDir, sources) {
  const added = [];
  const problems = [];
  await fs.mkdir(modsDir, { recursive: true });
  for (const source of sources) {
    const name = path.basename(source);
    try {
      const info = /\.jar$/i.test(name) ? await jarinfo.read(source) : null;
      if (!info) {
        throw new Error("Das ist kein Fabric-Mod.");
      }
      if (isManaged(name) || info.id === "phantomclient") {
        throw new Error("Diese Datei verwaltet der Launcher selbst.");
      }
      const same = (await jarinfo.readAll(modsDir)).find((jar) => jar.id === info.id);
      if (same) {
        throw new Error(`Der Mod ist schon installiert (${same.fileName}). Entferne ihn zuerst.`);
      }
      if ((await listJars(modsDir)).some((f) => f.toLowerCase() === name.toLowerCase())) {
        throw new Error("Eine Datei mit diesem Namen gibt es schon.");
      }
      const temp = path.join(modsDir, name + ".neu");
      await fs.copyFile(source, temp);
      await fs.rename(temp, path.join(modsDir, name));
      added.push(name);
    } catch (error) {
      problems.push(`${name}: ${error.message}`);
    }
  }
  if (added.length === 0) {
    throw new Error(problems.join(" ") || "Nichts ausgewählt.");
  }
  return { message: [`Hinzugefügt: ${added.join(", ")}.`, ...problems].join(" ") };
}

/**
 * Installiert die mitgelieferten Mods, jeden nur ein einziges Mal. Wer einen entfernt, bekommt ihn nicht wieder.
 * @param {string[]} done Mods, die schon einmal dran waren
 * @returns {Promise<string[]>} Mods, die jetzt erledigt sind
 */
async function installDefaults(modsDir, done) {
  const open = config.defaultMods.filter((slug) => !done.includes(slug));
  if (open.length === 0) {
    return done;
  }
  const projects = await modrinth.getProjects(open);
  const finished = [...done];
  for (const slug of open) {
    const { id } = projects.get(slug);
    if (!(await installedEntries(modsDir)).some((entry) => entry.projectId === id)) {
      await install(modsDir, id);
    }
    finished.push(slug);
  }
  return finished;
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
    const { jars, offline } = await scan(modsDir);
    const target = jars.find((jar) => jar.fileName === fileName);
    if (offline && (!target || !target.entry)) {
      return { confirm: "Modrinth ist nicht erreichbar. Ob sich diese Datei wieder installieren lässt, ist unklar." };
    }
    if (!target || !target.entry) {
      return { confirm: "Diese Datei ist nicht von Modrinth und lässt sich hier nicht wieder installieren." };
    }
    const users = jars.filter((jar) => jar !== target && jar.entry && jar.entry.dependencies
      .some((d) => d.type === "required"
        && (d.projectId === target.entry.projectId || d.versionId === target.entry.versionId)));
    if (users.length > 0) {
      return { confirm: `Wird gebraucht von: ${users.map((jar) => jar.entry.title).join(", ")}.` };
    }
  }
  await deleteJar(modsDir, fileName);
  modlist.keepOnly(await listJars(modsDir));
  return {};
}

module.exports = { list, updates, install, update, replaceWith, addLocal, installDefaults, remove };
