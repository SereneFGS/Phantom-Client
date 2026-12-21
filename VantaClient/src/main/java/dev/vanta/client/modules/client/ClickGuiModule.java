package dev.vanta.client.modules.client;

import org.lwjgl.glfw.GLFW;

import dev.vanta.client.VantaClient;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ColorSetting;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.Lang;

public class ClickGuiModule extends Module {
	public final ModeSetting language = add(new ModeSetting("Sprache", "Sprache des Clients / language of the client.", "Deutsch",
		"Deutsch", "English") {
		@Override
		public void set(String value) {
			super.set(value);
			Lang.setEnglish(value.equals("English"));
		}
	});
	public final ModeSetting preset = add(new ModeSetting("Farbschema", "Fertige Farben oder eigene Farben.", "Vanta",
		"Vanta", "Lila", "Ozean", "Smaragd", "Feuer", "Gold", "Rosa", "Eigene"));
	public final ColorSetting accent = add(new ColorSetting("Akzentfarbe", "Hauptfarbe des Clients.", 0xFF000000 | Theme.GRADIENT_FROM))
		.visibleWhen(() -> preset.is("Eigene"));
	public final ColorSetting accentSecondary = add(
		new ColorSetting("Zweitfarbe", "Zweite Farbe für Verläufe im Logo und ArrayList.", 0xFF000000 | Theme.GRADIENT_TO))
		.visibleWhen(() -> preset.is("Eigene"));
	public final BoolSetting rainbow = add(new BoolSetting("Regenbogen", "Akzentfarbe läuft durch alle Farben.", false));
	public final NumberSetting rainbowSpeed = add(
		new NumberSetting("Regenbogen-Tempo", "Wie schnell sich die Farbe ändert.", 1.0, 0.1, 5.0, 0.1))
		.visibleWhen(rainbow::isOn);
	public final ModeSetting size = add(new ModeSetting("Menü-Größe",
		"Größe dieses Menüs, unabhängig von der GUI-Größe in Minecraft. Wirkt beim nächsten Öffnen.", "Automatisch",
		"Automatisch", "Klein", "Mittel", "Groß", "Sehr groß"));
	public final ModeSetting font = add(new ModeSetting("Schrift",
		"Schrift in Menüs und HUD. Offene Menüs ändern sich beim nächsten Öffnen.", "Modern", "Modern", "Minecraft"));
	public final BoolSetting smoke = add(new BoolSetting("Rauch",
		"Langsam ziehender Rauch in Hauptmenü, Ladebildschirm und Menüs. Im FPS-Modus ist er immer aus.", true));
	public final BoolSetting dim = add(new BoolSetting("Abdunkeln", "Dunkelt das Spiel hinter dem GUI ab.", true));
	public final BoolSetting blur = add(new BoolSetting("Unschärfe",
		"Macht das Spiel hinter den Menüs unscharf. Wie stark, steht in den Minecraft-Optionen unter Barrierefreiheit.", true));
	public final NumberSetting panelRows = add(new NumberSetting("Panel-Höhe",
		"So viele Module zeigt ein Panel auf einmal. Den Rest erreichst du mit dem Mausrad.", 8, 4, 30, 1));
	public final BoolSetting singlePanel = add(new BoolSetting("Nur ein Panel offen",
		"Klappst du ein Panel per Rechtsklick auf, klappen die anderen zu.", true));
	public final BoolSetting descriptions = add(
		new BoolSetting("Beschreibungen", "Zeigt beim Drüberfahren, was ein Modul oder eine Einstellung macht.", true));

	public ClickGuiModule() {
		super("ClickGUI", "Öffnet dieses Menü. Taste im Menü per Mittelklick ändern.", Category.CLIENT);
		setKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
	}

	@Override
	public void toggle() {
		VantaClient.requestOpenGui();
	}

	@Override
	public void setEnabled(boolean state) {
		if (state) {
			VantaClient.requestOpenGui();
		}
	}

	/** Feste Skalierung des Menüs oder 0 für automatisch. */
	public int fixedScale() {
		return size.getModes().indexOf(size.get());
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
			case "Lila" -> 0x8B5CFF;
			default -> Theme.GRADIENT_FROM;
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
			case "Lila" -> 0x38BDF8;
			default -> Theme.GRADIENT_TO;
		};
	}

	@Override
	public boolean savesState() {
		return false;
	}
}
