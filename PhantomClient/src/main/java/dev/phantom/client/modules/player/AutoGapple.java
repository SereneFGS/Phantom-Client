package dev.phantom.client.modules.player;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Eater;
import dev.phantom.client.util.Hotbar;
import dev.phantom.client.util.InventoryMoves;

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

	public final BoolSetting fromInventory = add(new BoolSetting("Aus Inventar holen",
		"Ist in der Hotbar keiner, einen Goldapfel aus dem restlichen Inventar holen.", true));
	public final BoolSetting waitAbsorption = add(new BoolSetting("Absorption abwarten",
		"Erst wieder essen, wenn die gelben Herzen vom letzten Apfel weg sind.", false));
	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"Ticks warten, bevor gegessen wird (20 = 1 Sekunde).", 0, 0, 40, 1));

	private int waited;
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
		if (mc.player.getHealth() >= health.get() || waitAbsorption.isOn() && mc.player.getAbsorptionAmount() > 0) {
			waited = 0;
			return;
		}
		if (Eater.isBusy() || waited++ < delay.getInt()) {
			return;
		}
		int slot = InventoryMoves.toHotbar(stack -> Hotbar.isGapple(stack, enchanted.isOn()), fromInventory.isOn());
		if (slot >= 0) {
			eater.start(slot);
		}
	}
}
