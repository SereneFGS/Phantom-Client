// Iris (Shader) und Sodium (mehr FPS) ein- und ausschalten. Geladen werden sie von Modrinth, erst wenn man sie einschaltet.
// Ausgeschaltete Jars heißen <name>.jar.aus, die lädt Fabric nicht.
//
// Iris läuft nur mit bestimmten Sodium-Versionen, oft nicht mit der neuesten. Welche passt, steht als Abhängigkeit an der
// Iris-Version auf Modrinth, und Sodium sperrt unpassende Iris-Versionen selbst ("breaks"). Beides beachten wir hier.
const fs = require("fs/promises");
const path = require("path");
const { isLocked } = require("./errors");
const jarinfo = require("./jarinfo");
const modrinth = require("./modrinth");
const mods = require("./mods");
const { t } = require("./lang");

const IRIS = { id: "iris", slug: "iris", title: "Iris" };
const SODIUM = { id: "sodium", slug: "sodium", title: "Sodium" };
const IRIS_PROJECT = "YL57xq9U"; // Projekt-ID auf Modrinth
const OFF = ".aus";

const byId = (jars, id) => jars.find((jar) => jar.id === id) || null;

async function state(modsDir) {
  const active = await jarinfo.readAll(modsDir);
  const off = await jarinfo.readAll(modsDir, OFF);
  const describe = (mod) => {
    const jar = byId(active, mod.id);
    const any = jar || byId(off, mod.id);
    return { known: !!any, enabled: !!jar, version: any ? any.version.split("+")[0] : "" };
  };
  return { iris: describe(IRIS), sodium: describe(SODIUM) };
}

async function rename(modsDir, from, to) {
  try {
    await fs.rename(path.join(modsDir, from), path.join(modsDir, to));
  } catch (error) {
    if (isLocked(error)) {
      throw new Error(t("Die Datei wird gerade benutzt. Schließ zuerst Minecraft."));
    }
    throw error;
  }
}

async function switchOff(modsDir, mod) {
  const jar = byId(await jarinfo.readAll(modsDir), mod.id);
  if (jar) {
    await fs.rm(path.join(modsDir, jar.fileName + OFF), { force: true });
    await rename(modsDir, jar.fileName, jar.fileName + OFF);
  }
}

/** Schaltet eine ausgeschaltete Jar wieder ein. @returns {Promise<boolean>} false, wenn es keine gibt */
async function switchOn(modsDir, jar) {
  if (!jar) {
    return false;
  }
  await rename(modsDir, jar.fileName, jar.fileName.slice(0, -OFF.length));
  return true;
}

async function latest(mod) {
  const version = await modrinth.latestVersion(mod.slug);
  if (!version) {
    throw new Error(t("%s gibt es noch nicht für diese Minecraft-Version.", mod.title));
  }
  return version;
}

/** Nur Versionen, die es wirklich gibt, und nie ein anderer Mod. */
async function sodiumFor(irisVersion) {
  const project = (await modrinth.getProjects([SODIUM.slug])).get(SODIUM.slug);
  const needed = irisVersion.dependencies.find((d) => project && d.project_id === project.id);
  return needed && needed.version_id ? modrinth.getVersion(needed.version_id) : latest(SODIUM);
}

/** Ließe sich Iris einrichten, ohne ein schon vorhandenes Sodium auszutauschen? */
async function irisFits(modsDir) {
  if (!byId(await jarinfo.readAll(modsDir), SODIUM.id)) {
    return (await state(modsDir)).sodium.known === false; // ausgeschaltetes Sodium bleibt aus
  }
  const needed = await sodiumFor(await latest(IRIS));
  return mods.isInstalled(modsDir, needed.project_id, needed.id);
}

async function setIris(modsDir, on) {
  if (!on) {
    await switchOff(modsDir, IRIS);
    return { message: t("Iris ist aus. Shader sind beim nächsten Start weg.") };
  }
  const active = await jarinfo.readAll(modsDir);
  const off = await jarinfo.readAll(modsDir, OFF);
  if (byId(active, IRIS.id)) {
    return { message: t("Iris ist schon an.") };
  }
  // Schon einmal benutzt: passt beides zusammen, reicht Umbenennen, auch ohne Internet
  const savedIris = byId(off, IRIS.id);
  const sodium = byId(active, SODIUM.id) || byId(off, SODIUM.id);
  if (savedIris && sodium && !jarinfo.conflict(savedIris, sodium)) {
    if (!byId(active, SODIUM.id)) {
      await switchOn(modsDir, sodium);
    }
    await switchOn(modsDir, savedIris);
    return { message: t("Iris ist an. Shader gibt es ab dem nächsten Start von Minecraft.") };
  }

  const irisVersion = await latest(IRIS);
  const sodiumVersion = await sodiumFor(irisVersion);
  const before = byId(active, SODIUM.id);
  await mods.replaceWith(modsDir, [sodiumVersion, irisVersion], before ? [before.fileName] : []);
  for (const old of off.filter((jar) => jar.id === IRIS.id || jar.id === SODIUM.id)) {
    await fs.rm(path.join(modsDir, old.fileName), { force: true });
  }
  const after = byId(await jarinfo.readAll(modsDir), SODIUM.id);
  const changed = before && after && before.version !== after.version
    ? " " + t("Sodium ist dafür jetzt Version %s, mit %s läuft Iris nicht.",
      after.version.split("+")[0], before.version.split("+")[0])
    : "";
  return { message: t("Iris ist an. Shader gibt es ab dem nächsten Start von Minecraft.") + changed };
}

async function setSodium(modsDir, on) {
  const active = await jarinfo.readAll(modsDir);
  if (on) {
    if (!byId(active, SODIUM.id) && !(await switchOn(modsDir, byId(await jarinfo.readAll(modsDir, OFF), SODIUM.id)))) {
      await mods.replaceWith(modsDir, [await latest(SODIUM)], []);
    }
    return { message: t("Sodium ist an, ab dem nächsten Start von Minecraft.") };
  }
  const users = active.filter((jar) => jar.id !== IRIS.id && Object.hasOwn(jar.depends, SODIUM.id));
  if (users.length > 0) {
    throw new Error(t("Sodium wird gebraucht von: %s.", users.map((jar) => jar.fileName).join(", ")));
  }
  const hadIris = !!byId(active, IRIS.id);
  await switchOff(modsDir, IRIS); // Iris startet ohne Sodium nicht
  await switchOff(modsDir, SODIUM);
  return { message: hadIris ? t("Sodium und Iris sind aus, Iris braucht Sodium.") : t("Sodium ist aus.") };
}

module.exports = { IRIS_PROJECT, state, irisFits, setIris, setSodium };
