# Phantom Client (Fabric, Minecraft 26.1.2)

## Installieren (Windows)
Am einfachsten über den **Phantom Launcher**: Er installiert Java, Fabric und den Client von selbst und hält alles aktuell.

Manuell bauen: im Ordner ein Terminal öffnen und
```
Get-ChildItem -Recurse | Unblock-File
.\gradlew.bat build
```
Die fertige Jar liegt in `build\libs` und kommt zusammen mit der Fabric API in `%appdata%\.minecraft\phantom\mods` (Spielordner des Launchers). Dort darf immer nur eine Client-Jar liegen.

## Bedienung
| Taste | Aktion |
|---|---|
| Rechts-Shift | ClickGUI öffnen/schließen |
| C (halten) | Zoom, Mausrad = stärker/schwächer |

Im ClickGUI:
- **Linksklick** auf Modul: an/aus
- **Rechtsklick** auf Modul: Einstellungen auf-/zuklappen
- **Mittelklick** auf Modul: Taste belegen (Entf = keine Taste, Esc = abbrechen)
- **Kopfzeile ziehen**: Panel verschieben, **Rechtsklick auf Kopfzeile**: einklappen
- **Regler**: ziehen, Rechtsklick = Standardwert
- **Farben**: anklicken → Farbton, Sättigung, Helligkeit, Deckkraft
- **Panels zurücksetzen** (neben der Suche): alle Panels neu anordnen
- **Stern** neben einem Modul: als Favorit markieren, es erscheint dann im Panel „Favoriten“
- **HUD bearbeiten**: HUD-Elemente mit der Maus verschieben (nur dort möglich), „Fertig“ oder Esc beendet
- **Listen** (Block-Suche, Struktur-Suche): anklicken = auswählen, Stern = Favorit, steht dann oben
- Einfach lostippen = Suche

### Wegpunkte (Chat-Befehle)
- `/wp add <Name>` – Wegpunkt an deiner Position
- `/wp remove <Name>` – löschen
- `/wp list` – alle Wegpunkte hier
- `/wp clear` – alle Wegpunkte in dieser Welt/Dimension löschen

### Block-Suche (Chat-Befehle)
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

Einstellungen: `config/phantomclient.json`, Wegpunkte: `config/phantomclient-waypoints.json`.

## Module
**Combat**: KillAura (weiche Drehung, Priorität Nähe, Leben oder Fadenkreuz), AimAssist (zieht das Fadenkreuz sanft zum Ziel, FOV und Stärke einstellbar), Criticals (Schläge am Boden werden kritische Treffer, nicht beim Sprinten), AutoClicker (Min/Max-CPS, nur auf Wesen), AutoTotem (aus der Hotbar ohne Inventar-Klick, optional auch aus dem Inventar), FastCrystal (Rechtsklick halten: setzen und sofort zerstören), FastAnchor (Rechtsklick halten: mit Glowstone laden und zünden, nicht im Nether), Velocity (Rückstoß horizontal/vertikal in %, optional auch Explosionen), Reach (zusätzliche Reichweite für Schläge und Blöcke), SilentAura (KillAura ohne Kameradrehung), TriggerBot (schlägt zu, wenn du auf ein Ziel zielst), HitBoxes (größere Hitboxen beim Anvisieren), WTap (Sprint nach Schlägen zurücksetzen), BackTrack (Gegner kurz in der Vergangenheit), HitSelect (nutzlose Schläge auslassen), NoCooldown (Cooldown-Anzeige ausblenden oder Cooldown in KillAura, SilentAura, TriggerBot und AutoClicker ignorieren), AutoShieldBreak (Axt gegen blockende Gegner), AntiBot (NPCs ignorieren), HitThroughWebs (durch Spinnweben, Gras und Blumen treffen), BowAimbot (zielt mit berechneter Flugbahn), BowSpam (Bogen automatisch loslassen)
**Render**: ESP (Glow, 2D/3D-Boxen, Nametags, Lebensbalken, Entfernungsfarbe, Tracer), Tracers (eigenes Modul), StorageESP, Block-Suche (Spawner, Portale, Shulker, eigene Blöcke), Struktur-Suche (nur Einzelspieler), Shulker-Vorschau, Xray (Durchsichtig: nur Erze bleiben sichtbar, oder Boxen um Erze), NoRender (Feuer, Schaden-Wackeln, Kürbis, Unterwasser, Pulverschnee), Breadcrumbs, Waypoints, Fullbright, Freecam, FreeLook (linke Alt-Taste halten), HoleESP, Partikel (Treffer-Partikel, Spur, Partikel ausblenden), Hand-Ansicht, Kein Nebel, Zoom, NameTags (Name, Leben, Rüstung und Item), Trajectories (Flugbahnen), SkeletonESP (Strichmännchen durch Wände), Wallhack (Chams: Spieler und Mobs farbig durch Wände), LogoutSpots (wo sich Spieler ausgeloggt haben)
**Movement**: Fly, Speed, Step, Jesus, Spider, NoFall, Sprint, SafeWalk (Legit: schleicht an Kanten, Normal), InventoryMove, NoSlow, LongJump, HighJump (Sprunghöhe einstellbar), Strafe, ElytraFly (ohne Raketen), AntiVoid, FastLadder, Reit-Tempo, BoatFly, Blink (für den Server stillstehen)
**Player**: AutoTool, AutoEat, FastPlace, ChestStealer, Dupe (nur Einzelspieler), AutoRefill (keine Kampf-Items), InventoryCleaner, FastBreak, AutoMine, AutoSort, AutoBuild (Plattform, Wand, Säule, Treppe, Ring), Scaffold (Legit mit echter Kameradrehung oder Silent, Tower, Keep Y, Expand), Clutch (rettet beim Fallen mit einem Block), AirPlace (Blöcke in die Luft setzen), VeinMiner (ganze Erzader abbauen), AutoMend (Mending-Items mit Erfahrungsfläschchen reparieren), AutoFarm, AutoArmor, ArmorSwitch (Elytra ⇄ Brustplatte per Taste), AutoHeal, AutoSoup, AutoPot, ThrowPot (per Taste), AutoGapple, AutoPearl (per Taste), AutoSwap (beste Waffe beim Schlagen), Refill (Suppen/Tränke in die Hotbar)
**Utility**: AutoFish, AutoReconnect, MLG (Wassereimer), AutoRespawn, AntiAFK, PopCounter, Makros, Panic, Todespunkt, Haltbarkeits-Warnung, Effekt-Warnung, Timer (Spieltempo), AutoLogout (bei wenig Leben oder Spielern in der Nähe)
**HUD**: Watermark, ArrayList, Info, Keystrokes, ArmorHUD, PotionHUD, TargetHUD, Reach-Anzeige, Combo, Totem-Anzeige, Hitmarker, Seed-Anzeige (nur Einzelspieler), Radar, DirectionHUD, SessionInfo
**Client**: ClickGUI (Farbschemata: Lila, Ozean, Smaragd, Feuer, Gold, Rosa, Eigene), Notifications

Viele dieser Module sind auf normalen Servern verboten und werden vom Anticheat erkannt – auf solchen Servern riskierst du einen Bann.
