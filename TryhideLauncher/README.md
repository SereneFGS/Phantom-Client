# Tryhide Launcher (Stufe 1)

Eigenes Launcher-Fenster für den Tryhide Client. Beim Klick auf **SPIELEN**:

1. prüft er, ob Minecraft installiert ist (`%APPDATA%\.minecraft`)
2. installiert Fabric Loader 0.20.1 für Minecraft 26.1.2 (nur beim ersten Mal)
3. lädt die passende Fabric API von Modrinth
4. lädt Xaero's Minimap und Xaero's World Map von Modrinth (abschaltbar, siehe unten)
5. lädt die neueste Client-Jar aus deinen GitHub-Releases (nur wenn es eine neue gibt)
6. legt im offiziellen Minecraft Launcher das Profil **„Tryhide Client“** an
7. öffnet den offiziellen Launcher – dort nur noch auf **Spielen** drücken

Der Client landet in `.minecraft\tryhide\mods`, getrennt von deinen anderen Mods.
Der Login läuft weiter über den offiziellen Launcher (Stufe 2 macht das später selbst).

## Zusätzliche Mods

Der Launcher lädt diese beiden Mods direkt von Modrinth in den Mods-Ordner und ersetzt dabei alte Versionen:

- **Xaero's Minimap**: https://modrinth.com/mod/xaeros-minimap
- **Xaero's World Map**: https://modrinth.com/mod/xaeros-world-map

Beide gehören nicht zum Tryhide Client, alle Rechte liegen bei ihren Entwicklern. Die Jars liegen deshalb nicht in
diesem Repository und dürfen dort auch nicht hinein.

In den Einstellungen gibt es für jeden Mod einen Schalter. Ausgeschaltete Mods werden beim nächsten Klick auf
**SPIELEN** aus dem Mods-Ordner entfernt. Ist ein Mod gerade nicht ladbar, geht es trotzdem weiter.

## Bereich „Mods“

Über **Mods** unten im Fenster lassen sich weitere Mods von [Modrinth](https://modrinth.com) verwalten:

- **Empfohlen:** Sodium und Lithium per Klick installieren
- **Suchen:** nur Fabric-Mods für Minecraft 26.1.2. Pflicht-Abhängigkeiten werden automatisch mitinstalliert
- **Installiert:** alle Mods im Mods-Ordner anzeigen und entfernen. Fabric API und Tryhide Client verwaltet der
  Launcher selbst. Brauchen andere Mods den Mod noch, fragt der Launcher vorher nach

Mods aus diesem Bereich aktualisiert der Launcher nicht automatisch: Für eine neue Version entfernen und neu
installieren. Mit Sodium funktioniert Xray voraussichtlich nur im Modus „Boxen“.

## Starten (Entwicklung)

1. **Node.js LTS** installieren: https://nodejs.org
2. Ordner entpacken, PowerShell im Ordner `TryhideLauncher` öffnen
3. Einmalig:

   ```powershell
   npm install
   ```

4. Starten:

   ```powershell
   npm start
   ```

## Client-Updates über GitHub

Ein Tag wie `v1.0.1` reicht. Die GitHub Action `.github/workflows/release.yml` baut dann Client und
Launcher und veröffentlicht `tryhide-client-1.0.1.jar` und `Tryhide-Launcher-Setup-1.0.1.exe` als Release:

```powershell
git tag -a v1.0.1 -m "- Was ist neu?"
git push origin v1.0.1
```

Der Text des Tags erscheint im Launcher unter „Neuigkeiten“ (`- Punkt` und `**fett**` werden dargestellt).
Für jedes Release eine neue Versionsnummer nehmen, sonst lädt der Launcher die Jar nicht neu.

Anderer Repo-Name? In den Einstellungen unter „GitHub-Repository“ eintragen.
Ohne GitHub: Einstellungen → **Jar selbst auswählen …**

## Updates des Launchers

Der installierte Launcher sucht bei jedem Start nach einem neueren Release, lädt es im Hintergrund und fragt dann,
ob er neu starten soll. Mit „Später“ wird das Update beim Schließen installiert. Das läuft über `electron-updater`
und braucht `latest.yml` und die `.blockmap` am Release, beides lädt die GitHub Action mit hoch. Bei `npm start`
sind die Updates aus.

## Dev-Jars testen

Lokale Builds heißen `tryhide-client-<version>-dev.jar`. So testest du sie über den Launcher:

1. Einstellungen → **Entwicklermodus** einschalten und speichern
2. Einstellungen → **Jar selbst auswählen …** und die Jar aus `TryhideClient\build\libs` nehmen

Mit Entwicklermodus benutzt **SPIELEN** die neueste Dev-Jar im Mods-Ordner und entfernt andere Client-Jars. Ohne
(Standard) ersetzt es Dev-Jars durch das neueste Release. Es liegt immer nur eine Client-Jar im Ordner.

## Als .exe bauen

```powershell
npm run dist
```

Der Installer liegt danach in `dist\`. Er ist **nicht signiert** – Smart App Control
blockiert ihn deshalb wahrscheinlich, und SmartScreen zeigt eine Warnung. Bis zur
Signatur einfach mit `npm start` arbeiten.

## Hinweise

- Ist der offizielle Launcher offen, wenn das Profil neu geschrieben werden muss,
  bittet der Tryhide Launcher dich, ihn zu schließen (sonst überschreibt er die Änderung).
- Vor jeder Änderung wird `launcher_profiles.json.tryhide-backup` angelegt.
- Einstellungen liegen in `%APPDATA%\Tryhide Launcher\settings.json`.

## Aufbau

| Datei | Aufgabe |
|---|---|
| `main.js` | Fenster, Ablauf beim Spielen, Kommunikation mit der Oberfläche |
| `preload.js` | sichere Brücke `window.tryhide` zur Oberfläche |
| `src/config.js` | Versionen, Repo, Dateinamen, zusätzliche Mods |
| `src/minecraft.js` | Fabric, Mods von Modrinth, Client, Profil, offiziellen Launcher öffnen |
| `src/modrinth.js` | Modrinth-API: Suche, Projekte, Versionen |
| `src/mods.js` | Bereich „Mods“: erkennen, installieren, entfernen |
| `src/updater.js` | automatische Updates des Launchers |
| `src/github.js` | neuestes Release abfragen |
| `src/settings.js` | Einstellungen speichern |
| `renderer/` | Oberfläche (HTML, CSS, JS) |
