package dev.phantom.client.modules.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Hotbar;
import dev.phantom.client.util.InventoryMoves;
import dev.phantom.client.util.SlotSwap;
import dev.phantom.client.util.Smash;
import dev.phantom.client.util.Targets;

/**
 * Nimmt beim Fallen den Mace in die Hand und danach wieder das vorherige Item. Zuschlagen musst du selbst oder KillAura,
 * TriggerBot oder AutoClicker.
 *
 * NoFall und Smash schließen sich aus: NoFall setzt die Fallhöhe zurück, von der der Smash-Schaden kommt. Ist NoFall an,
 * wird deshalb nur über einem Ziel gewechselt, und nur dann setzt NoFall aus.
 */
public class Mace extends Module {
	/** So weit neben dir darf das Ziel stehen. */
	private static final double TARGET_RADIUS = 8;
	/** Nach einem Aufsetzer kurz warten, falls MLG o. Ä. gerade noch einen anderen Slot benutzt. */
	private static final int LANDED_TICKS = 3;

	public final NumberSetting minFall = add(new NumberSetting("Mindest-Fallhöhe",
		"Erst ab dieser Fallhöhe wechseln. Unter 1,5 Blöcken gibt es keinen Smash.", 2, 1.5, 20, 0.5).suffix("m"));
	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"Ticks warten, bevor gewechselt wird (20 = 1 Sekunde).", 0, 0, 20, 1));
	public final BoolSetting swapBack = add(new BoolSetting("Zurückwechseln",
		"Nach dem Smash oder der Landung wieder das vorherige Item nehmen.", true));
	public final BoolSetting fromInventory = add(new BoolSetting("Aus Inventar holen",
		"Den Mace auch aus dem restlichen Inventar in die Hotbar holen. Dort bleibt er dann.", true));
	public final BoolSetting onlyTarget = add(new BoolSetting("Nur mit Ziel",
		"Nur wechseln, wenn unter dir ein Spieler oder Mob ist. Solange NoFall an ist, gilt das immer.", false));

	private final SlotSwap slots = new SlotSwap();
	private boolean switched;
	private int waited;
	private int landed;

	public Mace() {
		super("Mace", "Wechselt beim Fallen automatisch auf den Mace.", Category.COMBAT);
	}

	@Override
	protected void onEnable() {
		waited = 0;
	}

	@Override
	protected void onDisable() {
		finish();
	}

	private void finish() {
		if (switched) {
			switched = false;
			slots.release(swapBack.isOn());
		}
		waited = 0;
		landed = 0;
	}

	private static boolean isFalling(LocalPlayer player) {
		return !player.onGround() && !player.isInWater() && !player.isInLava() && !player.onClimbable()
			&& !player.isFallFlying() && !player.isPassenger() && !player.getAbilities().flying;
	}

	private boolean hasMace() {
		return Hotbar.find(Smash::isMace) >= 0 || fromInventory.isOn() && Hotbar.findInInventory(Smash::isMace) >= 0;
	}

	private static boolean isTargetBelow(LocalPlayer player) {
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity instanceof LivingEntity living && entity.getY() < player.getEyeY()
				&& Math.hypot(entity.getX() - player.getX(), entity.getZ() - player.getZ()) <= TARGET_RADIUS
				&& Targets.isWanted(living, true, true, true)) {
				return true;
			}
		}
		return false;
	}

	/** Für NoFall: Kommt gleich ein Smash, für den die Fallhöhe gebraucht wird? */
	public boolean isPlanned() {
		return isEnabled() && inGame() && isFalling(mc.player) && hasMace() && isTargetBelow(mc.player);
	}

	@Override
	public void onTick() {
		if (!inGame() || !mc.player.isAlive()) {
			finish();
			return;
		}
		LocalPlayer player = mc.player;
		boolean falling = isFalling(player);
		if (switched) {
			landed = falling ? 0 : landed + 1;
			if (Smash.wasWithin(1) || landed >= LANDED_TICKS) {
				finish();
			}
			return;
		}
		if (!falling || player.getDeltaMovement().y >= 0 || Smash.fallen(player) < minFall.get()
			|| Smash.isHolding(player) || player.isUsingItem() || !hasMace()) {
			waited = 0;
			return;
		}
		if ((onlyTarget.isOn() || Modules.NO_FALL.sparesMace()) && !isTargetBelow(player)) {
			waited = 0;
			return;
		}
		if (waited++ < delay.getInt()) {
			return;
		}
		int slot = InventoryMoves.toHotbar(Smash::isMace, fromInventory.isOn());
		if (slot >= 0) {
			slots.select(slot, false);
			switched = true;
		}
		waited = 0;
	}
}
