package dev.vanta.client.modules.player;

import dev.vanta.client.mixin.MultiPlayerGameModeAccessor;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;

/** Keine Pause zwischen dem Abbauen von zwei Blöcken. */
public class FastBreak extends Module {
	public FastBreak() {
		super("FastBreak", "Entfernt die kurze Pause zwischen dem Abbauen von zwei Blöcken.", Category.PLAYER);
	}

	@Override
	public void onTick() {
		if (inGame() && mc.gameMode != null) {
			((MultiPlayerGameModeAccessor) mc.gameMode).vanta$setDestroyDelay(0);
		}
	}
}
