package dev.vanta.client.setting;

import dev.vanta.client.util.Lang;

import java.util.Locale;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class NumberSetting extends Setting<Double> {
	private final double min;
	private final double max;
	private final double step;
	private String suffix = "";
	private double namedValue = Double.NaN;
	private String valueName = "";

	public NumberSetting(String name, String description, double defaultValue, double min, double max, double step) {
		super(name, description, defaultValue);
		this.min = min;
		this.max = max;
		this.step = step;
	}

	public NumberSetting suffix(String suffix) {
		this.suffix = suffix;
		return this;
	}

	/** Zeigt bei diesem Wert einen Text statt der Zahl, z. B. "Unbegrenzt". */
	public NumberSetting named(double value, String text) {
		namedValue = value;
		valueName = text;
		return this;
	}

	@Override
	public void set(Double newValue) {
		double v = Math.clamp(newValue, min, max);
		if (step > 0) {
			v = Math.round((v - min) / step) * step + min;
			v = Math.clamp(v, min, max);
		}
		super.set(v);
	}

	/** Nach dem Runden auf die Schrittweite kann der Wert minimal vom Standard abweichen. */
	@Override
	public boolean isDefault() {
		return Math.abs(value - getDefault()) < 1e-6;
	}

	public double getMin() {
		return min;
	}

	public double getMax() {
		return max;
	}

	public double getStep() {
		return step;
	}

	public float getFloat() {
		return value.floatValue();
	}

	public int getInt() {
		return (int) Math.round(value);
	}

	public double getPercent() {
		return (value - min) / (max - min);
	}

	public void setPercent(double percent) {
		set(min + Math.clamp(percent, 0, 1) * (max - min));
	}

	public String getDisplay() {
		if (Math.abs(value - namedValue) < 1e-6) {
			return Lang.tr(valueName);
		}
		String text;
		if (step >= 1) {
			text = Integer.toString(getInt());
		} else if (step >= 0.1) {
			text = String.format(Locale.ROOT, "%.1f", value);
		} else {
			text = String.format(Locale.ROOT, "%.2f", value);
		}
		return text + Lang.tr(suffix);
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement element) {
		if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
			set(element.getAsDouble());
		}
	}
}
