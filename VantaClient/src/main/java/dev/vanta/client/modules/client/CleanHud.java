package dev.vanta.client.modules.client;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.BoolSetting;

/** Aufgeräumter Bildschirm. Die ausgeblendeten Anzeigen behalten ihre Einstellungen und sind danach wieder da. */
public class CleanHud extends Module {
	public final BoolSetting allHud = add(new BoolSetting("Alle HUD-Elemente",
		"Auch alle anderen HUD-Elemente auf einmal ausblenden, nicht nur ArrayList und Watermark.", true));

	public CleanHud() {
		super("Clean HUD", "Blendet HUD-Elemente, Meldungen und Chat-Nachrichten des Clients aus.", Category.CLIENT);
	}

	public static boolean active() {
		return Modules.CLEAN_HUD != null && Modules.CLEAN_HUD.isEnabled();
	}

	/** Blendet Clean HUD gerade jedes HUD-Element aus? */
	public static boolean hidesAllHud() {
		return active() && Modules.CLEAN_HUD.allHud.isOn();
	}
}
