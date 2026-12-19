package dev.phantom.client.modules.player;

import dev.phantom.client.module.ActionModule;
import dev.phantom.client.module.Category;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.util.Chat;
import dev.phantom.client.util.Hotbar;

/**
 * Wirft per Tastendruck einen Trank vor deine Füße (wie AutoPot, aber nur wenn du die Taste drückst).
 * Leg dir dafür im ClickGUI eine Taste fest.
 */
public class ThrowPot extends ActionModule {
	public final ModeSetting mode = add(new ModeSetting("Trank", "Welche Tränke geworfen werden.", "Heilung",
		"Heilung", "Alle Wurftränke"));

	public ThrowPot() {
		super("ThrowPot", "Wirft per Taste einen Trank vor deine Füße.", Category.PLAYER);
	}

	@Override
	protected void run() {
		int slot = mode.is("Heilung") ? Hotbar.find(Hotbar::isHealingSplash) : Hotbar.find(Hotbar::isSplashPotion);
		if (slot < 0) {
			Chat.info("ThrowPot: kein passender Wurftrank in der Hotbar.");
			return;
		}
		Hotbar.useFromSlot(slot, 90f);
	}
}
