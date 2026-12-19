package dev.phantom.client.modules.player;

import net.minecraft.world.item.Items;

import dev.phantom.client.module.ActionModule;
import dev.phantom.client.module.Category;
import dev.phantom.client.util.Chat;
import dev.phantom.client.util.Hotbar;

/**
 * Wirft per Tastendruck eine Enderperle dorthin, wo du hinschaust, egal welcher Slot gerade gewählt ist.
 * Kurz auf die Perle wechseln, werfen, zurückwechseln. Leg dir dafür im ClickGUI eine Taste fest.
 */
public class AutoPearl extends ActionModule {
	public AutoPearl() {
		super("AutoPearl", "Wirft per Taste eine Enderperle, egal welcher Slot gewählt ist.", Category.PLAYER);
	}

	@Override
	protected void run() {
		int slot = Hotbar.find(stack -> stack.is(Items.ENDER_PEARL));
		if (slot < 0) {
			Chat.info("AutoPearl: keine Enderperle in der Hotbar.");
			return;
		}
		Hotbar.useFromSlot(slot, null);
	}
}
