package dev.phantom.client.util;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

/** Tastennamen für Chat-Befehle, z. B. "R", "F6", "NUM1", "LALT". */
public final class KeyNames {
	private KeyNames() {
	}

	private static final Map<String, Integer> BY_NAME = new LinkedHashMap<>();

	static {
		for (char c = 'A'; c <= 'Z'; c++) {
			BY_NAME.put(String.valueOf(c), GLFW.GLFW_KEY_A + (c - 'A'));
		}
		for (int i = 0; i <= 9; i++) {
			BY_NAME.put(String.valueOf(i), GLFW.GLFW_KEY_0 + i);
		}
		for (int i = 1; i <= 25; i++) {
			BY_NAME.put("F" + i, GLFW.GLFW_KEY_F1 + i - 1);
		}
		for (int i = 0; i <= 9; i++) {
			BY_NAME.put("NUM" + i, GLFW.GLFW_KEY_KP_0 + i);
		}
		BY_NAME.put("TAB", GLFW.GLFW_KEY_TAB);
		BY_NAME.put("CAPS", GLFW.GLFW_KEY_CAPS_LOCK);
		BY_NAME.put("LSHIFT", GLFW.GLFW_KEY_LEFT_SHIFT);
		BY_NAME.put("RSHIFT", GLFW.GLFW_KEY_RIGHT_SHIFT);
		BY_NAME.put("LCTRL", GLFW.GLFW_KEY_LEFT_CONTROL);
		BY_NAME.put("RCTRL", GLFW.GLFW_KEY_RIGHT_CONTROL);
		BY_NAME.put("LALT", GLFW.GLFW_KEY_LEFT_ALT);
		BY_NAME.put("RALT", GLFW.GLFW_KEY_RIGHT_ALT);
		BY_NAME.put("INS", GLFW.GLFW_KEY_INSERT);
		BY_NAME.put("DEL", GLFW.GLFW_KEY_DELETE);
		BY_NAME.put("HOME", GLFW.GLFW_KEY_HOME);
		BY_NAME.put("END", GLFW.GLFW_KEY_END);
		BY_NAME.put("PGUP", GLFW.GLFW_KEY_PAGE_UP);
		BY_NAME.put("PGDN", GLFW.GLFW_KEY_PAGE_DOWN);
		BY_NAME.put("UP", GLFW.GLFW_KEY_UP);
		BY_NAME.put("DOWN", GLFW.GLFW_KEY_DOWN);
		BY_NAME.put("LEFT", GLFW.GLFW_KEY_LEFT);
		BY_NAME.put("RIGHT", GLFW.GLFW_KEY_RIGHT);
	}

	/** Taste aus dem Namen oder -1. */
	public static int parse(String name) {
		Integer code = BY_NAME.get(name.trim().toUpperCase(Locale.ROOT));
		return code == null ? -1 : code;
	}

	public static String name(int code) {
		for (Map.Entry<String, Integer> e : BY_NAME.entrySet()) {
			if (e.getValue() == code) {
				return e.getKey();
			}
		}
		return "#" + code;
	}

	/** Kurzer Name für die Anzeige, auch für Tasten, die von der Tastatur-Sprache abhängen (z. B. Ö). */
	public static String display(int key) {
		if (key == GLFW.GLFW_KEY_SPACE) {
			return "SPACE";
		}
		boolean letter = key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z;
		if (!letter && BY_NAME.containsValue(key)) {
			return name(key);
		}
		String name = InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString().toUpperCase(Locale.ROOT);
		return name.length() > 8 ? name.substring(0, 8) : name;
	}

	public static Iterable<String> names() {
		return BY_NAME.keySet();
	}
}
