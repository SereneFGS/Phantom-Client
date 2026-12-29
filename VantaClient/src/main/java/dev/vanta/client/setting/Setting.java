package dev.vanta.client.setting;

import dev.vanta.client.util.Lang;

import java.util.function.BooleanSupplier;

import com.google.gson.JsonElement;

public abstract class Setting<T> {
	private static int version;

	private final String name;
	private final String description;
	protected T value;
	private final T defaultValue;
	private BooleanSupplier visibility = () -> true;
	private String formerName;

	protected Setting(String name, String description, T defaultValue) {
		this.name = name;
		this.description = description;
		this.value = defaultValue;
		this.defaultValue = defaultValue;
	}

	public String getName() {
		return name;
	}

	/** Name in der eingestellten Sprache. getName() ist der feste Schlüssel für die Konfiguration. */
	public String getTitle() {
		return Lang.tr(name);
	}

	public String getDescription() {
		return Lang.tr(description);
	}

	/** So hieß die Einstellung früher. Fehlt sie in der Konfiguration, gilt der Wert unter diesem Namen. */
	@SuppressWarnings("unchecked")
	public <S extends Setting<T>> S formerly(String name) {
		formerName = name;
		return (S) this;
	}

	/** null = hieß schon immer so */
	public String getFormerName() {
		return formerName;
	}

	public T get() {
		return value;
	}

	public void set(T value) {
		if (!value.equals(this.value)) {
			this.value = value;
			version++;
		}
	}

	/** Ändert sich mit jeder geänderten Einstellung. Damit merken Module, dass sie Berechnetes verwerfen müssen. */
	public static int version() {
		return version;
	}

	public T getDefault() {
		return defaultValue;
	}

	public boolean isDefault() {
		return value.equals(defaultValue);
	}

	public void reset() {
		set(defaultValue);
	}

	public boolean isVisible() {
		return visibility.getAsBoolean();
	}

	@SuppressWarnings("unchecked")
	public <S extends Setting<T>> S visibleWhen(BooleanSupplier supplier) {
		this.visibility = supplier;
		return (S) this;
	}

	public abstract JsonElement toJson();

	public abstract void fromJson(JsonElement element);
}
