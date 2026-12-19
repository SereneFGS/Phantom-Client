package dev.phantom.client.modules.player;

import dev.phantom.client.mixin.MinecraftAccessor;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;

public class FastPlace extends Module {
	public FastPlace() {
		super("FastPlace", "Setzt Blöcke ohne Verzögerung, solange Rechtsklick gehalten wird.", Category.PLAYER);
	}

	@Override
	public void onTick() {
		if (inGame()) {
			((MinecraftAccessor) mc).phantom$setRightClickDelay(0);
		}
	}
}
