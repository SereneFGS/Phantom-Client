package dev.tryhide.client.modules.client;

import org.lwjgl.glfw.GLFW;

import dev.tryhide.client.TryhideClient;
import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.ColorSetting;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;

public class ClickGuiModule extends Module {
	public final ModeSetting preset = add(new ModeSetting("Farbschema", "Fertige Farben oder eigene Farben.", "Lila",
		"Lila", "Ozean", "Smaragd", "Feuer", "Gold", "Rosa", "Eigene"));
	public final ColorSetting accent = add(new ColorSetting("Akzentfarbe", "Hauptfarbe des Clients.", 0xFF8B5CFF))
		.visibleWhen(() -> preset.is("Eigene"));
	public final ColorSetting accentSecondary = add(
		new ColorSetting("Zweitfarbe", "Zweite Farbe für Verläufe im Logo und ArrayList.", 0xFF38BDF8))
		.visibleWhen(() -> preset.is("Eigene"));
	public final BoolSetting rainbow = add(new BoolSetting("Regenbogen", "Akzentfarbe läuft durch alle Farben.", false));
	public final NumberSetting rainbowSpeed = add(
		new NumberSetting("Regenbogen-Tempo", "Wie schnell sich die Farbe ändert.", 1.0, 0.1, 5.0, 0.1))
		.visibleWhen(rainbow::isOn);
	public final BoolSetting dim = add(new BoolSetting("Abdunkeln", "Dunkelt das Spiel hinter dem GUI ab.", true));
	public final NumberSetting panelRows = add(new NumberSetting("Panel-Höhe",
		"So viele Module zeigt ein Panel auf einmal. Den Rest erreichst du mit dem Mausrad.", 8, 4, 30, 1));
	public final BoolSetting singlePanel = add(new BoolSetting("Nur ein Panel offen",
		"Klappst du ein Panel per Rechtsklick auf, klappen die anderen zu.", true));
	public final BoolSetting descriptions = add(
		new BoolSetting("Beschreibungen", "Zeigt beim Drüberfahren eine Beschreibung des Moduls.", true));

	public ClickGuiModule() {
		super("ClickGUI", "Öffnet dieses Menü. Taste im Menü per Mittelklick ändern.", Category.CLIENT);
		setKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
	}

	@Override
	public void toggle() {
		TryhideClient.requestOpenGui();
	}

	@Override
	public void setEnabled(boolean state) {
		if (state) {
			TryhideClient.requestOpenGui();
		}
	}

	/** Hauptfarbe des gewählten Schemas (RGB). */
	public int primaryRgb() {
		return switch (preset.get()) {
			case "Ozean" -> 0x2E8BFF;
			case "Smaragd" -> 0x22D37A;
			case "Feuer" -> 0xFF4D2E;
			case "Gold" -> 0xFFB300;
			case "Rosa" -> 0xFF4FA3;
			case "Eigene" -> accent.getRgb();
			default -> 0x8B5CFF;
		};
	}

	/** Zweitfarbe des gewählten Schemas (RGB). */
	public int secondaryRgb() {
		return switch (preset.get()) {
			case "Ozean" -> 0x26E0D2;
			case "Smaragd" -> 0xB6F23A;
			case "Feuer" -> 0xFFC23D;
			case "Gold" -> 0xFF6A00;
			case "Rosa" -> 0xB07BFF;
			case "Eigene" -> accentSecondary.getRgb();
			default -> 0x38BDF8;
		};
	}

	@Override
	public boolean savesState() {
		return false;
	}
}
