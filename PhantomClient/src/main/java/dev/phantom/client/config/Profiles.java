package dev.phantom.client.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.FabricLoader;

import dev.phantom.client.PhantomClient;
import dev.phantom.client.hud.Notifications;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.Setting;

/**
 * Mehrere gespeicherte Configs wie "PvP" oder "Farmen". Jedes Profil ist eine Datei in config/phantomclient-profile und
 * enthält an/aus, Einstellungen und Tasten aller Module. Die Kategorie Client (Farben, Sprache, Leistung), Favoriten und
 * die Anordnung des Menüs gelten immer und gehören nicht dazu.
 */
public final class Profiles {
	private static final String SUFFIX = ".json";
	private static final int MAX_NAME = 32;
	private static final long MAX_SIZE = 2_000_000;

	/** Zuletzt geladenes oder gespeichertes Profil, "" = keins. */
	private static String active = "";

	private Profiles() {
	}

	public static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve(PhantomClient.MOD_ID + "-profile");
	}

	private static Path file(String name) {
		return folder().resolve(name + SUFFIX);
	}

	public static String active() {
		return active;
	}

	static void setActive(String name) {
		active = name;
	}

	/** Alle Profile nach Namen sortiert. */
	public static List<String> list() {
		if (!Files.isDirectory(folder())) {
			return List.of();
		}
		try (Stream<Path> files = Files.list(folder())) {
			return files.map(path -> path.getFileName().toString()).filter(name -> name.endsWith(SUFFIX))
				.map(name -> name.substring(0, name.length() - SUFFIX.length())).sorted(String.CASE_INSENSITIVE_ORDER).toList();
		} catch (IOException | UncheckedIOException e) {
			PhantomClient.LOGGER.warn("Konnte Profile nicht auflisten", e);
			return List.of();
		}
	}

	public static boolean exists(String name) {
		return list().stream().anyMatch(other -> other.equalsIgnoreCase(name));
	}

	/** Macht aus einer Eingabe einen Namen, der als Datei erlaubt ist. "" = geht nicht. */
	public static String cleanName(String input) {
		String name = input.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").strip();
		if (name.length() > MAX_NAME) {
			name = name.substring(0, MAX_NAME);
		}
		name = name.replaceAll("[. ]+$", "");
		// Diese Namen gehören Windows
		return name.matches("(?i)(con|prn|aux|nul|com\\d|lpt\\d)(\\..*)?") ? "" : name;
	}

	/** Freier Name: "PvP", sonst "PvP 2", "PvP 3" ... */
	public static String freeName(String wanted) {
		String name = wanted;
		for (int i = 2; exists(name); i++) {
			name = wanted + " " + i;
		}
		return name;
	}

	public static void save(String name) throws IOException {
		JsonObject modules = new JsonObject();
		for (Module m : Modules.all()) {
			if (belongsToProfile(m)) {
				JsonObject obj = Config.moduleToJson(m);
				obj.remove("favorite");
				modules.add(m.getName(), obj);
			}
		}
		JsonObject root = new JsonObject();
		root.addProperty("type", "phantom-profile");
		root.add("modules", modules);
		Config.write(file(name), root);
		active = name;
	}

	public static void load(String name) throws IOException {
		JsonObject modules = read(file(name));
		Notifications.withoutToggles(() -> {
			for (Module m : Modules.all()) {
				if (belongsToProfile(m)) {
					apply(m, modules);
				}
			}
		});
		active = name;
		Config.save();
	}

	private static boolean belongsToProfile(Module m) {
		return m.getCategory() != Category.CLIENT;
	}

	private static void apply(Module m, JsonObject modules) {
		boolean known = modules.has(m.getName()) && modules.get(m.getName()).isJsonObject();
		JsonObject obj = known ? modules.getAsJsonObject(m.getName()) : new JsonObject();
		// Fehlt ein Wert, gilt der Standard, sonst hinge das Ergebnis vom vorherigen Profil ab
		m.getSettings().forEach(Setting::reset);
		try {
			Config.settingsFromJson(m, obj);
		} catch (RuntimeException e) {
			PhantomClient.LOGGER.warn("Konnte Einstellungen von {} nicht laden", m.getName(), e);
		}
		if (m.savesState()) {
			m.setEnabled(Config.bool(obj, "enabled"));
		}
	}

	public static void rename(String from, String to) throws IOException {
		Files.move(file(from), file(to));
		if (active.equals(from)) {
			active = to;
			Config.save();
		}
	}

	public static void delete(String name) throws IOException {
		Files.deleteIfExists(file(name));
		if (active.equals(name)) {
			active = "";
			Config.save();
		}
	}

	/** @return Name des neuen Profils */
	public static String importFile(Path source) throws IOException {
		JsonObject root = new JsonObject();
		root.addProperty("type", "phantom-profile");
		root.add("modules", read(source));
		String fileName = source.getFileName().toString();
		String name = cleanName(fileName.toLowerCase().endsWith(SUFFIX)
			? fileName.substring(0, fileName.length() - SUFFIX.length()) : fileName);
		name = freeName(name.isEmpty() ? "Import" : name);
		Config.write(file(name), root);
		return name;
	}

	public static void export(String name, Path target) throws IOException {
		Files.writeString(target, Files.readString(file(name), StandardCharsets.UTF_8), StandardCharsets.UTF_8);
	}

	/** Liest die Module aus einem Profil oder einer ganzen phantomclient.json. */
	private static JsonObject read(Path path) throws IOException {
		if (Files.size(path) > MAX_SIZE) {
			throw new IOException(path.getFileName() + " ist zu groß für ein Profil");
		}
		try {
			JsonObject root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
			List<String> known = new ArrayList<>();
			JsonObject modules = root.getAsJsonObject("modules");
			for (Module m : Modules.all()) {
				if (modules.has(m.getName())) {
					known.add(m.getName());
				}
			}
			if (known.isEmpty()) {
				throw new IOException(path.getFileName() + " enthält keine Module");
			}
			return modules;
		} catch (JsonParseException | IllegalStateException | ClassCastException | NullPointerException e) {
			throw new IOException(path.getFileName() + " ist kein Profil", e);
		}
	}
}
