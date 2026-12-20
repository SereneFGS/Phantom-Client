package dev.phantom.client.modules.player;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Gear;
import dev.phantom.client.util.InventoryMoves;
import dev.phantom.client.util.SlotSwap;

public class AutoTool extends Module {
	public final BoolSetting switchBack = add(
		new BoolSetting("Zurückwechseln", "Nach dem Abbauen zurück zum vorherigen Slot.", true));
	public final NumberSetting protect = add(new NumberSetting("Schutz",
		"Werkzeuge mit so wenig Resthaltbarkeit nicht mehr nehmen (0 = aus).", 5, 0, 100, 1));

	public final BoolSetting fromInventory = add(new BoolSetting("Aus Inventar holen",
		"Liegt ein besseres Werkzeug im restlichen Inventar, es in die Hotbar holen.", false));
	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"So viele Ticks abbauen, bevor gewechselt wird.", 0, 0, 20, 1));

	private int miningTicks;
	private final SlotSwap slots = new SlotSwap();

	public AutoTool() {
		super("AutoTool", "Nimmt beim Abbauen automatisch das beste Werkzeug, Effizienz zählt mit.", Category.PLAYER);
	}

	@Override
	protected void onDisable() {
		slots.release(switchBack.isOn());
	}

	private boolean tooDamaged(ItemStack stack) {
		if (!stack.isDamageableItem() || protect.getInt() <= 0) {
			return false;
		}
		return stack.getMaxDamage() - stack.getDamageValue() <= protect.getInt();
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.gameMode == null || mc.player.getAbilities().instabuild) {
			return;
		}
		Inventory inv = mc.player.getInventory();
		boolean mining = mc.gameMode.isDestroying() && mc.hitResult instanceof BlockHitResult hit
			&& hit.getType() == HitResult.Type.BLOCK;

		if (!mining) {
			miningTicks = 0;
			if (slots.isActive() && !mc.options.keyAttack.isDown()) {
				slots.release(switchBack.isOn());
			}
			return;
		}

		if (miningTicks++ < delay.getInt()) {
			return;
		}
		BlockPos pos = ((BlockHitResult) mc.hitResult).getBlockPos();
		BlockState state = mc.level.getBlockState(pos);

		int current = inv.getSelectedSlot();
		ItemStack held = inv.getItem(current);
		float bestSpeed = tooDamaged(held) ? 0f : Gear.miningSpeed(held, state);
		int bestSlot = -1;
		for (int slot = 0; slot < (fromInventory.isOn() ? 36 : 9); slot++) {
			if (slot == current) {
				continue;
			}
			ItemStack stack = inv.getItem(slot);
			if (stack.isEmpty() || tooDamaged(stack)) {
				continue;
			}
			float speed = Gear.miningSpeed(stack, state);
			if (speed > bestSpeed + 0.01f) {
				bestSpeed = speed;
				bestSlot = slot;
			}
		}
		if (bestSlot > 8) {
			bestSlot = InventoryMoves.toHotbar(bestSlot);
		}
		if (bestSlot != -1) {
			slots.select(bestSlot, false);
		}
	}
}
