package dev.phantom.client.modules.combat;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Gear;
import dev.phantom.client.util.InventoryMoves;
import dev.phantom.client.util.SlotSwap;
import dev.phantom.client.util.Smash;
import dev.phantom.client.util.UseRate;

/**
 * Schnelleres Kristall-PvP, solange du Rechtsklick hältst. Kristalle kommen von selbst in die Hand.
 *
 * - Schnell setzen: Die Rechtsklick-Wartezeit von Minecraft (normal 4 Ticks) wird durch die eigene Pause ersetzt.
 * - Sofort zerstören: Zielst du mit gehaltenem Rechtsklick auf einen Kristall, wird er sofort geschlagen.
 *   Zusammen entsteht eine Schleife: setzen, schlagen, setzen, schlagen …
 */
public class FastCrystal extends Module {
	public final BoolSetting fastPlace = add(new BoolSetting("Schnell setzen",
		"Kristalle ohne Wartezeit setzen, solange Rechtsklick gehalten wird.", true));
	public final BoolSetting autoBreak = add(new BoolSetting("Sofort zerstören",
		"Einen Kristall sofort schlagen, sobald du mit gehaltenem Rechtsklick auf ihn zielst.", true));
	public final NumberSetting breakDelay = add(new NumberSetting("Schlag-Pause",
		"Ticks Pause zwischen zwei Schlägen.", 0, 0, 10, 1));

	public final NumberSetting placeDelay = add(new NumberSetting("Setz-Pause",
		"Ticks Pause zwischen zwei gesetzten Kristallen.", 0, 0, 10, 1)).visibleWhen(fastPlace::isOn);
	public final BoolSetting autoSwitch = add(new BoolSetting("Automatisch wechseln",
		"Bei Rechtsklick auf Obsidian oder Grundgestein Kristalle in die Hand nehmen, wenn du gerade eine Waffe, ein "
			+ "Werkzeug, ein Totem oder nichts hältst.", true));
	public final BoolSetting fromInventory = add(new BoolSetting("Aus Inventar holen",
		"Kristalle auch aus dem restlichen Inventar in die Hotbar holen.", true)).visibleWhen(autoSwitch::isOn);

	private final SlotSwap slots = new SlotSwap();
	private final UseRate useRate = new UseRate();
	private int breakCooldown;

	public FastCrystal() {
		super("FastCrystal", "Setzt und zerstört Endkristalle ohne Wartezeit.", Category.COMBAT);
	}

	@Override
	protected void onEnable() {
		breakCooldown = 0;
	}

	@Override
	protected void onDisable() {
		slots.release(true);
	}

	/** Vor dem Rechtsklick von Minecraft, damit der schon den Kristall setzt. */
	@Override
	public void onInteract() {
		if (!inGame() || !mc.options.keyUse.isDown()) {
			slots.release(true);
			return;
		}
		ItemStack held = mc.player.getMainHandItem();
		ItemStack offhand = mc.player.getOffhandItem();
		boolean replaceable = held.isEmpty() || Gear.toolType(held) != null || Smash.isMace(held) || held.is(Items.TOTEM_OF_UNDYING);
		if (!autoSwitch.isOn() || !replaceable || offhand.is(Items.END_CRYSTAL) || offhand.is(Items.SHIELD)
			|| mc.player.isUsingItem() || !(mc.hitResult instanceof BlockHitResult hit)) {
			return;
		}
		BlockState state = mc.level.getBlockState(hit.getBlockPos());
		if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK)) {
			int slot = InventoryMoves.toHotbar(stack -> stack.is(Items.END_CRYSTAL), fromInventory.isOn());
			if (slot >= 0) {
				slots.select(slot, false);
			}
		}
	}

	@Override
	public void onTick() {
		if (breakCooldown > 0) {
			breakCooldown--;
		}
		if (!inGame() || mc.screen != null || mc.gameMode == null) {
			return;
		}
		if (!mc.player.getMainHandItem().is(Items.END_CRYSTAL)) {
			return;
		}

		if (fastPlace.isOn()) {
			useRate.tick(placeDelay.getInt());
		}

		if (!autoBreak.isOn() || breakCooldown > 0 || !mc.options.keyUse.isDown()) {
			return;
		}
		if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getType() == EntityType.END_CRYSTAL) {
			mc.gameMode.attack(mc.player, hit.getEntity());
			mc.player.swing(InteractionHand.MAIN_HAND);
			breakCooldown = breakDelay.getInt();
		}
	}
}
