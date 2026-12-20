// Bereich "Packs", Ansicht "Herunterladen": Suche auf Modrinth, Detailseite und Installieren. Nutzt api, $ und toast.
// Welcher Tab und welche Welt gerade offen sind und was installiert ist, meldet packs.js mit "phantom:packs".
"use strict";

(() => {
  const STYLES = [["vanilla-like", "Wie Vanilla"], ["realistic", "Realistisch"], ["simplistic", "Schlicht"], ["themed", "Mit Thema"]];
  const CONTENT = [["blocks", "Blöcke"], ["items", "Gegenstände"], ["entities", "Kreaturen"], ["environment", "Umgebung"],
    ["gui", "Menüs"], ["equipment", "Ausrüstung"], ["combat", "Kampf"], ["decoration", "Dekoration"], ["tweaks", "Kleine Änderungen"]];
  const RESOLUTIONS = [["8x-", "8x oder weniger"], ["16x", "16x"], ["32x", "32x"], ["48x", "48x"], ["64x", "64x"], ["128x", "128x"],
    ["256x", "256x"], ["512x+", "512x oder mehr"]];
  // Kategorien von Modrinth mit deutschem Namen, übersetzt wird beim Anzeigen
  const FILTERS = {
    texture: { categories: [...STYLES, ...CONTENT], extraName: "Alle Auflösungen", extra: RESOLUTIONS },
    resource: {
      categories: [...STYLES, ...CONTENT, ["audio", "Sounds"], ["models", "Modelle"], ["locale", "Sprachen"],
        ["fonts", "Schriften"], ["utility", "Nützliches"], ["modded", "Für Mods"]],
      extraName: "Alle Auflösungen", extra: RESOLUTIONS,
    },
    shader: {
      categories: [["vanilla-like", "Wie Vanilla"], ["semi-realistic", "Halb realistisch"], ["realistic", "Realistisch"],
        ["fantasy", "Fantasy"], ["cartoon", "Cartoon"]],
      extraName: "Jede Leistung",
      extra: [["potato", "Sehr schwache PCs"], ["low", "Wenig Leistung nötig"], ["medium", "Mittel"],
        ["high", "Viel Leistung nötig"], ["screenshot", "Nur für Screenshots"]],
    },
    data: {
      categories: [["worldgen", "Weltgenerierung"], ["adventure", "Abenteuer"], ["game-mechanics", "Spielmechanik"],
        ["mobs", "Kreaturen"], ["equipment", "Ausrüstung"], ["food", "Essen"], ["magic", "Magie"], ["storage", "Lager"],
        ["transportation", "Fortbewegung"], ["decoration", "Dekoration"], ["minigame", "Minispiele"], ["utility", "Nützliches"]],
      extraName: "", extra: [],
    },
  };

  let area = { kind: "", world: "", installed: [], working: false, store: false };
  let found = [];
  let nextOffset = 0;
  let searchRun = 0; // verwirft Antworten zu alten Suchen
  let searchTimer = null;
  let detail = null; // offene Detailseite
  let detailRun = 0;

  function element(tag, className, text) {
    const el = document.createElement(tag);
    el.className = className;
    if (text !== undefined) {
      el.textContent = text;
    }
    return el;
  }

  function image(url, className) {
    const el = element(url ? "img" : "div", className);
    if (url) {
      el.src = url;
      el.alt = "";
      el.loading = "lazy";
    }
    return el;
  }

  const number = (value) => value.toLocaleString(locale());
  const installedPack = (id) => area.installed.find((pack) => pack.projectId === id);

  function install(pack, versionId) {
    document.dispatchEvent(new CustomEvent("phantom:pack-install",
      { detail: { projectId: pack.id, title: pack.title, versionId, on: $("packActivate").checked } }));
  }

  /** "Installieren", "Aktualisieren" oder "Installiert". */
  function installButton(pack, className) {
    const own = installedPack(pack.id);
    const text = !own ? t("Installieren") : own.update ? t("Aktualisieren") : t("Installiert");
    const el = element("button", className, text);
    el.disabled = area.working || Boolean(own && !own.update);
    el.addEventListener("click", (event) => {
      event.stopPropagation(); // sonst öffnet der Klick auf der Karte auch die Detailseite
      install(pack, own ? own.update.versionId : null);
    });
    return el;
  }

  function card(pack) {
    const el = element("div", "store-card");
    const open = element("button", "mod-title", pack.title);
    el.addEventListener("click", () => openDetail(pack));
    const own = installedPack(pack.id);
    const picture = element("div", "store-picture");
    picture.append(image(pack.imageUrl, "store-image"));
    if (own) {
      picture.append(element("span", "store-badge" + (own.update ? " update" : ""),
        own.update ? t("Update verfügbar") : t("Installiert")));
    }
    const text = element("div", "store-text");
    text.append(open, element("div", "mods-hint", t("von %s · %s Downloads", pack.author, number(pack.downloads))),
      element("div", "mod-info", pack.description));
    el.append(picture, text, installButton(pack, "ghost-btn"));
    return el;
  }

  // --- Detailseite

  function gallery(images) {
    const box = element("div", "");
    if (images.length === 0) {
      return box;
    }
    const big = image(images[0].fullUrl, "store-big");
    const caption = element("div", "mods-hint", images[0].title);
    const strip = element("div", "store-strip");
    images.forEach((picture, index) => {
      const thumb = element("button", "store-thumb" + (index === 0 ? " active" : ""));
      thumb.title = picture.title || t("Bild %s", index + 1);
      thumb.append(image(picture.url, ""));
      thumb.addEventListener("click", () => {
        big.src = picture.fullUrl;
        caption.textContent = picture.title;
        strip.querySelector(".active").classList.remove("active");
        thumb.classList.add("active");
      });
      strip.append(thumb);
    });
    box.append(big, caption);
    if (images.length > 1) {
      box.append(strip);
    }
    return box;
  }

  function versionRow(pack, version) {
    const own = installedPack(pack.id);
    const isOwn = own && own.versionId === version.id;
    const el = element("div", "mod-row");
    const text = element("div", "mod-text");
    const beta = version.type === "release" ? "" : version.type === "beta" ? " · Beta" : " · Alpha";
    text.append(element("div", "mod-title", version.name || version.number),
      element("div", "mod-info", [version.number, new Date(version.published).toLocaleDateString(locale()),
        `${(version.size / 1048576).toLocaleString(locale(), { maximumFractionDigits: 1 })} MB`,
        t("%s Downloads", number(version.downloads))].join(" · ") + beta));
    const button = element("button", "ghost-btn", isOwn ? t("Installiert") : own ? t("Wechseln") : t("Installieren"));
    button.disabled = area.working || Boolean(isOwn);
    button.addEventListener("click", () => install(pack, version.id));
    el.append(text, button);
    return el;
  }

  function renderVersions() {
    $("storeAction").replaceChildren(...(detail.versions.length > 0 ? [installButton(detail, "primary-btn")] : []));
    $("storeVersions").replaceChildren(...detail.versions.map((version) => versionRow(detail, version)));
  }

  async function openDetail(pack) {
    const run = ++detailRun;
    detail = { ...pack, versions: [] };
    $("storeSearch").classList.add("hidden");
    $("storeDetail").classList.remove("hidden");
    $("storeDetail").scrollTop = 0;
    $("storeTitle").textContent = pack.title;
    $("storeInfo").textContent = t("von %s · %s Downloads", pack.author, number(pack.downloads));
    $("storeText").textContent = pack.description;
    $("storeIcon").replaceChildren(image(pack.iconUrl, "mod-icon"));
    $("storeGallery").replaceChildren();
    $("storeStatus").textContent = t("Wird geladen …");
    $("btnStorePage").classList.add("hidden");
    renderVersions();
    const result = await api.packs.details(area.kind, pack.id);
    if (run !== detailRun) {
      return;
    }
    if (!result.ok) {
      $("storeStatus").textContent = result.error;
      return;
    }
    detail = { ...pack, ...result };
    $("storeStatus").textContent = detail.versions.length === 0 ? t("Keine passende Version gefunden.") : "";
    $("btnStorePage").classList.remove("hidden");
    $("storeGallery").replaceChildren(gallery(detail.gallery));
    renderVersions();
  }

  function closeDetail() {
    detailRun++;
    detail = null;
    $("storeDetail").classList.add("hidden");
    $("storeSearch").classList.remove("hidden");
  }

  // --- Suche

  function render() {
    $("storeList").replaceChildren(...found.map(card));
    if (detail) {
      renderVersions();
    }
  }

  async function search(more) {
    const run = ++searchRun;
    clearTimeout(searchTimer);
    if (!more) {
      found = [];
      render();
    }
    $("storeSearchStatus").textContent = t("Wird gesucht …");
    $("btnMorePacks").classList.add("hidden");
    const result = await api.packs.search(area.kind, {
      query: $("packSearch").value.trim(),
      filters: [$("packCategory").value, $("packExtra").value].filter(Boolean),
      sort: $("packSort").value,
      offset: more ? nextOffset : 0,
    });
    if (run !== searchRun) {
      return;
    }
    if (!result.ok) {
      $("storeSearchStatus").textContent = result.error;
      return;
    }
    const known = new Set(found.map((pack) => pack.id));
    found = [...found, ...result.packs.filter((pack) => !known.has(pack.id))];
    nextOffset = result.nextOffset;
    $("storeSearchStatus").textContent = found.length === 0 ? t("Keine passenden Packs gefunden.") : "";
    $("btnMorePacks").classList.toggle("hidden", result.packs.length === 0 || nextOffset >= result.total);
    render();
  }

  function fill(select, first, entries) {
    select.replaceChildren(...[["", first], ...entries].map(([value, name]) => {
      const option = element("option", "", t(name));
      option.value = value;
      return option;
    }));
  }

  let shownKind = ""; // für diesen Tab stehen Filter und Treffer da

  document.addEventListener("phantom:packs", (event) => {
    area = event.detail;
    if (!area.store) {
      return;
    }
    if (shownKind === area.kind) {
      render();
      return;
    }
    shownKind = area.kind;
    const filters = FILTERS[area.kind];
    closeDetail();
    $("packSearch").value = "";
    fill($("packCategory"), "Alle Kategorien", filters.categories);
    fill($("packExtra"), filters.extraName, filters.extra);
    $("packExtra").classList.toggle("hidden", filters.extra.length === 0);
    $("storeSearch").scrollTop = 0;
    search(false);
  });

  $("packSearch").addEventListener("input", () => {
    // Erst suchen, wenn kurz nicht getippt wird, damit nicht jeder Buchstabe eine Anfrage ist
    clearTimeout(searchTimer);
    searchTimer = setTimeout(() => search(false), 400);
  });
  for (const id of ["packCategory", "packExtra", "packSort"]) {
    $(id).addEventListener("change", () => search(false));
  }
  $("btnMorePacks").addEventListener("click", () => search(true));
  $("btnStoreBack").addEventListener("click", closeDetail);
  $("btnStorePage").addEventListener("click", () => api.openLink(detail.pageUrl));
})();
