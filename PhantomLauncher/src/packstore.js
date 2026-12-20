// Packs von Modrinth: suchen, Details zeigen, installieren und aktualisieren. Was installiert ist, sagt immer der Ordner,
// erkannt werden die Dateien an ihrer Prüfsumme. Ein- und Ausschalten macht packs.js.
const path = require("path");
const config = require("./config");
const hash = require("./hash");
const modrinth = require("./modrinth");
const packs = require("./packs");
const { download } = require("./net");
const { t } = require("./lang");

const any = (names) => names.map((name) => `categories:${name}`);
const none = (names) => names.map((name) => [`categories!=${name}`]);

// Modrinth kennt nur Resource Packs. Texture Packs sind die mit einem Stil und ohne Modelle, Sounds oder Sprachen
const STYLES = ["realistic", "simplistic", "themed", "vanilla-like"];
const MORE_THAN_TEXTURES = ["models", "audio", "locale", "fonts", "core-shaders"];

const KINDS = {
  texture: { type: "resourcepack", loader: "minecraft", facets: [any(STYLES), ...none(MORE_THAN_TEXTURES)] },
  resource: { type: "resourcepack", loader: "minecraft", facets: [] },
  shader: { type: "shader", loader: "iris", facets: [any(["iris"])] },
  data: { type: "datapack", loader: "datapack", facets: [] },
};
const SORTS = ["relevance", "downloads", "follows", "newest", "updated"];

function kindOf(kind) {
  if (!Object.hasOwn(KINDS, kind)) {
    throw new Error(t("Unbekannte Pack-Art."));
  }
  return KINDS[kind];
}

const pageUrl = (type, slug) => `https://modrinth.com/${type}/${slug}`;

/** @param {{query: string, filters: string[], sort: string, offset: number}} options filters: Kategorien von Modrinth */
async function search(kind, { query, filters, sort, offset }) {
  const { type, facets } = kindOf(kind);
  const result = await modrinth.searchProjects({
    query: String(query || "").slice(0, 100),
    facets: [
      [`project_type:${type}`],
      [`versions:${config.minecraftVersion}`],
      ...facets,
      ...(Array.isArray(filters) ? filters : []).filter((f) => /^[a-z0-9+-]{1,40}$/.test(f)).slice(0, 5)
        .map((f) => any([f])),
    ],
    index: SORTS.includes(sort) ? sort : "relevance",
    offset: Number.isInteger(offset) && offset > 0 ? offset : 0,
  });
  return {
    total: result.total_hits,
    nextOffset: result.offset + result.hits.length,
    packs: result.hits.map((hit) => ({
      id: hit.project_id,
      title: hit.title,
      author: hit.author,
      description: hit.description,
      downloads: hit.downloads,
      iconUrl: hit.icon_url || "",
      imageUrl: hit.featured_gallery || (hit.gallery || [])[0] || hit.icon_url || "",
    })),
  };
}

