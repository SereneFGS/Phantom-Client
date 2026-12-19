package dev.phantom.client.modules.combat;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.NumberSetting;

/**
 * Vergrößert deine Reichweite.
 *
 * Minecraft fragt für das Fadenkreuz {@code Player.entityInteractionRange()} (Schläge, normal 3 Blöcke) und
 * {@code Player.blockInteractionRange()} (Abbauen/Bauen, normal 4,5 Blöcke) ab. {@code PlayerMixin} hängt sich an
 * beide Methoden und addiert die Werte von hier, aber nur für deinen eigenen Spieler.
 *
 * Der Server prüft die Reichweite selbst noch einmal. Zu große Werte werden dort ignoriert oder erkannt.
 */
public class Reach extends Module {
	public final NumberSetting entityExtra = add(new NumberSetting("Wesen",
		"Zusätzliche Reichweite für Schläge (normal 3 Blöcke).", 0.5, 0, 3, 0.1).suffix(" Bl."));
	public final NumberSetting blockExtra = add(new NumberSetting("Blöcke",
		"Zusätzliche Reichweite zum Abbauen und Bauen (normal 4,5 Blöcke).", 0, 0, 3, 0.1).suffix(" Bl."));

	public Reach() {
		super("Reach", "Vergrößert deine Reichweite für Schläge und Blöcke.", Category.COMBAT);
	}

	@Override
	public String getSuffix() {
		return "+" + entityExtra.getDisplay();
	}
}
