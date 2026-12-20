// Sprache der Oberfläche. Die Texte stehen auf Deutsch in index.html und im Code, hier werden sie übersetzt.
"use strict";

const api = window.phantom;
const $ = (id) => document.getElementById(id);

let language = { language: "de", texts: {} };

/** Wie t() in src/lang.js. */
function t(text, ...values) {
  return (language.texts[text] || text).replace(/%s/g, () => String(values.shift()));
}

const locale = () => (language.language === "en" ? "en-GB" : "de-DE");

/** Übersetzt die festen Texte der Seite, samt Tooltips und Platzhaltern. */
function translatePage() {
  document.documentElement.lang = language.language;
  const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  while (walker.nextNode()) {
    const node = walker.currentNode;
    const [, before, text, after] = /^(\s*)([^]*?)(\s*)$/.exec(node.data);
    const german = text.replace(/\s+/g, " ");
    if (language.texts[german]) {
      node.data = before + language.texts[german] + after;
    }
  }
  for (const attribute of ["title", "placeholder"]) {
    for (const el of document.querySelectorAll(`[${attribute}]`)) {
      el.setAttribute(attribute, t(el.getAttribute(attribute)));
    }
  }
}

const languageReady = api.language().then((loaded) => {
  language = loaded;
  translatePage();
});
