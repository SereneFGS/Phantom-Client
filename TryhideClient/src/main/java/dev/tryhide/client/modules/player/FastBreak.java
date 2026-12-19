package dev.tryhide.client.modules.player;

import dev.tryhide.client.mixin.MultiPlayerGameModeAccessor;
import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;

/** Keine Pause zwischen dem Abbauen von zwei Blöcken. */
public class FastBreak extends Module {
	public FastBreak() {
		super("FastBreak", "Entfernt die kurze Pause zwischen dem Abbauen von zwei Blöcken.", Category.PLAYER);
	}

	@Override
	public void onTick() {
		if (inGame() && mc.gameMode != null) {
			((MultiPlayerGameModeAccessor) mc.gameMode).tryhide$setDestroyDelay(0);
		}
	}
}
