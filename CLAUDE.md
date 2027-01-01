# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Two independent projects, connected only by the client jar and version numbers:

- `VantaClient/`: Fabric client mod (Java 25, Minecraft 26.1.2) with ClickGUI, HUD and about 120 modules.
- `VantaLauncher/`: Electron app that installs Fabric, Fabric API and the client jar, then opens the official Minecraft Launcher.

UI text, setting names, log messages, comments and READMEs are written in German in the code; identifiers are in English. Both projects translate at display time (see **Language**). Java uses tabs. Keep to this.

## Commands

There are no tests or linters in either project.

Client (in `VantaClient/`, needs JDK 25 via `JAVA_HOME`; the `java` on PATH may be older):

```powershell
.\gradlew.bat build      # jar in build\libs\vanta-client-<version>.jar
.\gradlew.bat runClient  # Loom dev client, uses run/
```

Launcher (in `VantaLauncher/`):

```powershell
npm install
npm start       # run in development
npm run pack    # unpacked build
npm run dist    # unsigned NSIS installer in dist\
```

To try a local client jar through the launcher: Einstellungen → "Jar selbst auswählen …".

## Client architecture

`VantaClient.onInitializeClient` registers everything. `module/ModuleRunner` drives the modules: `onTick` (end of client tick), `onInteract`, `onRender3D` (`LevelRenderEvents.END_MAIN`) and `onRender2D` (through `HudRenderer`). It keeps a list per hook with only the enabled modules that override it, so disabled modules cost nothing. Errors are logged, shown as a notification, and after 10 errors in 10 seconds the module is switched off. Mixins call modules through `ModuleRunner.guard` or `ModuleRunner.ask(module, fallback, ...)` for the same protection.

**Modules** (`module/`, `modules/<category>/`) extend `Module`, or one of these:
- `ActionModule`: runs once when enabled, then turns itself off (meant for key binds).
- `HudModule`: draggable HUD element; implement `draw` and set `width`/`height` there. Position is stored relative to the screen size.

To add a module, create the class and `register` it in `Modules.init()`. If a mixin or another module needs it, also assign it to a static field there. The ClickGUI and config pick it up automatically. The README also lists every module by category.

**Settings** are fields declared as `add(new BoolSetting(...))`, and likewise for Number, Mode, Color and List. A new setting type also needs handling in `ClickGuiScreen`, which switches on `instanceof`.

**Performance rules:**
- Never scan blocks or block entities per frame. `util/ChunkWatcher` reports loaded, unloaded and changed chunks; `util/ChunkScanner` searches blocks in the background; `BlockEntityFinder` (StorageESP, SpawnerFinder) caches finds per chunk. Teleporting fires no unload event, and `level.hasChunk` is always true on the client, so check with `level.getChunkSource().hasChunk`.
- Draw many HUD shapes through one `gui/QuadBatch`; each separate GUI element is compared with all others.
- No new objects per frame. HUD text is rebuilt only when `HudModule.textDue()` says so.
- `modules/client/Performance` ("Leistung") holds the FPS mode and the search intervals. Its "Modul-Zeiten anzeigen" overlay shows the time per module.

**Language:** `util/Lang.tr("German text", values...)` translates through `assets/vantaclient/lang_en.json` (key = German text, `%s` in the same order). Module and setting names, descriptions and modes are translated automatically by `getTitle()`. Add an entry for every new text; a missing one stays German. Logic, config and `getName()` always use the German name.

**Config** (`config/vantaclient.json`) is keyed by the displayed module and setting names, and mode values are stored as their displayed text. Renaming any of them silently drops users' saved values. `config/Profiles` stores several module configurations as files in `config/vantaclient-profile`; the Client category is not part of a profile.

**Loading config skips `onEnable`**: it uses `setEnabledSilently`. A module that is restored as enabled must not depend on state set up in `onEnable`; initialise it lazily or override `savesState()` to return false.

**Mixins** (`mixin/`, listed in `vantaclient.mixins.json`) are thin hooks that delegate to a module through the static fields in `Modules`:
- Null-check the field, since mixins can run before `Modules.init()`.
- Prefix added members with `vanta$`.
- Prefer MixinExtras (`@WrapOperation`, `@ModifyReturnValue`, `@ModifyExpressionValue`) over redirects.
- `defaultRequire` is 1, so a target that doesn't match crashes at startup. Some injections set `require = 0` and instead silently stop working, so check those by hand after a Minecraft update.
- Player mixins must check for the local player, because the integrated server's players go through the same classes.

Every attack, manual or from a module, goes through `MultiPlayerGameMode.attack`. `MultiPlayerGameModeMixin` runs HitSelect, AutoSwap, AutoShieldBreak, WTap and Criticals before it, and the order matters.

