package dev.phantom.client.modules.movement;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;

/** Du fällst nicht von Kanten, ohne schleichen zu müssen. Logik im PlayerMixin. */
public class SafeWalk extends Module {
	public SafeWalk() {
		super("SafeWalk", "Du fällst nicht mehr von Kanten, als würdest du schleichen.", Category.MOVEMENT);
	}
}
