package dev.phantom.client.setting;

import java.awt.Color;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/**
 * ARGB-Farbe, intern als HSB + Alpha gespeichert, damit sich die Regler im GUI stabil verhalten.
 */
public class ColorSetting extends Setting<Integer> {
	private float hue;
	private float saturation;
	private float brightness;
	private int alpha;

	public ColorSetting(String name, String description, int argb) {
		super(name, description, argb);
		fromArgb(argb);
	}

	private void fromArgb(int argb) {
		alpha = (argb >>> 24) & 0xFF;
		float[] hsb = Color.RGBtoHSB((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, null);
		hue = hsb[0];
		saturation = hsb[1];
		brightness = hsb[2];
	}

	private void rebuild() {
		int rgb = Color.HSBtoRGB(hue, saturation, brightness) & 0xFFFFFF;
		super.set((alpha << 24) | rgb);
	}

	@Override
	public void set(Integer argb) {
		super.set(argb);
		fromArgb(argb);
	}

	public int getArgb() {
		return value;
	}

	public int getRgb() {
		return value & 0xFFFFFF;
	}

	/** Farbe mit überschriebener Deckkraft (0-255). */
	public int withAlpha(int a) {
		return (Math.clamp(a, 0, 255) << 24) | getRgb();
	}

	public float getHue() {
		return hue;
	}

	public float getSaturation() {
		return saturation;
	}

	public float getBrightness() {
		return brightness;
	}

	public int getAlpha() {
		return alpha;
	}

	public void setHue(float h) {
		hue = Math.clamp(h, 0f, 1f);
		rebuild();
	}

	public void setSaturation(float s) {
		saturation = Math.clamp(s, 0f, 1f);
		rebuild();
	}

	public void setBrightness(float b) {
		brightness = Math.clamp(b, 0f, 1f);
		rebuild();
	}

	public void setAlpha(int a) {
		alpha = Math.clamp(a, 0, 255);
		rebuild();
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(String.format("#%08X", value));
	}

	@Override
	public void fromJson(JsonElement element) {
		if (element == null || !element.isJsonPrimitive()) {
			return;
		}
		try {
			String s = element.getAsString().trim();
			if (s.startsWith("#")) {
				s = s.substring(1);
			}
			set((int) Long.parseLong(s, 16));
		} catch (NumberFormatException ignored) {
		}
	}
}
