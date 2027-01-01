# Vanta Client: Launcher (Stufe 1)

Eigenes Launcher-Fenster für den Vanta Client. Beim Klick auf **SPIELEN**:

1. prüft er, ob Minecraft installiert ist (`%APPDATA%\.minecraft`)
2. installiert Fabric Loader 0.20.1 für Minecraft 26.1.2 (nur beim ersten Mal)
3. lädt die passende Fabric API von Modrinth
4. lädt die neueste Client-Jar aus deinen GitHub-Releases (nur wenn es eine neue gibt)
5. lädt beim ersten Mal die mitgelieferten Mods (siehe unten)
6. legt im offiziellen Minecraft Launcher das Profil **„Vanta Client“** an
7. öffnet den offiziellen Launcher – dort nur noch auf **Spielen** drücken

Der Client landet in `.minecraft\vanta\mods`, getrennt von deinen anderen Mods.
Der Login läuft weiter über den offiziellen Launcher (Stufe 2 macht das später selbst).

## Bereich „Mods“

Über **Mods** unten im Fenster lassen sich weitere Mods von [Modrinth](https://modrinth.com) verwalten:

- **Suchen:** nur Fabric-Mods für Minecraft 26.1.2. Pflicht-Abhängigkeiten werden automatisch mitinstalliert
- **Installiert:** alle Mods im Mods-Ordner anzeigen und entfernen. Fabric API und Vanta Client verwaltet der
  Launcher selbst. Brauchen andere Mods den Mod noch, fragt der Launcher vorher nach
- **Ein- und ausschalten:** Der Schalter benennt die Jar in `.jar.disabled` um und wieder zurück, die Einstellungen des
  Mods bleiben. Der Launcher warnt, wenn andere Mods ihn brauchen. Dazu „Alle an“, „Alle aus“, Suche und Filter
- **Mod-Profile:** Jedes Profil merkt sich, welche Mods aus sind. Neue Mods sind in jedem Profil an
- **Während Minecraft läuft** wird die Änderung nur vorgemerkt (`vanta-mods.json` im Spielordner, auch vom Tab „Mods“ im
  Spiel) und vor dem nächsten Start umgesetzt
- **Aktualisieren:** Gibt es für einen Mod eine neuere Version, erscheint der Knopf unter „Installiert“

Mods bleiben, bis du sie hier entfernst. **SPIELEN** ersetzt nur alte Versionen von Fabric API und Vanta Client. Die
Liste mit den Modrinth-IDs steht in `%APPDATA%\Vanta Client\mods.json` und übersteht Updates des Launchers.

- **Eigene Mods:** Jar-Dateien von der Festplatte hinzufügen

Beim ersten **SPIELEN** installiert der Launcher diese Mods von Modrinth mit: **Sodium** und **Lithium** (mehr FPS),
**Iris** (Shader), **Xaero's Minimap** und **Xaero's World Map**. Wer einen entfernt oder ausschaltet, bekommt ihn nicht
noch einmal. Ein schon vorhandenes Sodium tauscht der Launcher nicht ungefragt gegen eine andere Version aus.

Die Mods gehören ihren Entwicklern. Ihre Jars gehören deshalb nicht in dieses Repository.

## Packs

Für jede Art gibt es einen eigenen Tab. Überall gilt: Packs (.zip oder Ordner) per Drag & Drop hinzufügen, an- und
ausschalten, entfernen und den Ordner öffnen. Vorschaubild und Beschreibung kommen aus dem Pack, bei falscher
Pack-Version erscheint eine Warnung. Änderungen gehen nur, solange das Spiel geschlossen ist. Im Spiel gibt es
dafür den Knopf „Packs“ im ClickGUI.

- **Herunterladen:** In jedem Tab gibt es neben „Meine Packs“ die Suche auf Modrinth, mit Filtern, Bildern und allen
  Versionen für die Minecraft-Version. „Installieren“ legt das Pack in den richtigen Ordner und schaltet es auf Wunsch
  gleich ein. Data Packs kommen in die oben gewählte Welt oder in die Sammlung. Updates werden angezeigt
- **Texture Packs / Resource Packs:** Beide liegen in `resourcepacks`. Nur Texturen = Texture Pack, mit Sounds, Modellen
  oder Sprachen = Resource Pack
- **Data Packs:** pro Welt. Mit „Automatisch in neue Welten übernehmen“ kommen sie in jede neu erstellte Welt
- **Shader:** Iris und Sodium mit einem Schalter an und aus. Der Launcher lädt beide beim Einschalten von Modrinth, und
  zwar die Sodium-Version, die zu Iris passt. Solange Iris an ist, wird Sodium deshalb nicht einzeln aktualisiert
- **Import:** übernimmt Einstellungen, Packs, Shader, Data Packs der Welten und die Serverliste aus der normalen
  `.minecraft`
- **Screenshots:** öffnet den Ordner mit deinen Bildern

## Einstellungen und Hilfe

- **Arbeitsspeicher:** 4 GB sind Standard. Mit vielen Mods oder großer Sichtweite 6 GB, mehr bringt selten etwas. Die
  Java-Argumente sind darauf abgestimmt, dass Java seltener und kürzer aufräumt
- **Sprache:** Deutsch oder Englisch. Startet der Client zum ersten Mal, übernimmt er sie
- **Installation prüfen:** zeigt, ob Minecraft, Java, Fabric, Client und alle Mods samt Abhängigkeiten da sind
- **Log öffnen:** Fehler stehen in `%APPDATA%\Vanta Client\launcher.log`

Beim Herunterladen zeigt ein Balken Dateiname und Größe. Beschädigte Downloads erkennt der Launcher an der Prüfsumme.

## Starten (Entwicklung)

1. **Node.js LTS** installieren: https://nodejs.org
2. Ordner entpacken, PowerShell im Ordner `VantaLauncher` öffnen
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
Launcher und veröffentlicht `vanta-client-1.0.1.jar` und `Vanta-Client-Setup-1.0.1.exe` als Release:

```powershell
git tag -a v1.0.1 -m "- Was ist neu?"
git push origin v1.0.1
```

Der Text des Tags erscheint im Launcher unter „Neuigkeiten“ (`- Punkt` und `**fett**` werden dargestellt).
Für jedes Release eine neue Versionsnummer nehmen, sonst lädt der Launcher die Jar nicht neu.

Am Release hängt außerdem eine kleine `version.json` mit Version, Text und Prüfsumme der Jar. Der Launcher lädt sie über
`https://github.com/<repo>/releases/latest/download/version.json`, nie über `api.github.com`, denn dort sind nur 60
Anfragen pro Stunde erlaubt. Er fragt bei jedem Start und bei „Neu laden“, sonst höchstens alle 30 Minuten, und merkt sich die Antwort in
`%APPDATA%\Vanta Client\updates.json` (zum Testen einfach löschen). Ist GitHub nicht erreichbar oder ein Limit erreicht,
startet der installierte Client mit einem kurzen Hinweis.

Anderer Repo-Name? In den Einstellungen unter „GitHub-Repository“ eintragen.
Ohne GitHub: Einstellungen → **Jar selbst auswählen …**

Ist der Client schon installiert, wird er bereits beim Öffnen des Launchers aktualisiert. Geht das gerade nicht, etwa
weil Minecraft läuft, steht unter „Installiert“ der Hinweis „Update auf … beim nächsten SPIELEN“. Selbst ausgewählte
Jars ersetzt erst **SPIELEN**.

## Updates des Launchers

Der installierte Launcher sieht beim Start in derselben `version.json` nach, ob es ein neueres Release gibt, lädt es im
Hintergrund und fragt dann, ob er neu starten soll. Mit „Später“ wird das Update beim Schließen installiert. Das läuft über `electron-updater`
und braucht `latest.yml` und die `.blockmap` am Release, beides lädt die GitHub Action mit hoch. Bei `npm start`
sind die Updates aus.

## Frühere Namen

Client und Launcher hießen früher erst „Tryhide“, dann „Phantom Client“ (der Launcher zeitweise „Phantom Launcher“).
Heute heißt beides „Vanta Client“. Der Launcher übernimmt beim ersten Start seine alten Einstellungen. Wer ein Update
bekommt, behält den bisherigen Installationsordner, Verknüpfungen und Programm heißen trotzdem neu. Beim ersten
**SPIELEN** benennt er den Spielordner `.minecraft\phantom` (oder `tryhide`) in `.minecraft\vanta` um, mit Welten, Servern
und Mods, und ersetzt das alte Profil und die alte Client-Jar. Der Client übernimmt seine Einstellungen und Profile beim
ersten Start. Nur das GitHub-Repository heißt weiter `SereneFGS/Phantom-Client`, weil installierte Launcher dort nach
Updates suchen.

## Aussehen

Farben und Formen des Launchers stehen in `renderer/theme.css`, die des Spiels in `gui/Theme.java` im Client. Rauch und
Logo sind fertige Bilder in `renderer/img`. Die Schrift ist Poppins (SIL Open Font License, `renderer/fonts`).

## Dev-Jars testen

Lokale Builds heißen `vanta-client-<version>-dev.jar`. So testest du sie über den Launcher:

1. Einstellungen → **Entwicklermodus** einschalten und speichern
2. Einstellungen → **Jar selbst auswählen …** und die Jar aus `VantaClient\build\libs` nehmen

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
  bittet Vanta Client dich, ihn zu schließen (sonst überschreibt er die Änderung).
- Vor jeder Änderung wird `launcher_profiles.json.vanta-backup` angelegt.
- Einstellungen liegen in `%APPDATA%\Vanta Client\settings.json`.

## Aufbau

| Datei | Aufgabe |
|---|---|
| `main.js` | Fenster, Ablauf beim Spielen, Kommunikation mit der Oberfläche |
| `preload.js` | sichere Brücke `window.vanta` zur Oberfläche |
| `src/config.js` | Versionen, Repo, Dateinamen |
| `src/minecraft.js` | Fabric, Fabric API, Client, Profil, offiziellen Launcher öffnen |
| `src/modrinth.js` | Modrinth-API: Suche, Projekte, Versionen |
| `src/mods.js` | Bereich „Mods“: erkennen, installieren, aktualisieren, entfernen |
| `src/modswitch.js` | Mods ein- und ausschalten, Mod-Profile, vorgemerkte Änderungen |
| `src/modlist.js` | Liste der Mods mit Modrinth-IDs (`mods.json`) |
| `src/jarinfo.js` | Name, ID und Version aus einer Mod-Jar lesen |
| `src/packs.js` | Packs und Shader: auflisten, hinzufügen, schalten, sortieren, entfernen |
| `src/packinfo.js` | Beschreibung, Bild, Art und Version eines Packs lesen |
| `src/shadermods.js` | Iris und Sodium an- und ausschalten |
| `src/importer.js` | Import aus der normalen `.minecraft` |
| `src/game.js` | erkennt, ob das Spiel läuft |
| `src/zip.js`, `src/nbt.js` | Zip- und NBT-Dateien (`level.dat`) lesen und schreiben |
| `src/packstore.js` | Packs von Modrinth suchen, installieren, aktualisieren |
| `src/defaults.js` | mitgelieferte Mods einmalig installieren |
| `src/check.js` | „Installation prüfen“ |
| `src/errors.js`, `src/log.js` | verständliche Fehlermeldungen, `launcher.log` |
| `src/lang.js`, `src/lang_en.json` | Übersetzung |
| `src/net.js` | Anfragen und Downloads mit Fortschritt |
| `src/updater.js` | automatische Updates des Launchers |
| `src/github.js` | neuestes Release über `version.json` abfragen, mit Zwischenspeicher |
| `src/settings.js` | Einstellungen speichern |
| `renderer/` | Oberfläche (HTML, CSS, JS) |
