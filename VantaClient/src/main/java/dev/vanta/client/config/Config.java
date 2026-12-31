package dev.vanta.client.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.FabricLoader;

import dev.vanta.client.VantaClient;
import dev.vanta.client.gui.ClickGuiScreen;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.Setting;

/**
 * Speichert Module, Einstellungen, Tasten und Panel-Positionen in config/vantaclient.json.
 */
public final class Config {
	private Config() {
	}

	/** Neuer Schlüssel seit dem Umbau des ClickGUIs: Alte Positionen passen nicht mehr zu Größe und Skalierung. */
	private static final String PANELS_KEY = "clickGui";

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(VantaClient.MOD_ID + ".json");
	}

	/** So hieß der Client früher, der neueste Name zuerst. */
	private static final String[] OLD_IDS = {"phantomclient", "tryhideclient"};
	/** Kommen die Einstellungen gerade aus der Zeit vor Vanta? */
	private static boolean fromOldClient;

	/** Übernimmt Einstellungen, Profile, Wegpunkte, Listen und Makros von einem früheren Namen des Clients. */
	public static void copyOldFiles() {
		Path dir = FabricLoader.getInstance().getConfigDir();
		for (String suffix : new String[] {".json", "-waypoints.json", "-blocksearch.json", "-junk.json", "-macros.json",
			"-profile"}) {
			Path current = dir.resolve(VantaClient.MOD_ID + suffix);
			if (Files.exists(current)) {
				continue;
			}
			for (String id : OLD_IDS) {
				Path old = dir.resolve(id + suffix);
				if (!Files.exists(old)) {
					continue;
				}
				try {
					copy(old, current);
					fromOldClient |= suffix.equals(".json");
				} catch (IOException e) {
					VantaClient.LOGGER.warn("Konnte {} nicht übernehmen", old.getFileName(), e);
				}
				break;
			}
		}
	}

	/** Kopiert eine Datei oder einen Ordner mit seinen Dateien (die Profile). */
	private static void copy(Path from, Path to) throws IOException {
		if (!Files.isDirectory(from)) {
			Files.copy(from, to);
			return;
		}
		Files.createDirectories(to);
		try (Stream<Path> files = Files.list(from)) {
			for (Path file : files.filter(Files::isRegularFile).toList()) {
				Files.copy(file, to.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			}
		}
	}

	/** Zuletzt geschriebener Inhalt. */
	private static String lastSaved;

	public static void save() {
		JsonObject root = new JsonObject();
		JsonObject modules = new JsonObject();
		for (Module m : Modules.all()) {
			modules.add(m.getName(), moduleToJson(m));
		}
		root.add("modules", modules);
		root.add(PANELS_KEY, ClickGuiScreen.savePanels());
		root.addProperty("introShown", introShown);
		root.addProperty("profile", Profiles.active());
		String json = GSON.toJson(root);
		if (json.equals(lastSaved) && Files.exists(file())) {
			return; // nichts geändert, das automatische Speichern soll nicht ruckeln
		}
		try {
			write(file(), json);
			lastSaved = json;
		} catch (IOException e) {
			VantaClient.LOGGER.warn("Konnte Konfiguration nicht speichern", e);
		}
	}

	/** Schreibt erst in eine zweite Datei. Stürzt das Spiel dabei ab, bleibt die alte heil. */
	public static void write(Path path, JsonElement root) throws IOException {
		write(path, GSON.toJson(root));
	}

	private static void write(Path path, String json) throws IOException {
		Files.createDirectories(path.getParent());
		Path temp = path.resolveSibling(path.getFileName() + ".tmp");
		Files.writeString(temp, json, StandardCharsets.UTF_8);
		Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
	}

	static JsonObject moduleToJson(Module m) {
		JsonObject obj = new JsonObject();
		if (m.savesState()) {
			obj.addProperty("enabled", m.isEnabled());
		}
		obj.addProperty("key", m.getKey());
		if (m.isFavorite()) {
			obj.addProperty("favorite", true);
		}
		JsonObject settings = new JsonObject();
		for (Setting<?> s : m.getSettings()) {
			settings.add(s.getName(), s.toJson());
		}
		obj.add("settings", settings);
		return obj;
	}

	/** Wurde die Einführung schon gezeigt? Wer den Client schon benutzt hat, braucht sie nicht. */
	private static boolean introShown;

	/** @return true genau einmal: beim allerersten Start */
	public static boolean takeIntro() {
		boolean show = !introShown;
		introShown = true;
		return show;
	}

	public static void load() {
		Path path = file();
		if (!Files.exists(path)) {
			// Erster Start: Sprache vom Launcher übernehmen
			if ("en".equals(System.getProperty("vanta.language"))) {
				Modules.CLICK_GUI.language.set("English");
			}
			return;
		}
		introShown = true;
		try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			JsonElement parsed = JsonParser.parseReader(r);
			if (!parsed.isJsonObject()) {
				return;
			}
			JsonObject root = parsed.getAsJsonObject();
			if (root.has("modules") && root.get("modules").isJsonObject()) {
				JsonObject modules = root.getAsJsonObject("modules");
				for (Module m : Modules.all()) {
					if (!modules.has(m.getName()) || !modules.get(m.getName()).isJsonObject()) {
						continue;
					}
					try {
						loadModule(m, modules.getAsJsonObject(m.getName()));
					} catch (RuntimeException e) {
						// Ein kaputter Wert darf nicht alle anderen Module mitreißen
						VantaClient.LOGGER.warn("Konnte Einstellungen von {} nicht laden", m.getName(), e);
					}
				}
			}
			if (fromOldClient) {
				// Neues Aussehen für alle. Die alten Farben gibt es weiter unter ClickGUI → Farbschema
				Modules.CLICK_GUI.preset.reset();
				Modules.ARRAY_LIST.textColor.reset();
			}
			if (root.has("introShown")) {
				introShown = bool(root, "introShown");
			}
			if (root.has("profile") && root.get("profile").isJsonPrimitive()) {
				Profiles.setActive(root.get("profile").getAsString());
			}
			if (root.has(PANELS_KEY) && root.get(PANELS_KEY).isJsonObject()) {
				ClickGuiScreen.loadPanels(root.getAsJsonObject(PANELS_KEY), fromOldClient);
			}
		} catch (Exception e) {
			VantaClient.LOGGER.warn("Konnte Konfiguration nicht laden", e);
			keepBroken(path);
		}
	}

	/** Unlesbare Datei aufheben, sonst würde sie beim nächsten Speichern überschrieben. */
	public static void keepBroken(Path path) {
		try {
			Files.copy(path, path.resolveSibling(path.getFileName() + ".defekt"), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			VantaClient.LOGGER.warn("Konnte {} nicht sichern", path.getFileName(), e);
		}
	}

	private static void loadModule(Module m, JsonObject obj) {
		settingsFromJson(m, obj);
		m.setFavorite(bool(obj, "favorite"));
		if (m.savesState() && obj.has("enabled")) {
			m.setEnabledSilently(bool(obj, "enabled"));
		}
	}

	/** Einstellungen und Taste eines Moduls. Was fehlt, bleibt, wie es ist. */
	static void settingsFromJson(Module m, JsonObject obj) {
		if (obj.has("settings") && obj.get("settings").isJsonObject()) {
			JsonObject settings = obj.getAsJsonObject("settings");
			for (Setting<?> s : m.getSettings()) {
				if (settings.has(s.getName())) {
					s.fromJson(settings.get(s.getName()));
				} else if (s.getFormerName() != null && settings.has(s.getFormerName())) {
					s.fromJson(settings.get(s.getFormerName()));
				}
			}
			m.migrate(settings);
		}
		if (obj.has("key")) {
			m.setKey(obj.get("key").getAsInt());
		}
	}

	static boolean bool(JsonObject obj, String key) {
		return obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsBoolean();
	}
}
