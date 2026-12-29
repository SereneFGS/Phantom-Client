// Mods ein- und ausschalten, ohne sie zu entfernen. Ausgeschaltete Jars heißen <name>.jar.disabled, die lädt Fabric nicht.
// Die Einstellungen eines Mods liegen in config und bleiben, wie sie sind.
//
// Läuft Minecraft, sperrt Windows die Dateien. Dann wird die Änderung in vanta-mods.json im Spielordner vorgemerkt, genau
// wie es der Tab "Mods" im Spiel tut, und vor dem nächsten Start umgesetzt (applyPending).
//
// Mod-Profile: Je Profil steht in vanta-mod-profiles.json, welche Mods darin aus sind. Beim aktiven Profil zählt immer
// der Mods-Ordner, seine Liste wird erst beim Wechseln festgehalten. Neue Mods sind dadurch in jedem Profil an.
const fs = require("fs/promises");
const path = require("path");
const config = require("./config");
const jarinfo = require("./jarinfo");
const { isLocked } = require("./errors");
const game = require("./game");
const { t } = require("./lang");

const OFF = ".disabled";
const DEFAULT_PROFILE = "Standard";
/** Ohne sie läuft nichts, sie sind immer an. */
const ALWAYS_ON = ["fabric-api", "vantaclient"];

const pendingFile = (gameDir) => path.join(gameDir, "vanta-mods.json");
const profilesFile = (gameDir) => path.join(gameDir, "vanta-mod-profiles.json");

const isFixed = (jar) => ALWAYS_ON.includes(jar.id)
  || config.fabricApiJarPattern.test(jar.activeName) || config.clientJarPattern.test(jar.activeName);

/** Alle Fabric-Mods im Ordner, an und aus. */
async function readJars(modsDir) {
  const active = await jarinfo.readAll(modsDir);
  return [
    ...active.map((jar) => ({ ...jar, activeName: jar.fileName, enabled: true })),
    ...(await jarinfo.readOff(modsDir)).map((jar) => ({ ...jar, enabled: false })),
  ];
}

const plain = (text) => text.toLowerCase().replace(/[^a-z0-9]/g, "");

/** Liefert diese Jar den Mod id, selbst oder als Mod im Mod? (Von denen kennen wir nur den Dateinamen.) */
const provides = (jar, id) => jar.id === id || jar.provides.includes(id)
  || jar.nested.some((file) => plain(path.posix.basename(file)).includes(plain(id)));

/** Alle eingeschalteten Mods, die ohne off nicht mehr starten, auch über mehrere Ecken. */
function dependents(jars, off) {
  const gone = new Set(off);
  for (let found = true; found;) {
    found = false;
    const left = jars.filter((jar) => jar.enabled && !gone.has(jar));
    for (const jar of left) {
      const broken = Object.keys(jar.depends).some((id) =>
        [...gone].some((other) => provides(other, id)) && !left.some((other) => provides(other, id)));
      if (broken && !isFixed(jar)) {
        gone.add(jar);
        found = true;
      }
    }
  }
  return [...gone].filter((jar) => !off.includes(jar));
}

/** Ausgeschaltete Mods, die on zum Starten braucht, auch über mehrere Ecken. */
function requirements(jars, on) {
  const wanted = new Set(on);
  for (const jar of wanted) { // wächst beim Durchgehen
    for (const id of Object.keys(jar.depends)) {
      if (![...jars.filter((other) => other.enabled), ...wanted].some((other) => provides(other, id))) {
        const missing = jars.find((other) => !other.enabled && provides(other, id));
        if (missing) {
          wanted.add(missing);
        }
      }
    }
  }
  return [...wanted].filter((jar) => !on.includes(jar));
}

/** Warum sich diese Jar nicht einschalten lässt, "" = geht. */
function obstacle(jars, jar) {
  const active = jars.filter((other) => other.enabled && other !== jar);
  const same = active.find((other) => other.id === jar.id);
  if (same) {
    return t("%s ist schon in einer anderen Version an (%s).", jar.id, same.fileName);
  }
  const enemy = active.find((other) => jarinfo.conflict(jar, other));
  return enemy ? t("%s verträgt sich nicht mit %s.", jar.id, enemy.id) : "";
}

