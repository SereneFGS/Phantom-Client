package dev.phantom.client.modules.player;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Eater;
import dev.phantom.client.util.Hotbar;

/**
 * Isst automatisch einen Goldapfel, wenn dein Leben niedrig ist.
 *
 * Wie AutoEat: Slot wählen und die Rechtsklick-Taste halten, bis der Apfel gegessen ist (das macht {@link Eater}).
 */
public class AutoGapple extends Module {
	public final NumberSetting health = add(new NumberSetting("Leben unter",
		"Bei weniger Leben wird ein Goldapfel gegessen (20 = 10 Herzen).", 12, 1, 20, 1));
	public final BoolSetting enchanted = add(new BoolSetting("Verzauberte benutzen",
		"Auch verzauberte Goldäpfel essen. Aus = die teuren werden geschont.", false));

	private final Eater eater = new Eater();

	public AutoGapple() {
		super("AutoGapple", "Isst automatisch Goldäpfel, wenn dein Leben niedrig ist.", Category.PLAYER);
	}

	@Override
	protected void onDisable() {
		eater.stop();
	}

	@Override
	public void onTick() {
		if (!inGame() || !mc.player.isAlive() || mc.screen != null) {
			eater.stop();
			return;
		}
		if (eater.isEating()) {
			eater.tick();
			return;
		}
		if (mc.player.getHealth() >= health.get()) {
			return;
		}
		int slot = Hotbar.find(stack -> Hotbar.isGapple(stack, enchanted.isOn()));
		if (slot >= 0) {
			eater.start(slot);
		}
	}
}
