package dev.phantom.client.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.FabricLoader;

import dev.phantom.client.PhantomClient;
import dev.phantom.client.gui.ClickGuiScreen;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.Setting;

/**
 * Speichert Module, Einstellungen, Tasten und Panel-Positionen in config/phantomclient.json.
 */
public final class Config {
	private Config() {
	}

	/** Neuer Schlüssel seit dem Umbau des ClickGUIs: Alte Positionen passen nicht mehr zu Größe und Skalierung. */
	private static final String PANELS_KEY = "clickGui";

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(PhantomClient.MOD_ID + ".json");
	}

	/** Übernimmt Einstellungen, Wegpunkte, Listen und Makros aus der Zeit, als der Client noch Tryhide hieß. */
	public static void copyOldFiles() {
		Path dir = FabricLoader.getInstance().getConfigDir();
		for (String suffix : new String[] {"", "-waypoints", "-blocksearch", "-junk", "-macros"}) {
			Path old = dir.resolve("tryhideclient" + suffix + ".json");
			Path current = dir.resolve(PhantomClient.MOD_ID + suffix + ".json");
			if (Files.exists(old) && !Files.exists(current)) {
				try {
					Files.copy(old, current);
				} catch (IOException e) {
					PhantomClient.LOGGER.warn("Konnte {} nicht übernehmen", old.getFileName(), e);
				}
			}
		}
	}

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
		try {
			write(file(), root);
		} catch (IOException e) {
			PhantomClient.LOGGER.warn("Konnte Konfiguration nicht speichern", e);
		}
	}

	/** Schreibt erst in eine zweite Datei. Stürzt das Spiel dabei ab, bleibt die alte heil. */
	static void write(Path path, JsonObject root) throws IOException {
		Files.createDirectories(path.getParent());
		Path temp = path.resolveSibling(path.getFileName() + ".tmp");
		try (Writer w = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
			GSON.toJson(root, w);
		}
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
			if ("en".equals(System.getProperty("phantom.language"))) {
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
						PhantomClient.LOGGER.warn("Konnte Einstellungen von {} nicht laden", m.getName(), e);
					}
				}
			}
			if (root.has("introShown")) {
				introShown = bool(root, "introShown");
			}
			if (root.has("profile") && root.get("profile").isJsonPrimitive()) {
				Profiles.setActive(root.get("profile").getAsString());
			}
			if (root.has(PANELS_KEY) && root.get(PANELS_KEY).isJsonObject()) {
				ClickGuiScreen.loadPanels(root.getAsJsonObject(PANELS_KEY));
			}
		} catch (Exception e) {
			PhantomClient.LOGGER.warn("Konnte Konfiguration nicht laden", e);
			keepBroken(path);
		}
	}

	/** Unlesbare Datei aufheben, sonst würde sie beim nächsten Speichern überschrieben. */
	private static void keepBroken(Path path) {
		try {
			Files.copy(path, path.resolveSibling(path.getFileName() + ".defekt"), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			PhantomClient.LOGGER.warn("Konnte {} nicht sichern", path.getFileName(), e);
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
