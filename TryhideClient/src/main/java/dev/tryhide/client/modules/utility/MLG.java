package dev.tryhide.client.modules.utility;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;

/** Wassereimer-MLG: setzt kurz vor dem Aufprall Wasser unter dich und nimmt es danach wieder auf. */
public class MLG extends Module {
	public final NumberSetting minFall = add(new NumberSetting("Ab Fallhöhe", "Erst ab dieser Fallhöhe auslösen.", 5, 3, 30, 1).suffix("m"));
	public final BoolSetting pickup = add(new BoolSetting("Wieder aufnehmen", "Wasser nach der Landung wieder einsammeln.", true));

	private int placedTicks = -1;
	private int previousSlot = -1;
	private float previousPitch;

	public MLG() {
		super("MLG", "Setzt kurz vor dem Aufprall automatisch einen Wassereimer (muss in der Hotbar sein).",
			Category.UTILITY);
	}

	@Override
	protected void onDisable() {
		if (placedTicks >= 0 && inGame()) {
			restore();
		}
		placedTicks = -1;
	}

	private void restore() {
		LocalPlayer p = mc.player;
		if (previousSlot >= 0) {
			p.getInventory().setSelectedSlot(previousSlot);
		}
		p.setXRot(previousPitch);
		placedTicks = -1;
		previousSlot = -1;
	}

	/** Abstand der Füße zum nächsten festen Block darunter, oder -1. */
	private double groundDistance(LocalPlayer p, int maxBlocks) {
		int x = (int) Math.floor(p.getX());
		int z = (int) Math.floor(p.getZ());
		int startY = (int) Math.floor(p.getY() - 0.01);
		for (int i = 0; i <= maxBlocks; i++) {
			BlockPos pos = new BlockPos(x, startY - i, z);
			BlockState state = mc.level.getBlockState(pos);
			if (!state.getCollisionShape(mc.level, pos).isEmpty()) {
				return p.getY() - (pos.getY() + 1);
			}
		}
		return -1;
	}

	private static int findHotbar(Inventory inv, net.minecraft.world.item.Item item) {
		for (int i = 0; i < 9; i++) {
			if (inv.getItem(i).is(item)) {
				return i;
			}
		}
		return -1;
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.gameMode == null) {
			return;
		}
		LocalPlayer p = mc.player;
		if (placedTicks >= 0) {
			placedTicks++;
			if (placedTicks >= 3 && (p.onGround() || p.isInWater())) {
				if (pickup.isOn() && p.getMainHandItem().is(Items.BUCKET)) {
					p.setXRot(90f);
					mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
				}
				restore();
			} else if (placedTicks > 40) {
				restore();
			}
			return;
		}
		if (p.onGround() || p.isInWater() || p.isInLava() || p.isFallFlying() || p.getAbilities().flying
			|| p.isCreative() || p.fallDistance < minFall.get() || p.getDeltaMovement().y > -0.4) {
			return;
		}
		double dist = groundDistance(p, 6);
		if (dist < 0 || dist > 2.8) {
			return;
		}
		Inventory inv = p.getInventory();
		int slot = findHotbar(inv, Items.WATER_BUCKET);
		if (slot < 0) {
			return;
		}
		previousSlot = inv.getSelectedSlot();
		previousPitch = p.getXRot();
		inv.setSelectedSlot(slot);
		p.setXRot(90f);
		mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
		placedTicks = 0;
	}
}