/** Die ZIP-Datei einer Version oder null. Name und Adresse kommen aus dem Netz und werden deshalb geprüft. */
function zipOf(version) {
  const fits = (f) => /^[^\\/:*?"<>|]+\.zip$/i.test(f.filename) && /^https:\/\/cdn\.modrinth\.com\//.test(f.url);
  return version.files.find((f) => f.primary && fits(f)) || version.files.find(fits) || null;
}

/** Passende Versionen, die neueste zuerst. */
async function versionsOf(kind, projectId) {
  const versions = await modrinth.versions(projectId, kindOf(kind).loader);
  return versions.filter(zipOf).sort((a, b) => Date.parse(b.date_published) - Date.parse(a.date_published));
}

const newest = (versions) => versions.find((v) => v.version_type === "release") || versions[0] || null;

async function details(kind, projectId) {
  const { type } = kindOf(kind);
  const [project, versions] = await Promise.all([modrinth.getProject(projectId), versionsOf(kind, projectId)]);
  const latest = newest(versions);
  return {
    id: project.id,
    title: project.title,
    description: project.description,
    downloads: project.downloads,
    iconUrl: project.icon_url || "",
    pageUrl: pageUrl(type, project.slug),
    gallery: [...(project.gallery || [])].sort((a, b) => b.featured - a.featured || a.ordering - b.ordering)
      .map((image) => ({ url: image.url, fullUrl: image.raw_url || image.url, title: image.title || "" })),
    versions: versions.map((v) => ({
      id: v.id,
      name: v.name,
      number: v.version_number,
      type: v.version_type,
      published: v.date_published,
      downloads: v.downloads,
      size: zipOf(v).size,
      latest: v === latest,
    })),
  };
}

/** Packs im Ordner, die von Modrinth sind. Entpackte Packs haben keine Prüfsumme und fehlen deshalb. */
async function recognise(gameDir, kind, world) {
  const dir = packs.folder(gameDir, kind, world);
  const files = [];
  for (const fileName of (await packs.listFiles(dir)).filter((name) => name.endsWith(".zip"))) {
    try {
      files.push({ fileName, sha512: await hash.sha512(path.join(dir, fileName)) });
    } catch (error) {
      if (error.code !== "EISDIR") { // ein Ordner, der auf .zip endet
        console.error("Pack lesen", fileName, error);
      }
    }
  }
  const versions = await modrinth.versionsFromHashes(files.map((file) => file.sha512));
  return files.filter((file) => versions.has(file.sha512)).map((file) => {
    const version = versions.get(file.sha512);
    return { ...file, projectId: version.project_id, versionId: version.id, number: version.version_number,
      published: version.date_published };
  });
}

/** @returns {Promise<{fileName, projectId, versionId, number, update: null | {versionId, number}}[]>} */
async function installed(gameDir, kind, world) {
  const { loader } = kindOf(kind);
  const own = await recognise(gameDir, kind, world);
  const latest = await modrinth.latestVersions(own, loader);
  return own.map(({ fileName, sha512, projectId, versionId, number, published }) => {
    const version = latest.get(sha512);
    const newer = version && version.id !== versionId && zipOf(version)
      && Date.parse(version.date_published) > Date.parse(published);
    return { fileName, projectId, versionId, number,
      update: newer ? { versionId: version.id, number: version.version_number } : null };
  });
}

/** Andere Projekte, ohne die das Pack nicht richtig funktioniert. Der Launcher installiert sie nicht selbst. */
async function requirements(version) {
  const ids = version.dependencies.filter((d) => d.dependency_type === "required" && d.project_id).map((d) => d.project_id);
  return ids.length === 0 ? [] : [...(await modrinth.getProjects([...new Set(ids)])).values()].map((p) => p.title);
}

/**
 * Lädt ein Pack direkt in den richtigen Ordner. Eine schon vorhandene andere Version wird ersetzt und behält ihren Platz.
 * @param {string | null} versionId null = die neueste fertige Version
 * @param {boolean} on gleich einschalten
 */
async function install(gameDir, kind, world, projectId, versionId, on) {
  const versions = await versionsOf(kind, projectId);
  const version = versionId ? versions.find((v) => v.id === versionId) : newest(versions);
  if (!version) {
    throw new Error(t("Für Minecraft %s gibt es davon keine passende Version.", config.minecraftVersion));
  }
  const file = zipOf(version);
  const old = (await recognise(gameDir, kind, world)).filter((pack) => pack.projectId === version.project_id);
  if (old.some((pack) => pack.versionId === version.id)) {
    throw new Error(t("Diese Version ist schon installiert."));
  }
  const name = file.filename.replace(/\.zip$/i, ".zip"); // Minecraft erkennt nur kleines .zip
  const note = await packs.install(gameDir, kind, world, name, old.map((pack) => pack.fileName), on,
    (target) => download(file.url, target, { name, hash: `sha512:${file.hashes.sha512}` }));
  const notes = [old.length > 0 ? t("Aktualisiert: %s.", name) : t("Installiert: %s.", name), note];
  try {
    const needed = await requirements(version);
    if (needed.length > 0) {
      notes.push(t("Braucht außerdem: %s.", needed.join(", ")));
    }
  } catch (error) {
    console.error("Abhängigkeiten", error); // das Pack selbst ist schon da
  }
  return { message: notes.filter(Boolean).join(" ") };
}

module.exports = { search, details, installed, install };
