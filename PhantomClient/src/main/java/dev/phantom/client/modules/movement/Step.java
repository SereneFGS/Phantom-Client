package dev.phantom.client.modules.movement;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.NumberSetting;

public class Step extends Module {
	public final NumberSetting height = add(
		new NumberSetting("Höhe", "Wie viele Blöcke du ohne Springen hochläufst.", 1.0, 0.5, 5.0, 0.5));

	public Step() {
		super("Step", "Läuft Blöcke hoch, ohne zu springen.", Category.MOVEMENT);
	}

	@Override
	public String getSuffix() {
		return height.getDisplay();
	}

	/** Aus dem LivingEntity-Mixin: Stufenhöhe des eigenen Spielers. */
	public float adjustStepHeight(float original) {
		if (!isEnabled() || mc.player == null || mc.player.isShiftKeyDown()) {
			return original;
		}
		return Math.max(original, height.getFloat());
	}
}