/** Benennt alles um. Klappt eine Datei nicht, bleiben alle, wie sie waren. */
async function renameAll(modsDir, jars, on) {
  const done = [];
  try {
    for (const jar of jars) {
      const from = path.join(modsDir, jar.fileName);
      const to = path.join(modsDir, on ? jar.activeName : jar.activeName + OFF);
      if (!on) {
        await fs.rm(to, { force: true }); // alte ausgeschaltete Kopie derselben Datei
      }
      await fs.rename(from, to);
      done.push([from, to]);
    }
  } catch (error) {
    for (const [from, to] of done.reverse()) {
      await fs.rename(to, from).catch((e) => console.error("Zurückbenennen", to, e));
    }
    throw error;
  }
}

async function readJson(file) {
  try {
    const data = JSON.parse(await fs.readFile(file, "utf8"));
    return data && typeof data === "object" ? data : {};
  } catch {
    return {}; // fehlt oder beschädigt
  }
}

async function writeJson(file, data) {
  await fs.mkdir(path.dirname(file), { recursive: true });
  await fs.writeFile(file + ".neu", JSON.stringify(data, null, 2));
  await fs.rename(file + ".neu", file);
}

// ---------------------------------------------------------------------------------------------------------------
// Vormerken
// ---------------------------------------------------------------------------------------------------------------

/** @returns {Promise<Record<string, boolean>>} Mod-ID → soll an sein */
async function pending(gameDir) {
  const { pending: marks } = await readJson(pendingFile(gameDir));
  return Object.fromEntries(Object.entries(marks && typeof marks === "object" ? marks : {})
    .filter(([, on]) => typeof on === "boolean"));
}

async function savePending(gameDir, marks) {
  if (Object.keys(marks).length === 0) {
    await fs.rm(pendingFile(gameDir), { force: true });
  } else {
    await writeJson(pendingFile(gameDir), { pending: marks });
  }
}

/** Benennt um, oder merkt es vor, wenn das Spiel die Dateien gerade benutzt. @returns {Promise<boolean>} sofort? */
async function change(modsDir, gameDir, jars, on) {
  const marks = await pending(gameDir);
  let now = true;
  try {
    // Nicht jede Jar ist gesperrt. Umbenannt könnte das laufende Spiel aber nichts mehr daraus nachladen
    if (jars.length > 0 && await game.isRunning(gameDir)) {
      now = false;
      jars.forEach((jar) => { marks[jar.id] = on; });
    } else {
      await renameAll(modsDir, jars, on);
      jars.forEach((jar) => delete marks[jar.id]);
    }
  } catch (error) {
    if (!isLocked(error)) {
      throw error;
    }
    now = false;
    jars.forEach((jar) => { marks[jar.id] = on; });
  }
  await savePending(gameDir, marks);
  return now;
}

/**
 * Setzt vorgemerkte Änderungen um. Vor dem Start und beim Öffnen der Liste.
 * @returns {Promise<string>} Hinweis für den Nutzer oder ""
 */
async function applyPending(modsDir, gameDir) {
  const marks = await pending(gameDir);
  if (Object.keys(marks).length === 0) {
    return "";
  }
  if (await game.isRunning(gameDir)) {
    return t("Vorgemerkte Mod-Änderungen kommen erst, wenn Minecraft geschlossen ist.");
  }
  const problems = [];
  try {
    const off = (await readJars(modsDir)).filter((jar) => jar.enabled && marks[jar.id] === false && !isFixed(jar));
    await renameAll(modsDir, off, false);
    for (const id of Object.keys(marks).filter((key) => marks[key])) {
      const jars = await readJars(modsDir);
      const jar = jars.find((other) => other.id === id && !other.enabled);
      if (!jar || jars.some((other) => other.id === id && other.enabled)) {
        continue; // entfernt oder schon an
      }
      const problem = obstacle(jars, jar);
      if (problem) {
        problems.push(problem);
      } else {
        await renameAll(modsDir, [jar], true);
      }
    }
  } catch (error) {
    if (isLocked(error)) {
      return t("Vorgemerkte Mod-Änderungen kommen erst, wenn Minecraft geschlossen ist.");
    }
    throw error;
  }
  await savePending(gameDir, {});
  return problems.join(" ");
}

