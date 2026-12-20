package dev.phantom.client.modules.utility;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;

import dev.phantom.client.mixin.FishingHookAccessor;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Angelt automatisch: zieht ein, sobald etwas anbeißt, und wirft danach neu aus.
 */
public class AutoFish extends Module {
	public final NumberSetting reelDelay = add(
		new NumberSetting("Einzieh-Verzögerung", "Ticks nach dem Anbeißen bis zum Einziehen.", 3, 0, 20, 1));
	public final NumberSetting castDelay = add(
		new NumberSetting("Auswurf-Verzögerung", "Ticks nach dem Einziehen bis zum neuen Auswurf.", 15, 5, 60, 1));
	public final BoolSetting switchRod = add(
		new BoolSetting("Angel nehmen", "Wechselt automatisch zur Angel in der Hotbar.", true));

	private boolean hooked;
	private int timer;
	private LocalPlayer owner;
	/** Angel ist ausgeworfen, aber seit so vielen Ticks beißt nichts. */
	private int waited;
	private static final int MAX_WAIT = 20 * 90;

	public AutoFish() {
		super("AutoFish", "Angelt automatisch.", Category.UTILITY);
	}

	@Override
	protected void onEnable() {
		hooked = false;
		timer = 10;
	}

	private void useRod() {
		mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
		mc.player.swing(InteractionHand.MAIN_HAND);
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.gameMode == null || mc.screen != null) {
			return;
		}
		if (owner != mc.player) {
			// Frisch in der Welt: nicht im ersten Tick losangeln
			owner = mc.player;
			hooked = false;
			timer = 20;
		}
		if (!(mc.player.getMainHandItem().getItem() instanceof FishingRodItem)) {
			if (!switchRod.isOn()) {
				return;
			}
			for (int slot = 0; slot < 9; slot++) {
				if (mc.player.getInventory().getItem(slot).getItem() instanceof FishingRodItem) {
					mc.player.getInventory().setSelectedSlot(slot);
					timer = 5;
					break;
				}
			}
			return;
		}

		if (timer > 0) {
			timer--;
			return;
		}

		FishingHook hook = mc.player.fishing;
		if (hook == null) {
			// Neu auswerfen
			hooked = false;
			waited = 0;
			useRod();
			timer = castDelay.getInt();
			return;
		}

		if (hooked) {
			// Einziehen
			useRod();
			hooked = false;
			timer = castDelay.getInt();
			return;
		}

		if (++waited > MAX_WAIT) {
			hooked = true; // liegt wohl an Land oder hängt fest: neu auswerfen
		} else if (((FishingHookAccessor) hook).phantom$isBiting()) {
			hooked = true;
			timer = reelDelay.getInt();
		}
	}
}
