package dev.vanta.client.modules.utility;

import net.minecraft.client.gui.screens.DeathScreen;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.NumberSetting;

/** Spawnt nach dem Tod sofort neu. */
public class AutoRespawn extends Module {
	public final NumberSetting delay = add(new NumberSetting("Verzögerung", "Ticks bis zum Respawn.", 0, 0, 100, 5));

	private int ticks;

	public AutoRespawn() {
		super("AutoRespawn", "Spawnt nach dem Tod sofort neu.", Category.UTILITY);
	}

	@Override
	public void onTick() {
		if (!(mc.screen instanceof DeathScreen) || mc.player == null) {
			ticks = 0;
			return;
		}
		if (ticks++ < delay.getInt()) {
			return;
		}
		ticks = 0;
		mc.player.respawn();
		mc.setScreen(null);
	}
}
