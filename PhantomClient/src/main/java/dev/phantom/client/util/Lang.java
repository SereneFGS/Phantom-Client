package dev.phantom.client.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import dev.phantom.client.PhantomClient;

/**
 * Deutsch und Englisch. Im Code stehen die deutschen Texte, die englischen kommen aus lang_en.json (deutscher Text →
 * englischer Text). Übersetzt wird erst beim Anzeigen: Namen von Modulen und Einstellungen bleiben in der Konfiguration
 * deutsch, damit ein Sprachwechsel keine Werte verliert.
 */
public final class Lang {
	private Lang() {
	}

	private static final String FILE = "/assets/phantomclient/lang_en.json";
	private static final Map<String, String> ENGLISH = load();
	private static volatile boolean english;

	private static Map<String, String> load() {
		Map<String, String> map = new HashMap<>();
		try (InputStream in = Lang.class.getResourceAsStream(FILE)) {
			if (in == null) {
				throw new IOException(FILE + " fehlt");
			}
			for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
				.getAsJsonObject().entrySet()) {
				map.put(e.getKey(), e.getValue().getAsString());
			}
		} catch (IOException | RuntimeException e) {
			PhantomClient.LOGGER.warn("Englische Texte konnten nicht geladen werden", e);
		}
		return map;
	}

	public static void setEnglish(boolean value) {
		english = value;
	}

	public static boolean isEnglish() {
		return english;
	}

	/** Text in der eingestellten Sprache. Fehlt die Übersetzung, bleibt er deutsch. */
	public static String tr(String german) {
		return english ? ENGLISH.getOrDefault(german, german) : german;
	}

	/** Text mit Platzhaltern (%s), die nach dem Übersetzen eingesetzt werden. */
	public static String tr(String german, Object... values) {
		String text = tr(german);
		return values.length == 0 ? text : String.format(text, values);
	}
}
