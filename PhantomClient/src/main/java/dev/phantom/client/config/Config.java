package dev.phantom.client.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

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
			modules.add(m.getName(), obj);
		}
		root.add("modules", modules);
		root.add(PANELS_KEY, ClickGuiScreen.savePanels());

		try {
			Files.createDirectories(file().getParent());
			try (Writer w = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
				GSON.toJson(root, w);
			}
		} catch (IOException e) {
			PhantomClient.LOGGER.warn("Konnte Konfiguration nicht speichern", e);
		}
	}

	public static void load() {
		Path path = file();
		if (!Files.exists(path)) {
			return;
		}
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
					JsonObject obj = modules.getAsJsonObject(m.getName());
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
					m.setFavorite(obj.has("favorite") && obj.get("favorite").getAsBoolean());
					if (m.savesState() && obj.has("enabled")) {
						m.setEnabledSilently(obj.get("enabled").getAsBoolean());
					}
				}
			}
			if (root.has(PANELS_KEY) && root.get(PANELS_KEY).isJsonObject()) {
				ClickGuiScreen.loadPanels(root.getAsJsonObject(PANELS_KEY));
			}
		} catch (Exception e) {
			PhantomClient.LOGGER.warn("Konnte Konfiguration nicht laden", e);
		}
	}
}
