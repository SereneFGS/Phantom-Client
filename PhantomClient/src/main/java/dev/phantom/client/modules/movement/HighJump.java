package dev.phantom.client.modules.movement;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Höher springen. Minecraft kennt nur die Anfangsgeschwindigkeit eines Sprungs, die Höhe ergibt sich daraus. Hier wird
 * deshalb zur eingestellten Höhe die passende Geschwindigkeit gesucht. Eingesetzt wird sie im LivingEntityMixin.
 */
public class HighJump extends Module {
	public final NumberSetting height = add(
		new NumberSetting("Sprunghöhe", "So hoch springst du. Normal sind etwa 1,25 Blöcke.", 2.5, 1.3, 10, 0.1)
			.suffix(" Bl."));
	public final BoolSetting normalWhenSneaking = add(
		new BoolSetting("Schleichen = normal", "Beim Schleichen normal hoch springen.", true));

	private double solvedHeight = -1;
	private float solvedSpeed;

	public HighJump() {
		super("HighJump", "Höher springen. Gegen Fallschaden hilft NoFall.", Category.MOVEMENT);
	}

	@Override
	public String getSuffix() {
		return height.getDisplay();
	}

	/** Für den Mixin: Absprung-Geschwindigkeit. Sprungkraft-Tränke wirken weiter, wenn sie stärker sind. */
	public float jumpPower(float original) {
		if (!isEnabled() || mc.player == null || normalWhenSneaking.isOn() && mc.player.isShiftKeyDown()) {
			return original;
		}
		if (solvedHeight != height.get()) {
			solvedHeight = height.get();
			solvedSpeed = speedFor(solvedHeight);
		}
		return Math.max(original, solvedSpeed);
	}

	private static float speedFor(double wanted) {
		double low = 0;
		double high = 5;
		for (int i = 0; i < 30; i++) {
			double middle = (low + high) / 2;
			if (heightOf(middle) < wanted) {
				low = middle;
			} else {
				high = middle;
			}
		}
		return (float) high;
	}

	/** Minecrafts Sprung: pro Tick 0,08 langsamer, dann 2 % Luftwiderstand. */
	private static double heightOf(double speed) {
		double y = 0;
		while (speed > 0) {
			y += speed;
			speed = (speed - 0.08) * 0.98;
		}
		return y;
	}
}
