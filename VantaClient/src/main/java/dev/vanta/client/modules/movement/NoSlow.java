package dev.vanta.client.modules.movement;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.BoolSetting;

/** Keine Verlangsamung beim Essen/Blocken und auf Seelensand/Honig. Logik in NoSlowMixin und EntityMixin. */
public class NoSlow extends Module {
	public final BoolSetting items = add(new BoolSetting("Items", "Beim Essen, Trinken, Bogen und Schild nicht langsamer.", true));
	public final BoolSetting blocks = add(new BoolSetting("Blöcke", "Seelensand und Honig bremsen nicht.", true));

	public NoSlow() {
		super("NoSlow", "Keine Verlangsamung beim Benutzen von Items und auf Seelensand oder Honig.", Category.MOVEMENT);
	}
}
