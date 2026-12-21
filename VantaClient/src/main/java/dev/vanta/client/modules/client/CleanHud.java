package dev.vanta.client.modules.client;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;

/** Aufgeräumter Bildschirm. Die ausgeblendeten Anzeigen behalten ihre Einstellungen und sind danach wieder da. */
public class CleanHud extends Module {
	public CleanHud() {
		super("Clean HUD", "Blendet ArrayList, Watermark, Meldungen und Chat-Nachrichten des Clients aus.", Category.CLIENT);
	}

	public static boolean active() {
		return Modules.CLEAN_HUD != null && Modules.CLEAN_HUD.isEnabled();
	}
}
