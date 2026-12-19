package dev.phantom.client.setting;

import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class ModeSetting extends Setting<String> {
	private final List<String> modes;

	public ModeSetting(String name, String description, String defaultValue, String... modes) {
		super(name, description, defaultValue);
		this.modes = List.of(modes);
	}

	public List<String> getModes() {
		return modes;
	}

	public boolean is(String mode) {
		return value.equalsIgnoreCase(mode);
	}

	public void cycle(boolean forward) {
		int index = modes.indexOf(value);
		if (index < 0) {
			index = 0;
		}
		index = forward ? (index + 1) % modes.size() : (index - 1 + modes.size()) % modes.size();
		set(modes.get(index));
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement element) {
		if (element != null && element.isJsonPrimitive()) {
			String s = element.getAsString();
			for (String mode : modes) {
				if (mode.equalsIgnoreCase(s)) {
					set(mode);
					return;
				}
			}
		}
	}
}
