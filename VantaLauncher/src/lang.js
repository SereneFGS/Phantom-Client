// Sprache der Oberfläche und aller Meldungen. Die Texte stehen auf Deutsch im Code, die englischen in lang_en.json.
const english = require("./lang_en.json");

let language = "de";

function setLanguage(next) {
  language = next === "en" ? "en" : "de";
}

/** Übersetzt einen deutschen Text und setzt die Werte der Reihe nach für %s ein. Fehlt er, bleibt er deutsch. */
function t(text, ...values) {
  const translated = (language === "en" && english[text]) || text;
  return translated.replace(/%s/g, () => String(values.shift()));
}

/** Uhrzeit für Meldungen, auf die nächste volle Minute aufgerundet: "18:32 Uhr" oder "6:32 PM". */
function clock(time) {
  const text = new Date(Math.ceil(time / 60000) * 60000)
    .toLocaleTimeString(language, { hour: language === "en" ? "numeric" : "2-digit", minute: "2-digit" });
  return language === "en" ? text : text + " Uhr";
}

/** Für die Oberfläche, die keine Dateien lesen darf. */
const current = () => ({ language, texts: language === "en" ? english : {} });

module.exports = { t, clock, setLanguage, current };
