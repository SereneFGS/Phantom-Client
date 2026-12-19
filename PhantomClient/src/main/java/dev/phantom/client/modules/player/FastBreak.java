package dev.phantom.client.modules.player;

import dev.phantom.client.mixin.MultiPlayerGameModeAccessor;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;

/** Keine Pause zwischen dem Abbauen von zwei Blöcken. */
public class FastBreak extends Module {
	public FastBreak() {
		super("FastBreak", "Entfernt die kurze Pause zwischen dem Abbauen von zwei Blöcken.", Category.PLAYER);
	}

	@Override
	public void onTick() {
		if (inGame() && mc.gameMode != null) {
			((MultiPlayerGameModeAccessor) mc.gameMode).phantom$setDestroyDelay(0);
		}
	}
}
