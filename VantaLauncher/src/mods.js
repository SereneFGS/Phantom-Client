// Bereich "Mods": installierte Mods erkennen, Mods mit Pflicht-Abhängigkeiten installieren, aktualisieren und entfernen.
// Nur was hier auf Klick passiert, ändert fremde Mods. SPIELEN fasst sie nie an.
const fs = require("fs/promises");
const path = require("path");
const config = require("./config");
const hash = require("./hash");
const jarinfo = require("./jarinfo");
const modlist = require("./modlist");
const modrinth = require("./modrinth");
const modswitch = require("./modswitch");
const { isLocked } = require("./errors");
const { download } = require("./net");
const { t } = require("./lang");

/** @param {RegExp} pattern welche Dateien, ohne Angabe die eingeschalteten Jars */
async function listJars(modsDir, pattern = /\.jar$/i) {
  try {
    return (await fs.readdir(modsDir)).filter((f) => pattern.test(f)).sort();
  } catch (error) {
    if (error.code === "ENOENT") {
      return [];
    }
    throw error;
  }
}

/** Ausgeschaltete Jars, siehe modswitch.js. */
const listOff = (modsDir) => listJars(modsDir, /\.jar\.(?:disabled|aus)$/i);

/** Vergisst Einträge von Jars, die weder an noch aus im Ordner liegen. */
async function cleanList(modsDir) {
  modlist.keepOnly([...await listJars(modsDir), ...(await listOff(modsDir)).map(jarinfo.activeName)]);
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
 * @param {{off?: boolean}} options off: auch ausgeschaltete
 * @returns {Promise<{jars: {fileName, entry}[], offline: boolean}>} offline: unbekannte Jars ließen sich nicht prüfen
 */
async function scan(modsDir, { off = false } = {}) {
  const fileNames = [...await listJars(modsDir), ...(off ? await listOff(modsDir) : [])];
  await cleanList(modsDir);
  const jars = [];
  for (const fileName of fileNames) {
    const sha512 = await hash.sha512(path.join(modsDir, fileName));
    // Ein- und ausgeschaltet ist es derselbe Eintrag
    jars.push({ fileName, sha512, entry: modlist.find(jarinfo.activeName(fileName), sha512) });
  }
  const unknown = jars.filter((jar) => !jar.entry);
  let offline = false;
  if (unknown.length > 0) {
    try {
      const versions = await modrinth.versionsFromHashes(unknown.map((jar) => jar.sha512));
      const projects = await modrinth.getProjects([...new Set([...versions.values()].map((v) => v.project_id))]);
      for (const jar of unknown) {
        const version = versions.get(jar.sha512);
        jar.entry = version ? toEntry(jarinfo.activeName(jar.fileName), jar.sha512, version, projects.get(version.project_id)) : null;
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
async function list(modsDir, gameDir) {
  await modswitch.applyPending(modsDir, gameDir);
  const { jars, offline } = await scan(modsDir, { off: true });
  const infos = new Map((await modswitch.readJars(modsDir)).map((jar) => [jar.fileName, jar]));
  const marks = await modswitch.pending(gameDir);
  const enabled = (fileName) => /\.jar$/i.test(fileName);
  const wanted = (fileName) => marks[infos.get(fileName)?.id] ?? enabled(fileName);
  const mods = jars.map(({ fileName, entry }) => ({
    fileName,
    enabled: wanted(fileName),
    pending: wanted(fileName) !== enabled(fileName), // kommt erst vor dem nächsten Start
    switchable: infos.has(fileName),
    id: entry ? entry.projectId : null,
    title: entry ? entry.title : config.clientJarPattern.test(fileName) ? "Vanta Client" : jarinfo.activeName(fileName),
    version: entry ? entry.versionNumber : "",
    iconUrl: entry ? entry.iconUrl : "",
    pageUrl: entry ? entry.pageUrl : "",
    managed: isManaged(fileName),
  }));
  mods.sort((a, b) => a.title.localeCompare(b.title));
  return { mods, offline, profiles: await modswitch.listProfiles(gameDir) };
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
    throw new Error(t("%s enthält keine passende Jar.", version.name));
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
      const title = await titleOf(next.id || version.project_id);
      throw new Error(next.neededBy
        ? t("%s gibt es nicht für Fabric %s, wird aber von %s gebraucht.", title, config.minecraftVersion, next.neededBy)
        : t("%s gibt es nicht für Fabric %s.", title, config.minecraftVersion));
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
        throw new Error(t("%s verträgt sich nicht mit %s.", entry.title, other.title));
      }
    }
  }
  return { files, entries, external };
}

async function deleteJar(modsDir, fileName) {
  try {
    await fs.rm(path.join(modsDir, fileName), { force: true });
  } catch (error) {
    if (isLocked(error)) {
      throw new Error(t("Die Datei wird gerade benutzt. Schließ zuerst Minecraft."));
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
    throw new Error(t("Im Mods-Ordner liegt schon eine andere Datei namens %s.", clash.name));
  }
  await fs.mkdir(modsDir, { recursive: true });
  const temp = (file) => path.join(modsDir, file.name + ".neu");
  try {
    for (const file of plan.files) {
      await download(file.url, temp(file), { name: file.name, hash: `sha512:${file.sha512}` });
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
    throw new Error(t("Modrinth ist gerade nicht erreichbar."));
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
    throw new Error(t("%s ist schon installiert.", existing.title));
  }
  if (await isPresent(modsDir, projectId)) {
    throw new Error(t("Dieser Mod ist nur ausgeschaltet. Schalte ihn unter „Installiert“ wieder ein."));
  }
  const version = await modrinth.latestVersion(projectId);
  if (!version) {
    throw new Error(t("Diesen Mod gibt es nicht für Fabric %s.", config.minecraftVersion));
  }
  const plan = await makePlan(installed, version);
  const result = await applyPlan(modsDir, plan, []);
  // War eine Abhängigkeit nur ausgeschaltet, ist sie jetzt neu da. Die alte Kopie wäre beim Einschalten doppelt
  const ids = new Set((await jarinfo.readAll(modsDir)).filter((jar) => plan.files.some((f) => f.name === jar.fileName)).map((jar) => jar.id));
  for (const old of (await jarinfo.readOff(modsDir)).filter((jar) => ids.has(jar.id))) {
    await deleteJar(modsDir, old.fileName);
  }
  return result;
}

/** Ersetzt einen installierten Mod durch eine neuere Version aus updates(). */
async function update(modsDir, fileName, versionId) {
  const installed = await installedEntries(modsDir);
  const old = installed.find((entry) => entry.fileName === fileName);
  if (!old || isManaged(fileName)) {
    throw new Error(t("Dieser Mod lässt sich hier nicht aktualisieren."));
  }
  const version = await modrinth.getVersion(versionId);
  if (version.project_id !== old.projectId) {
    throw new Error(t("Die neue Version gehört zu einem anderen Mod."));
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
        throw new Error(t("Das ist kein Fabric-Mod."));
      }
      if (isManaged(name) || ["vantaclient", "phantomclient", "tryhideclient"].includes(info.id)) {
        throw new Error(t("Diese Datei verwaltet der Launcher selbst."));
      }
      const same = (await jarinfo.readAll(modsDir)).find((jar) => jar.id === info.id);
      if (same) {
        throw new Error(t("Der Mod ist schon installiert (%s). Entferne ihn zuerst.", same.fileName));
      }
      if ((await jarinfo.readOff(modsDir)).some((jar) => jar.id === info.id)) {
        throw new Error(t("Dieser Mod ist nur ausgeschaltet. Schalte ihn unter „Installiert“ wieder ein."));
      }
      if ((await listJars(modsDir)).some((f) => f.toLowerCase() === name.toLowerCase())) {
        throw new Error(t("Eine Datei mit diesem Namen gibt es schon."));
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
    throw new Error(problems.join(" ") || t("Nichts ausgewählt."));
  }
  return { message: [t("Hinzugefügt: %s.", added.join(", ")), ...problems].join(" ") };
}

/** Ist das Modrinth-Projekt schon im Mods-Ordner? versionId: dann nur genau diese Version. */
async function isInstalled(modsDir, projectId, versionId) {
  return (await installedEntries(modsDir)).some((entry) => entry.projectId === projectId
    && (!versionId || entry.versionId === versionId));
}

/** Wie isInstalled, zählt aber auch ausgeschaltete Mods. */
async function isPresent(modsDir, projectId) {
  const { jars } = await scan(modsDir, { off: true });
  return jars.some((jar) => jar.entry && jar.entry.projectId === projectId);
}

/**
 * Entfernt eine Jar, auch eine ausgeschaltete. Ohne force kommt eine Rückfrage, wenn andere Mods sie brauchen oder sie nicht von Modrinth ist.
 * @returns {Promise<{confirm?: string}>} confirm: Rückfrage, es wurde noch nichts entfernt
 */
async function remove(modsDir, fileName, force) {
  const isOff = (await listOff(modsDir)).includes(fileName);
  if (!isOff && !(await listJars(modsDir)).includes(fileName)) {
    return {}; // schon weg
  }
  if (isManaged(fileName)) {
    throw new Error(t("Diese Datei verwaltet der Launcher selbst."));
  }
  if (!force) {
    const { jars, offline } = await scan(modsDir, { off: isOff });
    const target = jars.find((jar) => jar.fileName === fileName);
    if (offline && (!target || !target.entry)) {
      return { confirm: t("Modrinth ist nicht erreichbar. Ob sich diese Datei wieder installieren lässt, ist unklar.") };
    }
    if (!target || !target.entry) {
      return { confirm: t("Diese Datei ist nicht von Modrinth und lässt sich hier nicht wieder installieren.") };
    }
    const users = isOff ? [] : jars.filter((jar) => jar !== target && jar.entry && jar.entry.dependencies
      .some((d) => d.type === "required"
        && (d.projectId === target.entry.projectId || d.versionId === target.entry.versionId)));
    if (users.length > 0) {
      return { confirm: t("Wird gebraucht von: %s.", users.map((jar) => jar.entry.title).join(", ")) };
    }
  }
  await deleteJar(modsDir, fileName);
  await cleanList(modsDir);
  return {};
}

module.exports = { list, updates, install, update, replaceWith, addLocal, isInstalled, isPresent, remove };
