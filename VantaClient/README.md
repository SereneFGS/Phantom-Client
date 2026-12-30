# Vanta Client (Fabric, Minecraft 26.1.2)

## Installieren (Windows)
Am einfachsten mit `Vanta-Client-Setup-….exe` aus den Releases: Der Launcher installiert Java, Fabric und den Client von selbst und hält alles aktuell.

Manuell bauen: im Ordner ein Terminal öffnen und
```
Get-ChildItem -Recurse | Unblock-File
.\gradlew.bat build
```
Die fertige Jar liegt in `build\libs` und kommt zusammen mit der Fabric API in `%appdata%\.minecraft\vanta\mods` (Spielordner des Launchers). Dort darf immer nur eine Client-Jar liegen.

## Bedienung
| Taste | Aktion |
|---|---|
| Rechts-Shift | ClickGUI öffnen/schließen |
| C (halten) | Zoom, Mausrad = stärker/schwächer |

Im ClickGUI:
- **Linksklick** auf Modul: an/aus
- **Rechtsklick** auf Modul: Einstellungen auf-/zuklappen
- **Mittelklick** auf Modul: Taste belegen (Entf = keine Taste, Esc = abbrechen)
- **Klick auf die Kopfzeile**: Panel ein-/ausklappen
- **Auswahlfelder** (Modus usw.): Linksklick klappt die Auswahl auf, Rechtsklick wechselt direkt weiter
- **Regler**: ziehen, Rechtsklick = Standardwert
- **Farben**: anklicken → Farbton, Sättigung, Helligkeit, Deckkraft
- **Stern** neben einem Modul: als Favorit markieren, es erscheint dann im Panel „Favoriten“
- **HUD bearbeiten**: HUD-Elemente und Panels (Combat, Utility usw.) ziehen, Rechtsklick schaltet ein HUD-Element ein oder aus. Elemente rasten an den Rändern, der Mitte und an anderen Elementen ein. Größe: Mausrad über dem Element oder die Ecke unten rechts ziehen. Ein angeklicktes Element bekommt eine Leiste für Hintergrund-Deckkraft, Textfarbe und Schatten. Außerhalb dieses Modus ist nichts verschiebbar
- **Block-Suche**: Klick auf „Blöcke“ öffnet ein Fenster mit allen Blöcken, sortiert in Menüs wie Erze, Lager oder Redstone. Lostippen sucht, „Alle an“ und „Alle aus“ gelten für das offene Menü, der Stern stellt einen Block nach oben. „Falsche Blöcke ausblenden“ lässt auf Servern mit Anti-Xray die Köder-Erze und eingemauerte Köder-Kisten weg
- **Listen** (z. B. Struktur-Suche): anklicken = auswählen, Stern = Favorit, steht dann oben
- **Packs** (unten): Texture Packs, Resource Packs, Data Packs und Shader wechseln, ohne ins Minecraft-Menü zu müssen
- **Mods** (unten): installierte Mods ein- und ausschalten (gilt nach dem Neustart, „Jetzt neu starten“ öffnet dafür den Launcher). Im Tab „Sofort“: Shader, Minimap und alle Module
- Einfach lostippen = Suche
- **Pfeil neben einer Einstellung**: auf den Standardwert zurücksetzen. Erscheint nur, wenn sie geändert ist
- **Maus über Modul oder Einstellung**: kurze Beschreibung
- **Profile** (unten): mehrere Configs wie „PvP“ oder „Farmen“ speichern, laden, umbenennen, importieren und exportieren
- **Tasten** (unten): alle Keybinds an einem Ort, doppelt belegte sind markiert
- **Hilfe** (unten): die Einführung vom ersten Start noch einmal

Die Sprache (Deutsch/Englisch) und die Unschärfe im Hintergrund stehen im Modul „ClickGUI“.

### Mehr FPS
Im Modul **Leistung** (Client) gibt es den **FPS-Modus**: ohne Animationen, Rauch, Unschärfe, Leuchten und aufwendige Effekte. Dort stellst du auch ein, wie oft Such-Module neu rechnen, und kannst dir die Zeit pro Modul anzeigen lassen. Ausgeschaltete Module kosten nichts. Der Client läuft mit Sodium, Lithium und Iris, die der Launcher mitbringt.

Hat ein Modul einen Fehler, läuft das Spiel weiter: Es kommt eine Meldung unten rechts, Details stehen im Log. Tritt der Fehler ständig auf, schaltet sich das Modul aus.

### Items aus dem ganzen Inventar
AutoTotem, Offhand, FastCrystal, FastAnchor, AutoEat, AutoGapple und AutoTool holen Items auch aus dem restlichen Inventar, ohne dass du es öffnest. Das geht über einen Tausch-Klick und lässt sich pro Modul abschalten (bei AutoTool ist es anfangs aus). Ist die Hotbar voll, wird dafür ein anderer Slot getauscht, am liebsten einer mit Blöcken. Solange eine Kiste offen ist, passiert nichts.

