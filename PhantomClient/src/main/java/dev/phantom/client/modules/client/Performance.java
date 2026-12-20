package dev.phantom.client.modules.client;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.ModuleRunner;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/** Einstellungen rund um die Leistung. Das Modul ist immer an, ein Klick darauf schaltet den FPS-Modus um. */
public class Performance extends Module {
	public final BoolSetting fpsMode = add(new BoolSetting("FPS-Modus",
		"Schaltet Animationen, Blur, Schatten und aufwendige Effekte des Clients aus.", false));
	public final NumberSetting searchInterval = add(new NumberSetting("Suchen alle",
		"So oft ordnen StorageESP, SpawnerFinder, Block-Suche und Xray ihre Funde neu. Höher spart Leistung.", 10, 2, 60,
		1).suffix(" Ticks"));
	public final NumberSetting textInterval = add(new NumberSetting("Texte alle",
		"So oft ändern sich Zahlen im HUD und auf den Schildern. Höher spart Leistung.", 2, 1, 20, 1).suffix(" Ticks"));
	public final NumberSetting maxLabels = add(new NumberSetting("Max. Schilder",
		"Höchstens so viele Schilder pro Such-Modul, die nächsten zuerst.", 60, 10, 200, 10));
	public final BoolSetting showCosts = add(new BoolSetting("Modul-Zeiten anzeigen",
		"Zeigt links am Rand, welche Module gerade die meiste Zeit brauchen.", false));

	public Performance() {
		super("Leistung", "FPS-Modus und Einstellungen für mehr Leistung. Klick schaltet den FPS-Modus um.",
			Category.CLIENT);
	}

	/** Ist der FPS-Modus an? */
	public static boolean reduced() {
		return Modules.PERFORMANCE != null && Modules.PERFORMANCE.fpsMode.isOn();
	}

	public static int searchTicks() {
		return Modules.PERFORMANCE == null ? 10 : Modules.PERFORMANCE.searchInterval.getInt();
	}

	public static int textTicks() {
		return Modules.PERFORMANCE == null ? 2 : Modules.PERFORMANCE.textInterval.getInt();
	}

	public static int maxLabels() {
		int max = Modules.PERFORMANCE == null ? 60 : Modules.PERFORMANCE.maxLabels.getInt();
		return reduced() ? Math.min(25, max) : max;
	}

	public static void tick() {
		ModuleRunner.setMeasuring(Modules.PERFORMANCE != null && Modules.PERFORMANCE.showCosts.isOn());
	}

	/** Im ClickGUI leuchtet das Modul, solange der FPS-Modus an ist. */
	@Override
	public boolean isEnabled() {
		return fpsMode.isOn();
	}

	@Override
	public void setEnabled(boolean state) {
		fpsMode.set(state);
	}

	@Override
	public void setEnabledSilently(boolean state) {
		fpsMode.set(state);
	}

	@Override
	public boolean savesState() {
		return false;
	}
}
