package dev.tryhide.client.modules.combat;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import dev.tryhide.client.mixin.MinecraftAccessor;
import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;

/**
 * Lädt und zündet Seelenanker automatisch, solange du mit gehaltenem Rechtsklick auf einen schaust.
 *
 * Ablauf:
 * 1. Ladung 0: zum Glowstone-Slot wechseln und den Anker aufladen
 * 2. Ladung über 0: zu einem Slot ohne Glowstone wechseln und rechtsklicken, dann explodiert der Anker
 * 3. Wenn der Anker weg ist: zurück zum vorherigen Slot
 *
 * Im Nether explodiert ein Anker nicht (dort setzt er den Spawn), deshalb ist das Modul dort aus. Glowstone in der
 * Nebenhand stört, weil Minecraft dann damit lädt statt zu zünden.
 */
public class FastAnchor extends Module {
	public final NumberSetting delay = add(new NumberSetting("Pause",
		"Ticks zwischen Aufladen und Zünden.", 1, 0, 10, 1));
	public final BoolSetting swapBack = add(new BoolSetting("Zurückwechseln",
		"Danach wieder den vorherigen Hotbar-Slot auswählen.", true));

	private int cooldown;
	private int originalSlot = -1;

	public FastAnchor() {
		super("FastAnchor", "Lädt Seelenanker mit Glowstone auf und zündet sie sofort.", Category.COMBAT);
	}

	@Override
	protected void onEnable() {
		cooldown = 0;
		originalSlot = -1;
	}

	@Override
	protected void onDisable() {
		restoreSlot();
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.gameMode == null) {
			originalSlot = -1;
			return;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}

		BlockHitResult anchor = lookedAtAnchor();
		boolean active = anchor != null && mc.screen == null && mc.options.keyUse.isDown()
			&& !mc.player.isShiftKeyDown() && !Level.NETHER.equals(mc.level.dimension());
		if (!active) {
			restoreSlot();
			return;
		}

		// Den normalen Rechtsklick kurz pausieren, damit nur dieses Modul den Anker benutzt.
		((MinecraftAccessor) mc).tryhide$setRightClickDelay(4);

		Inventory inv = mc.player.getInventory();
		BlockState state = mc.level.getBlockState(anchor.getBlockPos());
		int charge = state.getValue(RespawnAnchorBlock.CHARGE);
		int slot = charge == 0 ? findGlowstone(inv) : findDetonator(inv);
		if (slot < 0) {
			return;
		}

		if (originalSlot < 0) {
			originalSlot = inv.getSelectedSlot();
		}
		inv.setSelectedSlot(slot);
		mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, anchor);
		mc.player.swing(InteractionHand.MAIN_HAND);
		cooldown = delay.getInt();
	}

	private BlockHitResult lookedAtAnchor() {
		if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return null;
		}
		return mc.level.getBlockState(hit.getBlockPos()).is(Blocks.RESPAWN_ANCHOR) ? hit : null;
	}

	private void restoreSlot() {
		if (originalSlot >= 0 && swapBack.isOn() && inGame()) {
			mc.player.getInventory().setSelectedSlot(originalSlot);
		}
		originalSlot = -1;
	}

	private static int findGlowstone(Inventory inv) {
		int selected = inv.getSelectedSlot();
		if (inv.getItem(selected).is(Items.GLOWSTONE)) {
			return selected;
		}
		for (int slot = 0; slot < 9; slot++) {
			if (inv.getItem(slot).is(Items.GLOWSTONE)) {
				return slot;
			}
		}
		return -1;
	}

	/**
	 * Slot zum Zünden: am liebsten der aktuelle, dann ein leerer, dann ein Item, das kein Block ist (damit nichts
	 * versehentlich platziert wird). Hauptsache kein Glowstone.
	 */
	private static int findDetonator(Inventory inv) {
		int selected = inv.getSelectedSlot();
		if (isSafeDetonator(inv.getItem(selected))) {
			return selected;
		}
		for (int slot = 0; slot < 9; slot++) {
			if (inv.getItem(slot).isEmpty()) {
				return slot;
			}
		}
		for (int slot = 0; slot < 9; slot++) {
			if (isSafeDetonator(inv.getItem(slot))) {
				return slot;
			}
		}
		for (int slot = 0; slot < 9; slot++) {
			if (!inv.getItem(slot).is(Items.GLOWSTONE)) {
				return slot;
			}
		}
		return -1;
	}

	private static boolean isSafeDetonator(ItemStack stack) {
		return !stack.is(Items.GLOWSTONE) && !(stack.getItem() instanceof BlockItem);
	}
}
