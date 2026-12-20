package dev.phantom.client.modules.player;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Eater;
import dev.phantom.client.util.Hotbar;

/**
 * Heilt dich automatisch mit dem, was gerade in der Hotbar liegt.
 *
 * Reihenfolge: Suppe (sofort, auf Soup-Servern), dann Heiltrank (vor die Füße werfen), dann Goldapfel (essen).
 * Das ist AutoSoup, AutoPot und AutoGapple in einem Modul.
 */
public class AutoHeal extends Module {
	public final NumberSetting health = add(new NumberSetting("Leben unter",
		"Bei weniger Leben wird geheilt (20 = 10 Herzen).", 12, 1, 20, 1));
	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"Ticks zwischen zwei Heilungen.", 6, 1, 40, 1));
	public final BoolSetting soups = add(new BoolSetting("Suppen", "Suppen benutzen.", true));
	public final BoolSetting potions = add(new BoolSetting("Tränke", "Heiltränke werfen.", true));
	public final BoolSetting gapples = add(new BoolSetting("Goldäpfel", "Goldäpfel essen (keine verzauberten).", true));

	private final Eater eater = new Eater();
	private int cooldown;

	public AutoHeal() {
		super("AutoHeal", "Heilt dich automatisch mit Suppe, Heiltrank oder Goldapfel.", Category.PLAYER);
	}

	@Override
	protected void onDisable() {
		eater.stop();
	}

	@Override
	public void onTick() {
		if (!inGame() || !mc.player.isAlive() || mc.screen != null || mc.gameMode == null) {
			eater.stop();
			return;
		}
		if (eater.isEating()) {
			eater.tick();
			return;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		if (mc.player.getHealth() >= health.get()) {
			return;
		}

		int slot;
		if (soups.isOn() && (slot = Hotbar.find(Hotbar::isSoup)) >= 0) {
			Hotbar.useFromSlot(slot, null);
		} else if (potions.isOn() && (slot = Hotbar.find(Hotbar::isHealingSplash)) >= 0) {
			Hotbar.useFromSlot(slot, 90f);
		} else if (gapples.isOn() && (slot = Hotbar.find(stack -> Hotbar.isGapple(stack, false))) >= 0) {
			eater.start(slot);
		} else {
			return;
		}
		cooldown = delay.getInt();
	}
}
