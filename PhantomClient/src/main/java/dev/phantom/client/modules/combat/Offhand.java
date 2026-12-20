package dev.phantom.client.modules.combat;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.InventoryMoves;

/**
 * Hält ein bestimmtes Item in der Nebenhand und legt es aus dem ganzen Inventar nach. Bei wenig Leben kommt stattdessen
 * ein Totem hinein. Will AutoTotem gerade ein Totem dort haben, hat es Vorrang.
 */
public class Offhand extends Module {
	/** So lange auf den Server warten, bevor wieder getauscht wird. */
	private static final int MIN_PAUSE = 2;

	public final ModeSetting item = add(new ModeSetting("Item", "Was in der Nebenhand liegen soll.", "Goldapfel", "Totem",
		"Goldapfel", "Verzauberter Goldapfel", "Endkristall"));
	public final NumberSetting totemBelow = add(new NumberSetting("Totem unter",
		"Bei weniger Herzen kommt ein Totem in die Nebenhand (0 = nie).", 4, 0, 10, 0.5).suffix(" Herzen"))
		.visibleWhen(() -> !item.is("Totem"));
	public final BoolSetting fallback = add(new BoolSetting("Totem als Ersatz",
		"Hast du das gewählte Item nicht, ein Totem nehmen.", true))
		.visibleWhen(() -> !item.is("Totem"));
	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"Ticks warten, bevor getauscht wird (20 = 1 Sekunde).", 0, 0, 20, 1));

	private int waited;
	private int pause;

	public Offhand() {
		super("Offhand", "Hält Totem, Goldapfel oder Kristall in der Nebenhand, aus dem ganzen Inventar.",
			Category.COMBAT);
	}

	@Override
	protected void onEnable() {
		waited = 0;
		pause = 0;
	}

	private Item chosen() {
		return switch (item.get()) {
			case "Goldapfel" -> Items.GOLDEN_APPLE;
			case "Verzauberter Goldapfel" -> Items.ENCHANTED_GOLDEN_APPLE;
			case "Endkristall" -> Items.END_CRYSTAL;
			default -> Items.TOTEM_OF_UNDYING;
		};
	}

	/** Wie viele davon noch da sind, Nebenhand eingeschlossen. */
	@Override
	public String getSuffix() {
		return inGame() ? Integer.toString(count(chosen())) : null;
	}

	private int count(Item wanted) {
		Inventory inv = mc.player.getInventory();
		int count = mc.player.getOffhandItem().is(wanted) ? mc.player.getOffhandItem().getCount() : 0;
		for (int slot = 0; slot < 36; slot++) {
			ItemStack stack = inv.getItem(slot);
			count += stack.is(wanted) ? stack.getCount() : 0;
		}
		return count;
	}

	@Override
	public void onTick() {
		if (pause > 0) {
			pause--;
			return;
		}
		if (!inGame() || !mc.player.isAlive() || !InventoryMoves.isPossible() || Modules.AUTO_TOTEM.wantsTotem()) {
			waited = 0;
			return;
		}
		boolean danger = mc.player.getHealth() + mc.player.getAbsorptionAmount() < totemBelow.get() * 2;
		Item wanted = danger && count(Items.TOTEM_OF_UNDYING) > 0 ? Items.TOTEM_OF_UNDYING : chosen();
		if (count(wanted) == 0 && fallback.isOn()) {
			wanted = Items.TOTEM_OF_UNDYING;
		}
		// Beim Essen aus der Nebenhand nicht stören, außer es wird gefährlich
		boolean using = mc.player.isUsingItem() && mc.player.getUsedItemHand() == InteractionHand.OFF_HAND;
		if (mc.player.getOffhandItem().is(wanted) || using && !danger) {
			waited = 0;
			return;
		}
		Item search = wanted;
		int slot = InventoryMoves.find(stack -> stack.is(search), false);
		if (slot < 0) {
			waited = 0;
			return;
		}
		if (waited++ < delay.getInt()) {
			return;
		}
		waited = 0;
		pause = MIN_PAUSE;
		InventoryMoves.swapWithOffhand(slot);
	}
}
