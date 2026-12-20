package dev.phantom.client.modules.player;

import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Hotbar;

/**
 * Isst automatisch Suppe, wenn dein Leben niedrig ist (für Soup-PvP-Server).
 *
 * Auf Soup-Servern heilt eine Pilzsuppe sofort beim Rechtsklick. Das Modul wechselt kurz auf die Suppe, klickt und
 * wechselt zurück. Leere Schüsseln werden auf Wunsch weggeworfen (Inventar-Klick THROW), damit Refill wieder Platz
 * für neue Suppen hat. Auf normalen Servern muss Suppe gegessen werden, dort nimm lieber AutoEat.
 */
public class AutoSoup extends Module {
	public final NumberSetting health = add(new NumberSetting("Leben unter",
		"Bei weniger Leben wird Suppe benutzt (20 = 10 Herzen).", 14, 1, 20, 1));
	public final NumberSetting delay = add(new NumberSetting("Verzögerung", "Ticks zwischen zwei Suppen.", 2, 0, 20, 1));
	public final BoolSetting dropBowls = add(new BoolSetting("Schüsseln wegwerfen",
		"Leere Schüsseln aus der Hotbar fallen lassen.", true));

	private int cooldown;

	public AutoSoup() {
		super("AutoSoup", "Benutzt automatisch Suppe, wenn dein Leben niedrig ist.", Category.PLAYER);
	}

	@Override
	public void onTick() {
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		if (!inGame() || !mc.player.isAlive() || mc.screen != null || mc.gameMode == null) {
			return;
		}

		if (dropBowls.isOn()) {
			int bowl = Hotbar.find(stack -> stack.is(Items.BOWL));
			if (bowl >= 0 && mc.player.containerMenu == mc.player.inventoryMenu) {
				mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, Hotbar.menuSlot(bowl), 1,
					ContainerInput.THROW, mc.player);
				cooldown = 1;
				return;
			}
		}

		if (mc.player.getHealth() >= health.get()) {
			return;
		}
		int soup = Hotbar.find(Hotbar::isSoup);
		if (soup < 0) {
			return;
		}
		Hotbar.useFromSlot(soup, null);
		cooldown = delay.getInt();
	}
}
