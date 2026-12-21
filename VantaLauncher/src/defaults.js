// Mitgelieferte Mods. Die Jars liegen nie im Projekt, sie kommen beim ersten SPIELEN von Modrinth.
const config = require("./config");
const modrinth = require("./modrinth");
const mods = require("./mods");
const shadermods = require("./shadermods");
const { t } = require("./lang");

/** Sodium und Iris schaltet man im Launcher auch aus. Wer das getan hat, bekommt sie nicht wieder. */
async function installOne(modsDir, slug) {
  if (slug === "sodium" || slug === "iris") {
    const { known } = (await shadermods.state(modsDir))[slug];
    if (known) {
      return "";
    }
    if (slug === "sodium") {
      await shadermods.setSodium(modsDir, true);
      return "";
    }
    if (!(await shadermods.irisFits(modsDir))) {
      return t("Iris wurde nicht eingerichtet, weil es dein Sodium ändern würde. Unter Packs → Shader Packs kannst du es einschalten.");
    }
    await shadermods.setIris(modsDir, true);
    return "";
  }
  const project = (await modrinth.getProjects([slug])).get(slug);
  if (project && !(await mods.isInstalled(modsDir, project.id))) {
    await mods.install(modsDir, project.id);
  }
  return "";
}

/**
 * Installiert die mitgelieferten Mods, jeden nur ein einziges Mal. Wer einen entfernt, bekommt ihn nicht wieder.
 * Scheitert einer, kommen die anderen trotzdem, und beim nächsten SPIELEN gibt es einen neuen Versuch.
 * @param {string[]} done Mods, die schon einmal dran waren
 * @returns {Promise<{done: string[], notes: string[]}>}
 */
async function install(modsDir, done) {
  const finished = [...done];
  const notes = [];
  const failed = [];
  for (const slug of config.defaultMods.filter((name) => !done.includes(name))) {
    try {
      notes.push(await installOne(modsDir, slug));
      finished.push(slug);
    } catch (error) {
      console.error("Mitgelieferter Mod", slug, error);
      failed.push(slug);
    }
  }
  if (failed.length > 0) {
    notes.push(t("Ließ sich gerade nicht laden: %s.", failed.join(", ")));
  }
  return { done: finished, notes: notes.filter(Boolean) };
}

module.exports = { install };