### Wegpunkte (Chat-Befehle)
- `/wp add <Name>` – Wegpunkt an deiner Position
- `/wp remove <Name>` – löschen
- `/wp list` – alle Wegpunkte hier
- `/wp clear` – alle Wegpunkte in dieser Welt/Dimension löschen
- Per Taste: dem Modul „Wegpunkt setzen“ (Utility) eine Taste geben. Beim Tod setzt „Todespunkt“ automatisch einen Wegpunkt

### Block-Suche (Chat-Befehle)
Am einfachsten geht es im Menü (siehe oben). Per Befehl:
- `/bsuche add <Block>` – eigenen Block suchen, z. B. `/bsuche add minecraft:diamond_block`
- `/bsuche remove <Block>` – wieder entfernen
- `/bsuche list` – eigene Blöcke anzeigen
- `/bsuche clear` – alle eigenen Blöcke entfernen

### Seed
- `/tseed` – Seed in die Zwischenablage kopieren (nur Einzelspieler)

### InventoryCleaner (Chat-Befehle)
- `/muell add <Item>` – eigenes Item wegwerfen lassen, z. B. `/muell add minecraft:cobblestone`
- `/muell remove <Item>`, `/muell list`, `/muell clear`

### Makros (Modul "Makros" einschalten)
- `/makro add <Taste> <Text>` – z. B. `/makro add H /home` oder `/makro add F6 gg`
- `/makro remove <Taste>`, `/makro list`, `/makro clear`
- Tasten: A–Z, 0–9, F1–F25, NUM0–NUM9, LALT, RALT, LCTRL, RCTRL, TAB, CAPS, INS, DEL, HOME, END, PGUP, PGDN, Pfeiltasten (UP, DOWN, LEFT, RIGHT)

Einstellungen: `config/vantaclient.json`, Wegpunkte: `config/vantaclient-waypoints.json`.

