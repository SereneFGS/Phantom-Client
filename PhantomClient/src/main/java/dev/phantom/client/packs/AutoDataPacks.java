package dev.phantom.client.packs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.FabricLoader;

import dev.phantom.client.PhantomClient;

/**
 * Data Packs, die jede neue Welt bekommt. Man wählt sie im Launcher aus: Sie liegen in {@code <Spielordner>/datapacks},
 * die Namen stehen dort in neue-welten.json, das oberste Pack zuerst.
 */
public final class AutoDataPacks {
	private AutoDataPacks() {
	}

	private static Path folder() {
		return FabricLoader.getInstance().getGameDir().resolve("datapacks");
	}

	public static List<String> names() {
		List<String> names = new ArrayList<>();
		Path list = folder().resolve("neue-welten.json");
		if (!Files.isRegularFile(list)) {
			return names;
		}
		try {
			for (JsonElement element : JsonParser.parseString(Files.readString(list)).getAsJsonArray()) {
				String name = element.getAsString();
				// Nur Dateien direkt in diesem Ordner
				if (!name.contains("/") && !name.contains("\\") && !name.contains("..") && Files.exists(folder().resolve(name))) {
					names.add(name);
				}
			}
		} catch (IOException | RuntimeException e) {
			PhantomClient.LOGGER.warn("neue-welten.json ist nicht lesbar", e);
		}
		return names;
	}

	/**
	 * Kopiert die ausgewählten Data Packs nach target.
	 * @return ihre IDs in der Reihenfolge von Minecraft (das oberste zuletzt)
	 */
	public static List<String> copyTo(Path target) {
		List<String> ids = new ArrayList<>();
		for (String name : names().reversed()) {
			try {
				copy(folder().resolve(name), target.resolve(name));
				ids.add("file/" + name);
			} catch (IOException e) {
				PhantomClient.LOGGER.warn("Data Pack {} konnte nicht kopiert werden", name, e);
			}
		}
		return ids;
	}

	/** Kopiert eine Datei oder einen ganzen Ordner. Überschreibt nichts. */
	public static void copy(Path source, Path target) throws IOException {
		try (Stream<Path> files = Files.walk(source)) {
			for (Path file : (Iterable<Path>) files::iterator) {
				Files.copy(file, file.equals(source) ? target : target.resolve(source.relativize(file).toString()));
			}
		}
	}
}
