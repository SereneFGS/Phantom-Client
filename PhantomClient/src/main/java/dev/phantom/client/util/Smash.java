package dev.phantom.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.phys.Vec3;

/**
 * Smash-Angriffe mit dem Mace.
 *
 * Wer mehr als 1,5 Blöcke gefallen ist, macht mit dem Mace zusätzlichen Schaden, je tiefer desto mehr. Der Cooldown
 * spielt dabei keine Rolle. Nach dem Treffer setzt der Server die Fallhöhe zurück und bremst den Spieler ab. Der Client
 * erfährt das mit der Fallhöhe nicht, deshalb wird hier mitgezählt.
 */
public final class Smash {
	/** So lange wird auf die Antwort des Servers gewartet. */
	private static final int ANSWER_TICKS = 20;

	private static LocalPlayer owner;
	private static double hitAt;
	private static int hitTick = -ANSWER_TICKS;
	private static boolean burstOpen;

	private Smash() {
	}

	public static boolean isMace(ItemStack stack) {
		return stack.is(Items.MACE);
	}

	public static boolean isHolding(LocalPlayer player) {
		return isMace(player.getMainHandItem());
	}

	/** Jeden Tick: Nach der Landung oder in einer neuen Welt beginnt die Zählung von vorne. */
	public static void tick() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (owner != player || player != null && player.fallDistance < hitAt) {
			owner = player;
			hitAt = 0;
		}
	}

	/** Fallhöhe seit dem letzten Smash, so wie sie der Server zählt. */
	public static double fallen(LocalPlayer player) {
		return player.fallDistance - hitAt;
	}

	/** Wäre ein Schlag jetzt ein Smash? */
	public static boolean isReady(LocalPlayer player) {
		return isHolding(player) && !player.isFallFlying() && fallen(player) > MaceItem.SMASH_ATTACK_FALL_THRESHOLD;
	}

	/** Vom Mixin direkt vor jedem Schlag. */
	public static void beforeAttack(LocalPlayer player, Entity target) {
		if (target instanceof LivingEntity && isReady(player)) {
			hitAt = player.fallDistance;
			hitTick = player.tickCount;
			burstOpen = true;
		}
	}

	/** Wurde vor höchstens so vielen Ticks ein Smash geschlagen? */
	public static boolean wasWithin(int ticks) {
		LocalPlayer player = Minecraft.getInstance().player;
		return player != null && player == owner && hitTick <= player.tickCount && player.tickCount - hitTick <= ticks;
	}

	/** Ist diese Bewegung vom Server das Abbremsen nach einem Smash? Er setzt dafür immer 0,01 nach oben. */
	public static boolean isBrake(Vec3 movement) {
		return wasWithin(ANSWER_TICKS) && Math.abs(movement.y - 0.01) < 0.005;
	}

	/** Ist diese Explosion der eigene Windstoß (Verzauberung)? Pro Smash gibt es höchstens einen. */
	public static boolean takeWindBurst() {
		boolean own = burstOpen && wasWithin(ANSWER_TICKS);
		burstOpen = false;
		return own;
	}
}
