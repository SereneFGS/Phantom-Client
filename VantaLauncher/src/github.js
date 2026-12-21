// Neueste Client-Version aus den GitHub-Releases holen.
const { getJson } = require("./net");
const { clientJarPattern } = require("./config");

/**
 * @returns {Promise<null | {version, name, notes, publishedAt, pageUrl, asset: {name, url, hash}}>}
 *   null, wenn das Repository noch kein Release hat. asset ist null, wenn keine passende Jar angehängt ist.
 */
async function latestRelease(repo) {
  let release;
  try {
    release = await getJson(`https://api.github.com/repos/${repo}/releases/latest`, "application/vnd.github+json");
  } catch (error) {
    if (error.status === 404) {
      return null; // Repository gibt es nicht oder es hat noch kein Release
    }
    throw error;
  }
  const jar = (release.assets || []).find((a) => clientJarPattern.test(a.name));
  return {
    version: release.tag_name || release.name || "",
    name: release.name || release.tag_name || "",
    notes: release.body || "",
    publishedAt: release.published_at || "",
    pageUrl: release.html_url || `https://github.com/${repo}/releases`,
    asset: jar ? { name: jar.name, url: jar.browser_download_url, hash: jar.digest || "" } : null,
  };
}

module.exports = { latestRelease };
