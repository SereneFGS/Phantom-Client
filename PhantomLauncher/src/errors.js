// Macht aus technischen Fehlern Sätze, mit denen man etwas anfangen kann.
const { t } = require("./lang");

const OFFLINE = ["ENOTFOUND", "EAI_AGAIN", "ENETUNREACH", "EHOSTUNREACH", "ENETDOWN"];
const LOCKED = ["EBUSY", "EPERM", "EACCES"];

/** Fehler beim Lesen oder Schreiben, weil ein anderes Programm die Datei offen hat. */
const isLocked = (error) => LOCKED.includes(error.code);

function explain(error) {
  const cause = error.cause || {};
  if (OFFLINE.includes(error.code) || OFFLINE.includes(cause.code)) {
    return t("Keine Verbindung zum Internet.");
  }
  if (error.name === "TimeoutError" || error.name === "AbortError" || /TIMEOUT|ETIMEDOUT/.test(cause.code || "")) {
    return t("Der Server antwortet nicht. Versuch es gleich noch einmal.");
  }
  if (error.message === "fetch failed" || error.message === "terminated") {
    return t("Die Verbindung ist abgebrochen. Prüf dein Internet und versuch es noch einmal.");
  }
  if (error.code === "ENOSPC") {
    return t("Auf der Festplatte ist kein Platz mehr.");
  }
  if (isLocked(error)) {
    return t("Eine Datei ist gesperrt oder schreibgeschützt. Schließ Minecraft und versuch es noch einmal. (%s)",
      error.path || error.code);
  }
  if (error.code === "ENOENT") {
    return t("Eine Datei fehlt: %s", error.path || "?");
  }
  if (error.code || error.constructor !== Error) {
    return t("Unerwarteter Fehler: %s. Mehr dazu steht im Log, siehe Einstellungen.", error.message);
  }
  return error.message; // selbst geworfen, also schon verständlich
}

module.exports = { explain, isLocked };
