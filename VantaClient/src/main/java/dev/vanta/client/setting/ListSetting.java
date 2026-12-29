package dev.vanta.client.setting;

import net.minecraft.client.gui.screens.Screen;

import dev.vanta.client.util.Lang;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Auswahl aus einer längeren Liste, im ClickGUI direkt anklickbar. Einträge lassen sich als Favorit markieren und
 * stehen dann oben.
 */
public class ListSetting extends Setting<Set<String>> {
	public record Option(String name, int rgb) {
	}

	private final boolean multiple;
	private final Supplier<List<Option>> options;
	private final Set<String> favorites = new LinkedHashSet<>();
	private UnaryOperator<Screen> window;

	/**
	 * @param multiple true = mehrere Einträge gleichzeitig, false = genau einer
	 * @param options alle Einträge in ihrer normalen Reihenfolge, darf sich während des Spiels ändern
	 */
	public ListSetting(String name, String description, boolean multiple, Set<String> selected,
		Supplier<List<Option>> options) {
		super(name, description, Set.copyOf(selected));
		this.multiple = multiple;
		this.options = options;
	}

	/** Für sehr lange Listen: Ein Klick öffnet dieses Fenster, statt die Liste aufzuklappen. Übergeben wird das ClickGUI. */
	public ListSetting window(UnaryOperator<Screen> window) {
		this.window = window;
		return this;
	}

	/** null = die Liste klappt im ClickGUI auf */
	public UnaryOperator<Screen> getWindow() {
		return window;
	}

	/** Favoriten zuerst, sonst in normaler Reihenfolge. */
	public List<Option> sorted() {
		List<Option> sorted = new ArrayList<>();
		List<Option> rest = new ArrayList<>();
		for (Option option : options.get()) {
			(favorites.contains(option.name()) ? sorted : rest).add(option);
		}
		sorted.addAll(rest);
		return sorted;
	}

	public boolean isSelected(String name) {
		return value.contains(name);
	}

	/** Klick auf einen Eintrag: auswählen oder (bei Mehrfachauswahl) wieder abwählen. */
	public void click(String name) {
		if (!multiple) {
			set(Set.of(name));
		} else {
			setSelected(name, !isSelected(name));
		}
	}

	public void setSelected(String name, boolean selected) {
		Set<String> next = new LinkedHashSet<>(value);
		if (selected) {
			next.add(name);
		} else {
			next.remove(name);
		}
		set(Set.copyOf(next));
	}

	public boolean isFavorite(String name) {
		return favorites.contains(name);
	}

	public void toggleFavorite(String name) {
		if (!favorites.remove(name)) {
			favorites.add(name);
		}
	}

	/** Kurzer Text für die Zeile im ClickGUI. */
	public String getDisplay() {
		List<String> names = new ArrayList<>();
		for (Option option : options.get()) {
			if (isSelected(option.name())) {
				names.add(Lang.tr(option.name()));
			}
		}
		return names.isEmpty() ? Lang.tr("Keine") : names.size() == 1 ? names.getFirst() : Lang.tr("%s gewählt", names.size());
	}

	private static JsonArray array(Collection<String> names) {
		JsonArray array = new JsonArray();
		names.forEach(array::add);
		return array;
	}

	private static Set<String> names(JsonObject obj, String key) {
		Set<String> names = new LinkedHashSet<>();
		if (obj.has(key) && obj.get(key).isJsonArray()) {
			for (JsonElement el : obj.getAsJsonArray(key)) {
				if (el.isJsonPrimitive()) {
					names.add(el.getAsString());
				}
			}
		}
		return names;
	}

	@Override
	public JsonElement toJson() {
		JsonObject obj = new JsonObject();
		obj.add("selected", array(value.stream().sorted().toList()));
		obj.add("favorites", array(favorites));
		return obj;
	}

	@Override
	public void fromJson(JsonElement element) {
		if (element == null) {
			return;
		}
		if (element.isJsonObject()) {
			JsonObject obj = element.getAsJsonObject();
			Set<String> selected = names(obj, "selected");
			if (multiple || selected.size() == 1) {
				set(Set.copyOf(selected));
			}
			favorites.clear();
			favorites.addAll(names(obj, "favorites"));
		} else if (element.isJsonPrimitive() && !multiple) {
			// Früher war die Auswahl ein einzelner Modus
			String old = element.getAsString();
			if (options.get().stream().anyMatch(o -> o.name().equals(old))) {
				set(Set.of(old));
			}
		}
	}
}
