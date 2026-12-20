package dev.phantom.client.modules.utility;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Hotbar;

/**
 * Wasser-MLG: Setzt kurz vor dem Aufprall einen Wassereimer unter dich und sammelt das Wasser danach wieder ein.
 *
 * Slot und Blick werden nur für den einen Klick gewechselt, deine Kamera bleibt also ruhig.
 */
public class MLG extends Module {
	/** So weit unter den Füßen reicht der Klick gerade noch (4,5 Blöcke ab Augenhöhe). */
	private static final double CLICK_REACH = 2.8;

	public final NumberSetting minFall = add(
		new NumberSetting("Ab Fallhöhe", "Erst ab dieser Fallhöhe auslösen.", 5, 3, 30, 1).suffix("m"));
	public final BoolSetting pickup = add(
		new BoolSetting("Wieder aufnehmen", "Wasser nach der Landung wieder einsammeln.", true));

	private LocalPlayer owner;
	private int placedSlot = -1;
	private int placedTicks;

	public MLG() {
		super("MLG", "Setzt kurz vor dem Aufprall automatisch einen Wassereimer (muss in der Hotbar sein).",
			Category.UTILITY);
	}

	@Override
	protected void onDisable() {
		placedSlot = -1;
	}

	/** Abstand der Füße zum nächsten Boden, auf dem du landen würdest, oder -1. */
	private double groundDistance(LocalPlayer player) {
		AABB body = player.getBoundingBox();
		for (double d = 0.1; d <= CLICK_REACH; d += 0.1) {
			if (!mc.level.noCollision(player, body.move(0, -d, 0))) {
				return d;
			}
			if (!mc.level.getFluidState(BlockPos.containing(player.getX(), player.getY() - d, player.getZ())).isEmpty()) {
				return -1; // dort ist schon Wasser
			}
		}
		return -1;
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.gameMode == null || !mc.player.isAlive()) {
			placedSlot = -1;
			return;
		}
		LocalPlayer player = mc.player;
		if (owner != player) {
			owner = player;
			placedSlot = -1;
		}
		if (placedSlot >= 0) {
			placedTicks++;
			if (placedTicks >= 3 && (player.onGround() || player.isInWater())) {
				if (pickup.isOn() && player.getInventory().getItem(placedSlot).is(Items.BUCKET)) {
					Hotbar.useFromSlot(placedSlot, 90f);
				}
				placedSlot = -1;
			} else if (placedTicks > 40) {
				placedSlot = -1;
			}
			return;
		}
		if (player.onGround() || player.isInWater() || player.isInLava() || player.isFallFlying()
			|| player.getAbilities().flying || player.isCreative() || player.fallDistance < minFall.get()
			|| player.getDeltaMovement().y > -0.4 || Level.NETHER.equals(mc.level.dimension())) {
			return; // im Nether verdampft das Wasser sofort
		}
		if (groundDistance(player) < 0) {
			return;
		}
		int slot = Hotbar.find(stack -> stack.is(Items.WATER_BUCKET));
		if (slot >= 0) {
			Hotbar.useFromSlot(slot, 90f);
			placedSlot = slot;
			placedTicks = 0;
		}
	}
}
