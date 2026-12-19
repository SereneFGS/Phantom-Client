package dev.tryhide.client.config;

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

import dev.tryhide.client.TryhideClient;
import dev.tryhide.client.gui.ClickGuiScreen;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.module.Modules;
import dev.tryhide.client.setting.Setting;

/**
 * Speichert Module, Einstellungen, Tasten und Panel-Positionen in config/tryhideclient.json.
 */
public final class Config {
	private Config() {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(TryhideClient.MOD_ID + ".json");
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
			JsonObject settings = new JsonObject();
			for (Setting<?> s : m.getSettings()) {
				settings.add(s.getName(), s.toJson());
			}
			obj.add("settings", settings);
			modules.add(m.getName(), obj);
		}
		root.add("modules", modules);
		root.add("panels", ClickGuiScreen.savePanels());

		try {
			Files.createDirectories(file().getParent());
			try (Writer w = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
				GSON.toJson(root, w);
			}
		} catch (IOException e) {
			TryhideClient.LOGGER.warn("Konnte Konfiguration nicht speichern", e);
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
					}
					if (obj.has("key")) {
						m.setKey(obj.get("key").getAsInt());
					}
					if (m.savesState() && obj.has("enabled")) {
						m.setEnabledSilently(obj.get("enabled").getAsBoolean());
					}
				}
			}
			if (root.has("panels") && root.get("panels").isJsonObject()) {
				ClickGuiScreen.loadPanels(root.getAsJsonObject("panels"));
			}
		} catch (Exception e) {
			TryhideClient.LOGGER.warn("Konnte Konfiguration nicht laden", e);
		}
	}
}