`ConnectionMixin` runs on the network thread, so anything it calls (`BackTrack.intercept`, `PopTracker`) must be thread-safe. Packet handlers in `ClientPacketListener` run first on the network thread and again on the game thread; `ClientPacketListenerMixin` only acts on the latter.

Xray has to hook several renderers: vanilla `ModelBlockRenderer`, Fabric's Indigo and Sodium (`Sodium*Mixin`, internal classes targeted by name with `@Pseudo` and `require = 0`), fluids, lightmap and occlusion. The launcher ships Sodium, Iris and Lithium, so check rendering changes with and without them.

**Look:** all colours of the game are in `gui/Theme.java`, those of the launcher in `renderer/theme.css`; keep both in step and don't hard-code colours elsewhere. Text on accent fills uses `Theme.textOn`, because the default accent is white. Menus and HUD use `ClientFont.get()` instead of `mc.font`. `Draw` has `card`, `border`, `gradient`, `glow` and `smoke` (a pre-rendered texture, off in FPS mode). Minecraft's own widgets are restyled by sprites in `assets/minecraft/textures/gui/sprites` (4x resolution, nine-slice), title and loading screen by `ScreenMixin`, `TitleScreenMixin` and `LoadingOverlayMixin`.

**Screens** extend `gui/MenuScreen` (packs, profiles, key overview, introduction); `ClickGuiScreen` is separate.

**Rendering:** `Render3D` takes world coordinates, batches boxes and lines for the frame, and draws them in `flush()`. Its `seeThrough` flag selects the pipeline without a depth test. `VantaRenderTypes.init()` must run early so the pipelines are registered before the first resource reload.

**Rotations and clicks:** never set the player's yaw/pitch directly. Call `Rotations.aim(...)` every tick from `onTick`; it smooths the turn, resolves conflicts by priority and keeps the walking direction (`CAMERA_FREE`, `SILENT`). Attack, place and release items in `onInteract`, which runs where vanilla handles clicks, so the action matches the rotation the server already has. For movement use `Rotations.moveDirection()`, not the player's yaw. `util/Targets` holds the shared target rules, `util/Placement` finds and clicks block faces, `util/SlotSwap` switches and restores hotbar slots, and `util/Keys.hold` presses keys (`setDown` breaks with the "toggle" options).

**Inventory:** use `util/Hotbar`. Inventory indices (hotbar 0–8) differ from player menu slots (hotbar 36–44); convert with `Hotbar.menuSlot`. To fetch items from the closed inventory use `util/InventoryMoves` (one swap click, so nothing can stick to the cursor) instead of hand-written click sequences. `util/Gear` scores armour and tools. `Offhand` yields to `AutoTotem.wantsTotem()`.

**Mace:** `util/Smash` knows whether a hit would be a smash. Smash damage comes from the server's fall distance and ignores the attack cooldown, so modules must not reset the fall distance (`NoFall.sparesMace`), swap the mace away before a hit, or swallow the server's braking motion afterwards (`Velocity`).

Waypoints, block search, junk list and macros each have a manager class with its own JSON file and chat commands, outside `Config`.

## Launcher architecture

