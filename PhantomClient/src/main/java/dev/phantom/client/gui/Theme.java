package dev.phantom.client.gui;

import java.awt.Color;

import dev.phantom.client.module.Modules;
import dev.phantom.client.modules.client.ClickGuiModule;

/**
 * Farben im Stil eines modernen PvP-Clients: sehr dunkle Panels, eine Akzentfarbe.
 */
public final class Theme {
	private Theme() {
	}

	/** Leicht durchsichtig, damit man das Spiel dahinter noch ahnt. */
	public static final int PANEL = 0xDC121217;
	public static final int SETTINGS_BG = 0x50000000;
	public static final int TOOLTIP = 0xF4101014;
	public static final int LINE = 0x16FFFFFF;
	public static final int HUD_BOX = 0x96101014;
	public static final int TEXT = 0xFFF2F2F6;
	public static final int TEXT_DIM = 0xFFA6A6B2;
	public static final int TEXT_MUTED = 0xFF6C6C7A;
	public static final int TRACK = 0xFF2B2B34;
	public static final int OUTLINE = 0x30FFFFFF;

	/** Akzentfarbe; bei Regenbogen-Modus abhängig von einem Versatz (z. B. Zeile). */
	public static int accent(float offset) {
		ClickGuiModule gui = Modules.CLICK_GUI;
		if (gui == null) {
			return 0xFF7C5CFF;
		}
		if (gui.rainbow.isOn()) {
			float speed = gui.rainbowSpeed.getFloat();
			float hue = ((System.currentTimeMillis() % 100000L) / 1000f * 0.1f * speed + offset) % 1f;
			if (hue < 0) {
				hue += 1f;
			}
			return 0xFF000000 | (Color.HSBtoRGB(hue, 0.55f, 1f) & 0xFFFFFF);
		}
		return 0xFF000000 | gui.primaryRgb();
	}

	public static int accent() {
		return accent(0f);
	}

	/** Zweite Farbe für Verläufe. */
	public static int accentSecondary(float offset) {
		ClickGuiModule gui = Modules.CLICK_GUI;
		if (gui != null && gui.rainbow.isOn()) {
			return accent(offset + 0.15f);
		}
		if (gui == null) {
			return 0xFF4FC3F7;
		}
		return 0xFF000000 | gui.secondaryRgb();
	}

	public static int withAlpha(int argb, int alpha) {
		return (Math.clamp(alpha, 0, 255) << 24) | (argb & 0xFFFFFF);
	}

	/** Multipliziert die vorhandene Deckkraft mit einem Faktor 0..1. */
	public static int fade(int argb, float factor) {
		int a = (argb >>> 24) & 0xFF;
		return withAlpha(argb, Math.round(a * Math.clamp(factor, 0f, 1f)));
	}

	public static int mix(int c1, int c2, float t) {
		t = Math.clamp(t, 0f, 1f);
		int a = Math.round(((c1 >>> 24) & 0xFF) + (((c2 >>> 24) & 0xFF) - ((c1 >>> 24) & 0xFF)) * t);
		int r = Math.round(((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
		int g = Math.round(((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
		int b = Math.round((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	/** Welle zwischen Akzent und Zweitfarbe, für ArrayList und Logo. */
	public static int wave(float offset) {
		ClickGuiModule gui = Modules.CLICK_GUI;
		if (gui != null && gui.rainbow.isOn()) {
			return accent(offset);
		}
		float t = (float) ((Math.sin((System.currentTimeMillis() / 600.0) - offset * 6.0) + 1.0) / 2.0);
		return mix(accent(), accentSecondary(0f), t);
	}
}
