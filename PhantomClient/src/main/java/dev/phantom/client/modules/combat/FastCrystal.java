package dev.phantom.client.modules.combat;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;

import dev.phantom.client.mixin.MinecraftAccessor;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Schnelleres Kristall-PvP, solange du einen Endkristall in der Hand hast und Rechtsklick hältst.
 *
 * - Schnell setzen: Die Rechtsklick-Wartezeit von Minecraft (normal 4 Ticks) wird jeden Tick auf 0 gesetzt.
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

	private int breakCooldown;

	public FastCrystal() {
		super("FastCrystal", "Setzt und zerstört Endkristalle ohne Wartezeit.", Category.COMBAT);
	}

	@Override
	protected void onEnable() {
		breakCooldown = 0;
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
			((MinecraftAccessor) mc).phantom$setRightClickDelay(0);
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
