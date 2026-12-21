// Zugriff auf die Modrinth-API (https://docs.modrinth.com). Regeln: eigener User-Agent (siehe config.js) und höchstens
// 300 Anfragen pro Minute. Deshalb werden Projekte und Versionen gesammelt abgefragt und für die Sitzung gemerkt.
const config = require("./config");
const { getJson, postJson } = require("./net");

const API = "https://api.modrinth.com/v2";
const PAGE_SIZE = 20;

const projects = new Map(); // Projekt-ID oder Slug → Projekt
const versionsByHash = new Map(); // SHA-512 → Version oder null (nicht von Modrinth)

const pageUrl = (slug) => `https://modrinth.com/mod/${slug}`;

/** Rohe Suche. facets: Liste von Oder-Gruppen, die alle zutreffen müssen. */
async function searchProjects({ query, facets, index, offset }) {
  const params = new URLSearchParams({
    query, facets: JSON.stringify(facets), index, offset: String(offset), limit: String(PAGE_SIZE),
  });
  return getJson(`${API}/search?${params}`);
}

/** Sucht Fabric-Mods für die Minecraft-Version. */
async function search(query, offset) {
  const result = await searchProjects({
    query,
    facets: [["project_type:mod"], ["categories:fabric"], [`versions:${config.minecraftVersion}`]],
    index: query ? "relevance" : "downloads",
    offset,
  });
  return {
    total: result.total_hits,
    nextOffset: offset + result.hits.length,
    mods: result.hits.map((hit) => ({
      id: hit.project_id,
      title: hit.title,
      author: hit.author,
      description: hit.description,
      downloads: hit.downloads,
      iconUrl: hit.icon_url || "",
      pageUrl: pageUrl(hit.slug),
    })),
  };
}

/** @returns {Promise<Map>} Projekt-ID → Projekt. Nimmt IDs und Slugs an. */
async function getProjects(ids) {
  const missing = ids.filter((id) => !projects.has(id));
  if (missing.length > 0) {
    const list = await getJson(`${API}/projects?${new URLSearchParams({ ids: JSON.stringify(missing) })}`);
    for (const p of list) {
      const project = {
        id: p.id,
        title: p.title,
        description: p.description,
        iconUrl: p.icon_url || "",
        pageUrl: pageUrl(p.slug),
      };
      projects.set(p.id, project);
      projects.set(p.slug, project);
    }
  }
  return new Map(ids.filter((id) => projects.has(id)).map((id) => [id, projects.get(id)]));
}

/** Alle Angaben zu einem Projekt, auch die Bildergalerie. */
function getProject(projectId) {
  return getJson(`${API}/project/${encodeURIComponent(projectId)}`);
}

/** Alle Versionen eines Projekts für die Minecraft-Version. Der Loader ist bei Packs "minecraft", "iris" oder "datapack". */
function versions(projectId, loader) {
  const params = new URLSearchParams({
    game_versions: JSON.stringify([config.minecraftVersion]),
    loaders: JSON.stringify([loader]),
    include_changelog: "false",
  });
  return getJson(`${API}/project/${encodeURIComponent(projectId)}/version?${params}`);
}

/** Neueste Version für die Minecraft-Version, fertige Versionen vor Betas. Sonst null. */
async function latestVersion(projectId, loader = "fabric") {
  const list = await versions(projectId, loader);
  return list.find((v) => v.version_type === "release") || list[0] || null;
}

/**
 * Neueste passende Version zu mehreren installierten Dateien, mit einer gemeinsamen Anfrage.
 * @param {{sha512: string, projectId: string}[]} files
 * @returns {Promise<Map>} SHA-512 → Version
 */
async function latestVersions(files, loader = "fabric") {
  if (files.length === 0) {
    return new Map();
  }
  const found = await postJson(`${API}/version_files/update`, {
    hashes: files.map((f) => f.sha512),
    algorithm: "sha512",
    loaders: [loader],
    game_versions: [config.minecraftVersion],
  });
  const result = new Map();
  for (const { sha512, projectId } of files) {
    const version = found[sha512];
    if (version) {
      // Ist die neueste eine Beta, stattdessen die neueste fertige Version nehmen
      result.set(sha512, version.version_type === "release" ? version : await latestVersion(projectId, loader));
    }
  }
  return result;
}

function getVersion(versionId) {
  return getJson(`${API}/version/${encodeURIComponent(versionId)}`);
}

/** Erkennt Jars an ihrer Prüfsumme. @returns {Promise<Map>} SHA-512 → Version (fehlt, wenn nicht von Modrinth) */
async function versionsFromHashes(hashes) {
  const missing = hashes.filter((hash) => !versionsByHash.has(hash));
  if (missing.length > 0) {
    const found = await postJson(`${API}/version_files`, { hashes: missing, algorithm: "sha512" });
    for (const hash of missing) {
      versionsByHash.set(hash, found[hash] || null);
    }
  }
  return new Map(hashes.filter((hash) => versionsByHash.get(hash)).map((hash) => [hash, versionsByHash.get(hash)]));
}

module.exports = {
  search, searchProjects, getProject, getProjects, versions, latestVersion, latestVersions, getVersion, versionsFromHashes,
};