- `main.js` holds the window, the `play()` sequence and the IPC handlers. `src/minecraft.js` does the filesystem and launcher work.
- Packs: `src/packs.js` owns files, order and on/off state; `src/packstore.js` finds, installs and updates packs from Modrinth and recognises installed ones by file hash, so there is no list to keep. Whether a pack is a texture or resource pack is decided by its content (`src/packinfo.js`, same rules in the client's `packs/PackFile`).
- Texts go through `t("German text", values...)` (`src/lang.js`, in the window `renderer/lang.js`) and are translated by `src/lang_en.json`; fixed texts in `index.html` are looked up there too. The launcher passes `-Dvanta.language=en` as the client's default for its first start.
- Throw `Error` with a readable text for expected problems. `src/errors.js` turns technical errors into readable ones, `src/log.js` copies every `console.error` to `launcher.log` in the user data folder. Downloads (`src/net.js`) report their progress to the window by themselves.
- The renderer is sandboxed. A new capability needs an `ipcMain` handler, an entry in `preload.js` (`window.vanta`) and the call in `renderer/app.js`.
- The "Mods" area (`src/mods.js`, `src/modrinth.js`, `renderer/mods.js`) treats the mods folder as the truth about what is installed. `src/modlist.js` caches what each jar is (Modrinth IDs, dependencies) in `mods.json` in the user data folder, matched by SHA-512; unknown jars are looked up through Modrinth's `version_files`. Anything that changes the mods folder goes through `exclusive()` in `main.js`. Play may only replace jars matching `fabricApiJarPattern` or `clientJarPattern`; every other mod changes only on a click in the Mods area. The bundled mods (`defaultMods`, `src/defaults.js`) are downloaded from Modrinth once on the first play and then belong to the user; an existing Sodium is never replaced for Iris. Never commit third-party mod jars.
- Packs (`src/packs.js`, `src/packinfo.js`, `renderer/packs.js`) edit `options.txt`, `level.dat` and the Iris config, so they only write while the game is closed (`src/game.js`). In the game, `PacksScreen` and `packs/` do the same job; the data pack library (`datapacks/` and `neue-welten.json` in the game directory) is shared by both, so keep the format in step. `src/shadermods.js` switches Iris and Sodium by renaming to `.jar.disabled`, and Sodium stays on the version Iris depends on.
- Mods on/off (`src/modswitch.js`): disabled jars are `.jar.disabled` (old versions wrote `.jar.aus`, both count, see `jarinfo.readOff`). While the game runs nothing is renamed; changes wait in `vanta-mods.json` in the game directory (`{"pending": {"mod-id": true}}`), written by the launcher and by the client's `packs/ModFiles`, and `play()` applies them first. `vanta-launcher.json` tells the client how to start the launcher with `--restart-game`.
- Modrinth API rules: keep the identifying `userAgent` in `src/config.js`, batch and cache lookups, and stay under 300 requests per minute.
- Launcher self-updates (`src/updater.js`, electron-updater) only run in the packaged app. Every release must carry `version.json`, `latest.yml` and the installer's `.blockmap`, and the installer name must not contain spaces (GitHub renames such files, which breaks `latest.yml`). A locally built installer has the `package.json` version, so it updates itself to the latest release.
- Client and launcher are both called "Vanta Client" for the user (window, installer, exe, shortcuts, `%APPDATA%\Vanta Client`). They used to be called Tryhide, then Phantom Client; the launcher was "Phantom Launcher" for a while. `config.old`, `currentGameDir`/`writeProfile`, `settings.copyOldFiles`, the jar patterns, `breaks` in `fabric.mod.json` and the client's `Config.copyOldFiles` migrate old installations, so keep those old names. The `appId` `dev.tryhide.launcher` must never change: it is how the installer recognises and replaces an existing installation. The GitHub repo keeps the name `SereneFGS/Phantom-Client` because installed launchers look for updates there.
- `settings.set` only accepts known, validated keys, so new settings must be added to both `defaults` and `set`.
- The client runs from its own game directory, `.minecraft\vanta`. The official launcher overwrites `launcher_profiles.json` when it exits, so the profile is only written while it is closed, after making a backup.
- Login and game start are left to the official launcher ("Stufe 1"). Direct login is planned as "Stufe 2".

## Versions and releases

- Minecraft and Fabric Loader versions are set separately in `VantaClient/gradle.properties`, `fabric.mod.json` (`depends`) and `VantaLauncher/src/config.js` (there also `dataVersion` and `packFormats`). Change them together.
- The client version shown in game (`VantaClient.VERSION`) is read from `fabric.mod.json`, which `build.gradle` fills in: `-Pmod_version=...` in the release workflow, otherwise the latest git tag plus `-dev` (e.g. `1.0.3-dev`). There is no version to bump by hand.
- The launcher downloads the client from the latest GitHub release of `SereneFGS/Phantom-Client`. The jar must match `vanta-client-*.jar`.
- Never call `api.github.com` from the launcher (60 requests per hour and IP) and never embed a token. `src/github.js` reads the release's `version.json` (written by the release workflow) from `releases/latest/download/`, on every launcher start and on the refresh button, otherwise at most every 30 minutes, cached in `updates.json`. It never throws: without an answer the installed client starts with a short hint. Launchers up to 1.0.19 still use the API, so keep the asset names.
- Only one client jar may ever be in the mods folder. `selectClient` and `replaceClient` in `src/minecraft.js` enforce this, so go through them when installing a client jar. `-dev` jars survive a play only with the `devMode` setting (off by default).
- An installed release jar (`releaseJarPattern`) is also updated when the launcher opens (`autoUpdateClient` in `main.js`). First installs, hand-picked jars and the game directory move are left to `play()`.
- The launcher skips the download if a file with that name is already installed, so every release needs a new version.
- Pushing a tag like `v1.0.1` runs `.github/workflows/release.yml`, which builds the client jar and the launcher installer with the version from the tag (overriding the `-dev` version and the launcher's `package.json` version) and publishes both. The message of an annotated tag becomes the release notes shown in the launcher.
