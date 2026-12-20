package dev.phantom.client.modules.player;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Hotbar;

/**
 * Wirft automatisch einen Heiltrank vor deine Füße, wenn dein Leben niedrig ist.
 *
 * Ablauf: Wurftrank der Heilung in der Hotbar suchen, kurz senkrecht nach unten schauen (Pitch 90), werfen und
 * sofort wieder zurückschauen. Minecraft schickt die Blickrichtung im Benutzen-Paket mit, deshalb landet der Trank
 * genau unter dir, ohne dass deine Kamera sichtbar wackelt.
 */
public class AutoPot extends Module {
	public final NumberSetting health = add(new NumberSetting("Leben unter",
		"Bei weniger Leben wird ein Heiltrank geworfen (20 = 10 Herzen).", 12, 1, 20, 1));
	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"Ticks zwischen zwei Tränken. Der Trank braucht kurz, bis er unten ankommt.", 10, 2, 40, 1));

	private int cooldown;

	public AutoPot() {
		super("AutoPot", "Wirft automatisch Heiltränke, wenn dein Leben niedrig ist.", Category.PLAYER);
	}

	@Override
	public void onTick() {
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		if (!inGame() || !mc.player.isAlive() || mc.screen != null || mc.gameMode == null || mc.player.getHealth() >= health.get()) {
			return;
		}
		int slot = Hotbar.find(Hotbar::isHealingSplash);
		if (slot < 0) {
			return;
		}
		Hotbar.useFromSlot(slot, 90f);
		cooldown = delay.getInt();
	}
}
