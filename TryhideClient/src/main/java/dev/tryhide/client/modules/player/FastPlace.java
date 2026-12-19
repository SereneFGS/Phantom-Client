package dev.tryhide.client.modules.player;

import dev.tryhide.client.mixin.MinecraftAccessor;
import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;

public class FastPlace extends Module {
	public FastPlace() {
		super("FastPlace", "Setzt Blöcke ohne Verzögerung, solange Rechtsklick gehalten wird.", Category.PLAYER);
	}

	@Override
	public void onTick() {
		if (inGame()) {
			((MinecraftAccessor) mc).tryhide$setRightClickDelay(0);
		}
	}
}
