// Prüft, ob alles da ist, was zum Spielen gebraucht wird, und sagt, was fehlt und wer es nachlädt.
const fs = require("fs");
const path = require("path");
const config = require("./config");
const jarinfo = require("./jarinfo");
const mc = require("./minecraft");
const { t } = require("./lang");

const OK = "ok";
const LATER = "later"; // fehlt, kommt aber von selbst
const MISSING = "missing";

function readJson(file) {
  try {
    return JSON.parse(fs.readFileSync(file, "utf8"));
  } catch {
    return null;
  }
}

/** Minecraft bringt sein eigenes Java mit. Je nach Launcher-Version liegt es an einem anderen Ort. */
function findJava(mcDir, component) {
  const localAppData = process.env.LOCALAPPDATA || "";
  const roots = [
    path.join(mcDir, "runtime"),
    path.join(localAppData, "Packages", "Microsoft.4297127D64EC6_8wekyb3d8bbwe", "LocalCache", "Local", "runtime"),
    path.join(process.env["ProgramFiles(x86)"] || "C:\\Program Files (x86)", "Minecraft Launcher", "runtime"),
  ];
  return roots
    .map((root) => path.join(root, component, "windows-x64", component, "bin", "javaw.exe"))
    .find((file) => fs.existsSync(file)) || null;
}

/** Mods, denen etwas fehlt. Nur Pflicht-Abhängigkeiten, die Fabric beim Start auch verlangt. */
async function modProblems(modsDir) {
  const names = fs.existsSync(modsDir) ? fs.readdirSync(modsDir).filter((f) => /\.jar$/i.test(f)) : [];
  const jars = await jarinfo.readAll(modsDir);
  const problems = names.filter((name) => !jars.some((jar) => jar.fileName === name))
    .map((name) => t("%s ist beschädigt oder kein Fabric-Mod.", name));
  // Mods in Mods kennen wir nur am Dateinamen, z. B. META-INF/jars/cloth-config-15.0.jar
  const plain = (text) => text.toLowerCase().replace(/[^a-z0-9]/g, "");
  const nested = jars.flatMap((jar) => jar.nested).map(plain);
  const present = new Set(["minecraft", "java", "fabricloader", "fabric-loader"]);
  for (const jar of jars) {
    [jar.id, ...jar.provides].forEach((id) => present.add(id));
    if (jars.some((other) => other !== jar && other.id === jar.id && other.fileName < jar.fileName)) {
      problems.push(t("%s ist doppelt vorhanden.", jar.id));
    }
  }
  for (const jar of jars) {
    const missing = Object.keys(jar.depends).filter((id) => !present.has(id) && !nested.some((file) => file.includes(plain(id))));
    if (missing.length > 0) {
      problems.push(t("%s braucht noch: %s.", jar.fileName, missing.join(", ")));
    }
  }
  return problems;
}

/** @returns {Promise<{title: string, state: string, info: string}[]>} */
async function run(mcDir, modsDir, launcherPath) {
  const result = [];
  const add = (title, state, info) => result.push({ title, state, info });
  const version = config.minecraftVersion;
  const play = t("Kommt beim nächsten SPIELEN.");
  const official = t("Lädt der Minecraft Launcher beim ersten Start.");

  const hasMinecraft = fs.existsSync(mcDir);
  add(t("Minecraft-Ordner"), hasMinecraft ? OK : MISSING,
    hasMinecraft ? mcDir : t("Starte einmal den offiziellen Minecraft Launcher und melde dich an."));
  const exe = mc.findOfficialLauncher(launcherPath);
  add(t("Minecraft Launcher"), exe || mc.hasStoreLauncher() ? OK : MISSING,
    exe || (mc.hasStoreLauncher() ? t("Aus dem Microsoft Store") : t("Nicht gefunden. Wähl ihn in den Einstellungen aus.")));

  const vanilla = readJson(path.join(mcDir, "versions", version, version + ".json"));
  const hasJar = fs.existsSync(path.join(mcDir, "versions", version, version + ".jar"));
  add(`Minecraft ${version}`, vanilla && hasJar ? OK : LATER, vanilla && hasJar ? t("Vorhanden") : official);
  const java = vanilla && vanilla.javaVersion ? vanilla.javaVersion : { component: "java-runtime-epsilon", majorVersion: 25 };
  const javaExe = findJava(mcDir, java.component);
  add(`Java ${java.majorVersion}`, javaExe ? OK : LATER, javaExe || official);

  const fabric = mc.fabricReady(mcDir);
  add(`Fabric ${config.loaderVersion}`, fabric ? OK : LATER, fabric ? t("Vorhanden") : play);
  const jars = await jarinfo.readAll(modsDir);
  const api = jars.find((jar) => config.fabricApiJarPattern.test(jar.fileName));
  add("Fabric API", api ? OK : LATER, api ? api.version : play);
  const client = jars.find((jar) => config.clientJarPattern.test(jar.fileName));
  add("Phantom Client", client ? OK : LATER, client ? client.version : play);

  const problems = await modProblems(modsDir);
  add("Mods", problems.length > 0 ? MISSING : OK, problems.join(" ") || t("%s Mods, alles vollständig", jars.length));
  return result;
}

module.exports = { run };