// ---------------------------------------------------------------------------------------------------------------
// Schalten
// ---------------------------------------------------------------------------------------------------------------

const LATER = () => t("Minecraft läuft noch. Vorgemerkt, wird vor dem nächsten Start umgesetzt.");

/**
 * @param {boolean} force beim Ausschalten auch alle Mods ausschalten, die diesen brauchen
 * @returns {Promise<{message?: string, confirm?: string}>} confirm: Rückfrage, es wurde noch nichts geändert
 */
async function setEnabled(modsDir, gameDir, fileName, on, force) {
  const jars = await readJars(modsDir);
  const jar = jars.find((other) => other.fileName === fileName);
  if (!jar) {
    throw new Error(t("Diese Datei ist kein Fabric-Mod oder nicht mehr da."));
  }
  if (isFixed(jar)) {
    throw new Error(t("Fabric API und der Client selbst lassen sich nicht ausschalten."));
  }
  if (jar.enabled === on) {
    // Schon so. Nur eine Vormerkung für das Gegenteil zurücknehmen
    const marks = await pending(gameDir);
    delete marks[jar.id];
    await savePending(gameDir, marks);
    return {};
  }
  if (on) {
    const problem = obstacle(jars, jar);
    if (problem) {
      throw new Error(problem);
    }
    const needed = requirements(jars, [jar]);
    const now = await change(modsDir, gameDir, [...needed, jar], true);
    const also = needed.length > 0 ? t("Dazu eingeschaltet, weil gebraucht: %s.", needed.map((n) => n.id).join(", ")) : "";
    return { message: [now ? "" : LATER(), also].filter(Boolean).join(" ") };
  }
  const users = dependents(jars, [jar]);
  if (users.length > 0 && !force) {
    return { confirm: t("Wird gebraucht von: %s. Noch einmal klicken schaltet sie mit aus.", users.map((u) => u.id).join(", ")) };
  }
  return { message: (await change(modsDir, gameDir, [jar, ...users], false)) ? "" : LATER() };
}

async function setAll(modsDir, gameDir, on) {
  let jars = await readJars(modsDir);
  if (!on) {
    return { message: (await change(modsDir, gameDir, jars.filter((jar) => jar.enabled && !isFixed(jar)), false)) ? "" : LATER() };
  }
  const chosen = [];
  const problems = [];
  for (const jar of jars.filter((other) => !other.enabled)) {
    const problem = obstacle(jars, jar);
    if (problem) {
      problems.push(problem);
      continue;
    }
    chosen.push(jar);
    jars = jars.map((other) => (other === jar ? { ...jar, enabled: true } : other)); // für die Prüfung der nächsten
  }
  const now = await change(modsDir, gameDir, chosen, true);
  return { message: [now ? "" : LATER(), ...problems].filter(Boolean).join(" ") };
}

// ---------------------------------------------------------------------------------------------------------------
// Mod-Profile
// ---------------------------------------------------------------------------------------------------------------

async function readProfiles(gameDir) {
  const data = await readJson(profilesFile(gameDir));
  const profiles = new Map([[DEFAULT_PROFILE, []]]);
  for (const [name, off] of Object.entries(data.profiles || {})) {
    if (Array.isArray(off)) {
      profiles.set(name, off.filter((id) => typeof id === "string"));
    }
  }
  return { active: profiles.has(data.active) ? data.active : DEFAULT_PROFILE, profiles };
}

const saveProfiles = (gameDir, { active, profiles }) =>
  writeJson(profilesFile(gameDir), { active, profiles: Object.fromEntries(profiles) });

async function listProfiles(gameDir) {
  const { active, profiles } = await readProfiles(gameDir);
  return { active, names: [...profiles.keys()] };
}

const offIds = async (modsDir) => {
  const jars = await readJars(modsDir);
  return jars.filter((jar) => !jar.enabled && !jars.some((other) => other.enabled && other.id === jar.id)).map((jar) => jar.id);
};

