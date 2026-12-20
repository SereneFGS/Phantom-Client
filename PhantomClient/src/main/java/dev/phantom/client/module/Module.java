package dev.phantom.client.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import dev.phantom.client.hud.Notifications;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.Setting;
import dev.phantom.client.util.Lang;

public abstract class Module {
	protected static final Minecraft mc = Minecraft.getInstance();

	private final String name;
	private final String description;
	private final Category category;
	private final List<Setting<?>> settings = new ArrayList<>();

	/** volatile: BackTrack fragt den Zustand auch im Netzwerk-Thread ab. */
	private volatile boolean enabled;
	private int key = -1;
	/** Im ClickGUI per Stern markiert, erscheint dort im Panel "Favoriten". */
	private boolean favorite;

	protected Module(String name, String description, Category category) {
		this.name = name;
		this.description = description;
		this.category = category;
	}

	protected <S extends Setting<?>> S add(S setting) {
		settings.add(setting);
		return setting;
	}

	public void toggle() {
		setEnabled(!enabled);
	}

	public void setEnabled(boolean state) {
		if (state == enabled) {
			return;
		}
		enabled = state;
		ModuleRunner.changed();
		try {
			if (state) {
				onEnable();
			} else {
				onDisable();
			}
		} catch (Exception | LinkageError | StackOverflowError | AssertionError e) {
			ModuleRunner.failed(this, state ? "beim Einschalten" : "beim Ausschalten", e);
		}
		if (showsNotifications()) {
			Notifications.push(getTitle(), state);
		}
	}

	/** Setzt den Zustand ohne Hooks (für das Laden der Konfiguration). */
	public void setEnabledSilently(boolean state) {
		enabled = state;
		ModuleRunner.changed();
	}

	public boolean isEnabled() {
		return enabled;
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

	public Category getCategory() {
		return category;
	}

	public List<Setting<?>> getSettings() {
		return Collections.unmodifiableList(settings);
	}

	public int getKey() {
		return key;
	}

	public void setKey(int key) {
		this.key = key;
	}

	public boolean isFavorite() {
		return favorite;
	}

	public void setFavorite(boolean favorite) {
		this.favorite = favorite;
	}

	/** Übernimmt Werte aus einer älteren Version. Wird beim Laden nach den normalen Einstellungen aufgerufen. */
	public void migrate(JsonObject settings) {
	}

	/** Modul ist nur aktiv, solange die Taste gehalten wird. */
	public boolean isHoldKey() {
		return false;
	}

	/** Ob der Aktiv-Zustand in der Konfiguration gespeichert wird. */
	public boolean savesState() {
		return true;
	}

	public boolean showsInArrayList() {
		return category != Category.HUD && category != Category.CLIENT;
	}

	protected boolean showsNotifications() {
		return category != Category.HUD && category != Category.CLIENT;
	}

	protected boolean inGame() {
		return mc.player != null && mc.level != null;
	}

	protected void onEnable() {
	}

	protected void onDisable() {
	}

	/**
	 * Am Anfang eines Ticks, genau dort, wo Minecraft auch echte Mausklicks verarbeitet. Nur ohne offenes Menü.
	 * Hier wird geklickt und geschlagen, damit es zur Blickrichtung passt, die der Server schon kennt.
	 */
	public void onInteract() {
	}

	public void onTick() {
	}

	public void onRender3D(Render3D render) {
	}

	public void onRender2D(GuiGraphicsExtractor graphics, float partialTicks) {
	}
}