## Module
**Combat**: KillAura (Priorität Nähe, Leben oder Fadenkreuz; Rotation Kamera, Kamera frei, Unsichtbar oder Keine; Schlagtempo nach Cooldown oder CPS), AimAssist (zieht das Fadenkreuz sanft zum Ziel, FOV und Stärke einstellbar), Criticals (Schläge am Boden werden kritische Treffer, nicht beim Sprinten), AutoClicker (Min/Max-CPS, links und rechts, optional nur mit Schwert, Axt oder Mace), AutoTotem (aus dem ganzen Inventar, ohne es zu öffnen, immer oder nur bei wenig Leben), Mace (wechselt beim Fallen auf den Mace und danach zurück), Offhand (Totem, Goldapfel oder Endkristall in der Nebenhand, bei wenig Leben ein Totem), FastCrystal (Rechtsklick halten: Kristall in die Hand nehmen, setzen und sofort zerstören), FastAnchor (Rechtsklick halten: mit Glowstone laden und zünden, nicht im Nether), Velocity (Rückstoß horizontal/vertikal in %, optional auch Explosionen), Reach (zusätzliche Reichweite für Schläge und Blöcke), SilentAura (KillAura ohne Kameradrehung), TriggerBot (schlägt zu, wenn du auf ein Ziel zielst), HitBoxes (größere Hitboxen beim Anvisieren), WTap (Sprint nach Schlägen zurücksetzen), BackTrack (Gegner kurz in der Vergangenheit), HitSelect (nutzlose Schläge auslassen), NoCooldown (Cooldown-Anzeige ausblenden oder Cooldown in KillAura, SilentAura, TriggerBot und AutoClicker ignorieren), AutoShieldBreak (Axt gegen blockende Gegner), AntiBot (NPCs und Anti-Cheat-Bots erkennen: Basic oder Advanced, Tab-Liste, Ping, doppelte Namen/UUIDs, unsichtbar aufgetaucht, bewegt sich nie, Präfixe wie [NPC]; in ESP ausblenden oder eigene Farbe), AutoDoubleHand (bei Gefahr ein Totem in die Haupthand, sodass du in beiden Händen eins hast; arbeitet mit AutoTotem zusammen), HitThroughWebs (durch Spinnweben, Gras und Blumen treffen), BowAimbot (zielt mit berechneter Flugbahn), BowSpam (Bogen automatisch loslassen)
**Ghost**: FastBridge (Eagle, Legit oder Speed: rechnet die Bewegung voraus, schleicht vor der Kante und setzt den Block, Sicherheitsabstand einstellbar, Blöcke nachnehmen, Block-Zähler unter dem Fadenkreuz), Knockback Delay (eigenen Rückstoß ein paar Millisekunden später anwenden, mit Zufall und Chance; verträgt sich mit Velocity), JumpReset (springt beim Treffer im richtigen Moment gegen den Rückstoß; Chance, Verzögerung, nur beim Angreifen, nur mit Gegner in Reichweite)
**Render**: ESP (Glow, 2D-, 3D- und Ecken-Boxen, Nametags, Lebensbalken, Entfernungsfarbe, Tracer), Tracers (Spieler, Monster, Tiere, Items, Lager-Blöcke, Spawner, je mit Farbe und Reichweite), StorageESP (auch Loren mit Kiste und Trichter; Farbe pro Art, Reichweite zur Seite, Tiefe, Höhe, Namen, blendet Köder-Kisten und vorgetäuschte Basen aus, zeigt auf solchen Servern unter der Erde nur geprüfte Kisten), SpawnerFinder (Spawner mit Monster-Name, Trial-Spawner, Tresore), Block-Suche (alle Blöcke des Spiels, sortiert nach Erzen, Lager, Redstone und mehr), Struktur-Suche (nur Einzelspieler), Shulker-Vorschau, Xray (Durchsichtig: nur Erze bleiben sichtbar, oder Boxen um Erze), NoRender (Feuer, Schaden-Wackeln, Kürbis, Unterwasser, Pulverschnee), Breadcrumbs, Waypoints, Fullbright (Helligkeit einstellbar), Freecam, FreeLook (linke Alt-Taste halten), HoleESP, Partikel (Treffer-Partikel, Spur, Partikel ausblenden), Hand-Ansicht, Kein Nebel, Zoom, NameTags (Name, Leben, Rüstung und Item), Trajectories (Flugbahnen), SkeletonESP (Strichmännchen durch Wände), Wallhack (Chams: Spieler und Mobs farbig durch Wände), LogoutSpots (wo sich Spieler ausgeloggt haben), Low Fire (Feuer-Overlay tiefer und durchsichtiger), Low Shield (Schild in der Hand tiefer und kleiner, getrennt für links und rechts)
**Movement**: Fly (Kreativ, Schweben, Jetpack, Gleiten), Speed (Boden, Hüpfen, Strafen), Step, Jesus, Spider, NoFall (setzt mit dem Mace aus, damit Smash-Angriffe gehen), Sprint (vorwärts oder alle Richtungen), SafeWalk (Legit: schleicht an Kanten, Normal), InventoryMove, NoSlow, LongJump, HighJump (Sprunghöhe einstellbar), Strafe, ElytraFly (ohne Raketen), TridentBoost (mehr Schwung mit Sog-Dreizack, horizontal und vertikal getrennt), AntiVoid, FastLadder, Reit-Tempo, BoatFly, Blink (für den Server stillstehen)
**Player**: AutoTool (Effizienz zählt mit), AutoEat, FastPlace (Pause einstellbar), ChestStealer (Müll liegen lassen), Dupe (nur Einzelspieler), AutoRefill (Kampf-Items nur auf Wunsch), InventoryCleaner (auch schlechtere Rüstung und Werkzeuge), FastBreak, AutoMine, AutoSort, AutoBuild (Plattform, Wand, Säule, Treppe, Ring), Scaffold (Legit mit echter Kameradrehung oder Silent, Tower, Keep Y, Expand), Clutch (rettet beim Fallen mit einem Block), AirPlace (Blöcke in die Luft setzen), VeinMiner (ganze Erzader abbauen), AutoMend (Mending-Items mit Erfahrungsfläschchen reparieren), AutoFarm, AutoArmor (bewertet Material und Verzauberungen), ArmorSwitch (Elytra ⇄ Brustplatte per Taste), AutoHeal, AutoSoup, AutoPot, ThrowPot (per Taste), AutoGapple, AutoPearl (per Taste), AutoSwap (beste Waffe beim Schlagen), Refill (Suppen, Tränke, Goldäpfel, Kristalle, Perlen, Totems in die Hotbar)
**Utility**: AutoFish, AutoReconnect, MLG (Wassereimer), AutoRespawn, AntiAFK, PopCounter, Makros, Panic, Todespunkt, Wegpunkt setzen (per Taste), Haltbarkeits-Warnung, Effekt-Warnung, Timer (Spieltempo), AutoLogout (bei wenig Leben oder Spielern in der Nähe)
**HUD**: Watermark, ArrayList (nur Modulnamen; Ecke, Farben, Schrift und ausgeblendete Module einstellbar), Info, Keystrokes, ArmorHUD, PotionHUD, TargetHUD, Reach-Anzeige, Combo, Totem-Anzeige, Hitmarker, Seed-Anzeige (nur Einzelspieler), Radar, DirectionHUD, SessionInfo, FPS-, CPS- und Ping-Anzeige, Koordinaten (mit Blickrichtung und Biom), Tempo-Anzeige, Uhrzeit & Server. Jedes Element lässt sich unter „HUD bearbeiten“ verschieben, vergrößern und gestalten; Clean HUD blendet alle auf einmal aus
**Client**: ClickGUI (Farbschemata: Vanta, Lila, Ozean, Smaragd, Feuer, Gold, Rosa, Eigene; Schrift, Rauch, Sprache, Unschärfe), Leistung (FPS-Modus, Suchabstände, Kosten pro Modul), Notifications (Meldungen unten rechts, abschaltbar), Clean HUD (blendet ArrayList, Watermark, Meldungen und Chat-Nachrichten des Clients aus)

Die Schrift in Menüs und HUD ist Poppins (SIL Open Font License, abschaltbar unter ClickGUI → Schrift, Lizenz in `assets/vantaclient/font/poppins-license.txt`).

Viele dieser Module sind auf normalen Servern verboten und werden vom Anticheat erkannt – auf solchen Servern riskierst du einen Bann.