/** Wechselt das Profil und benennt die Mods passend um. */
async function selectProfile(modsDir, gameDir, name) {
  const data = await readProfiles(gameDir);
  if (!data.profiles.has(name)) {
    throw new Error(t("Dieses Mod-Profil gibt es nicht mehr."));
  }
  if (data.active === name) {
    return {};
  }
  if (await game.isRunning(gameDir)) {
    throw new Error(t("Die Datei wird gerade benutzt. Schließ zuerst Minecraft."));
  }
  const waiting = await applyPending(modsDir, gameDir); // gehört noch zum alten Profil
  if (Object.keys(await pending(gameDir)).length > 0) {
    throw new Error(waiting);
  }
  data.profiles.set(data.active, await offIds(modsDir));
  const off = data.profiles.get(name);
  const jars = await readJars(modsDir);
  const switchOff = jars.filter((jar) => jar.enabled && off.includes(jar.id) && !isFixed(jar));
  const problems = [];
  try {
    await renameAll(modsDir, switchOff, false);
    try {
      let left = await readJars(modsDir);
      const switchOn = [];
      for (const jar of left.filter((other) => !other.enabled && !off.includes(other.id))) {
        const problem = obstacle(left, jar);
        if (problem) {
          problems.push(problem);
        } else {
          switchOn.push(jar);
          left = left.map((other) => (other === jar ? { ...jar, enabled: true } : other));
        }
      }
      await renameAll(modsDir, switchOn, true);
    } catch (error) {
      const names = switchOff.map((jar) => jar.activeName);
      await renameAll(modsDir, (await readJars(modsDir)).filter((jar) => !jar.enabled && names.includes(jar.activeName)), true);
      throw error;
    }
  } catch (error) {
    if (isLocked(error)) {
      throw new Error(t("Die Datei wird gerade benutzt. Schließ zuerst Minecraft."));
    }
    throw error;
  }
  data.active = name;
  await saveProfiles(gameDir, data);
  return { message: [t("Mod-Profil „%s“ ist aktiv.", name), ...problems].join(" ") };
}

/** Neues Profil mit dem jetzigen Stand, danach ist es aktiv. */
async function createProfile(modsDir, gameDir, rawName) {
  const name = String(rawName || "").trim().slice(0, 30);
  if (!name || name === "__proto__") {
    throw new Error(t("Gib dem Mod-Profil einen Namen."));
  }
  const data = await readProfiles(gameDir);
  if ([...data.profiles.keys()].some((other) => other.toLowerCase() === name.toLowerCase())) {
    throw new Error(t("Ein Mod-Profil mit diesem Namen gibt es schon."));
  }
  const off = await offIds(modsDir);
  data.profiles.set(data.active, off);
  data.profiles.set(name, off);
  data.active = name;
  await saveProfiles(gameDir, data);
  return { message: t("Mod-Profil „%s“ ist aktiv.", name) };
}

/** Löscht nur die Liste, nie einen Mod. Danach gilt das Standard-Profil. */
async function removeProfile(modsDir, gameDir, name) {
  if (name === DEFAULT_PROFILE) {
    throw new Error(t("Das Standard-Profil bleibt immer da."));
  }
  if ((await readProfiles(gameDir)).active === name) {
    await selectProfile(modsDir, gameDir, DEFAULT_PROFILE);
  }
  const data = await readProfiles(gameDir);
  data.profiles.delete(name);
  await saveProfiles(gameDir, data);
  return { message: t("Mod-Profil „%s“ wurde gelöscht. Die Mods sind noch da.", name) };
}

/** Damit der Client im Spiel den Launcher zum Neustarten findet. */
async function rememberLauncher(gameDir, exe, args) {
  try {
    await fs.access(gameDir);
    await writeJson(path.join(gameDir, "vanta-launcher.json"), { exe, args });
  } catch (error) {
    if (error.code !== "ENOENT") {
      console.error("Launcher-Pfad merken", error);
    }
  }
}

module.exports = {
  readJars, pending, applyPending, setEnabled, setAll, listProfiles, selectProfile, createProfile, removeProfile,
  rememberLauncher,
};
