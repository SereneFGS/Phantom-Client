package dev.vanta.client.modules.ghost;

import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.Rotations;
import dev.vanta.client.util.Targets;

/**
 * Springt in dem Moment, in dem der Rückstoß eines Treffers ankommt. Der Sprung bremst den Rückstoß.
 *
 * Der {@code ClientPacketListenerMixin} meldet erst den Treffer ({@link #onDamage}) und dann den Rückstoß
 * ({@link #onKnockback}). Hält Knockback Delay den Rückstoß zurück, kommt auch die zweite Meldung erst später, der
 * Sprung passt also immer dazu. Gesprungen wird über die Bewegungseingabe im nächsten Tick. Velocity hat den Rückstoß
 * dann schon verrechnet und bekommt vom Sprung nichts mit.
 */
public class JumpReset extends Module {
	public final NumberSetting chance = add(new NumberSetting("Chance",
		"So oft wird bei einem Treffer gesprungen.", 100, 0, 100, 5).suffix("%"));
	public final NumberSetting delay = add(new NumberSetting("Verzögerung",
		"So viele Ticks nach dem Rückstoß wird gesprungen. Am besten wirkt 0, denn danach hebt der Rückstoß dich meist schon vom Boden ab.",
		0, 0, 5, 1).suffix(" Ticks"));
	public final NumberSetting random = add(new NumberSetting("Zufall",
		"Bis zu so viele Ticks kommen jedes Mal zufällig dazu.", 0, 0, 5, 1).suffix(" Ticks"));
	public final BoolSetting onlyAttacking = add(new BoolSetting("Nur beim Angreifen",
		"Nur springen, wenn du in der letzten Sekunde selbst zugeschlagen hast.", false));
	public final BoolSetting onlyNearEnemy = add(new BoolSetting("Nur mit Gegner in Reichweite",
		"Nur springen, wenn ein Spieler oder Monster nah genug ist.", true));
	public final NumberSetting enemyRange = add(new NumberSetting("Gegner-Reichweite",
		"So nah muss der Gegner sein.", 5, 2, 12, 0.5).suffix("m")).visibleWhen(onlyNearEnemy::isOn);

	/** So lange darf der Rückstoß nach dem Treffer auf sich warten lassen (Knockback Delay: bis 0,7 Sekunden). */
	private static final int HIT_VALID_TICKS = 25;
	private static final int ATTACK_VALID_TICKS = 20;
	private static final int NEVER = Integer.MIN_VALUE / 2;

	private int hitTick = NEVER;
	private int attackTick = NEVER;
	/** In diesem Tick wird gesprungen, NEVER = kein Sprung geplant. */
	private int jumpTick = NEVER;

	public JumpReset() {
		super("JumpReset", "Springt bei einem Treffer im richtigen Moment, damit du weniger Rückstoß bekommst.",
			Category.GHOST);
	}

	@Override
	protected void onDisable() {
		hitTick = NEVER;
		jumpTick = NEVER;
	}

	/** Vom Mixin: Der eigene Spieler hat Schaden bekommen. Fall, Feuer oder Gift haben keinen Angreifer. */
	public void onDamage(DamageSource source) {
		Entity attacker = source.getEntity();
		boolean hit = attacker != null && attacker != mc.player && !source.is(DamageTypeTags.IS_FIRE)
			&& !source.is(DamageTypeTags.IS_FALL) && !source.is(DamageTypeTags.NO_KNOCKBACK);
		hitTick = hit ? Rotations.ticks() : NEVER;
	}

	/** Vom Mixin: Rückstoß wurde gerade wirklich angewendet, Velocity ist schon fertig. */
	public void onKnockback() {
		int now = Rotations.ticks();
		boolean fromHit = now - hitTick <= HIT_VALID_TICKS;
		hitTick = NEVER; // ein Sprung pro Treffer
		if (!isEnabled() || !fromHit || ThreadLocalRandom.current().nextDouble(100) >= chance.get()) {
			return;
		}
		if (Modules.VELOCITY.isEnabled() && Modules.VELOCITY.horizontal.get() <= 0) {
			return; // kein Rückstoß übrig, den ein Sprung bremsen könnte
		}
		int extra = random.getInt();
		jumpTick = now + delay.getInt() + (extra > 0 ? ThreadLocalRandom.current().nextInt(extra + 1) : 0);
	}

	/** Vom Mixin: Du hast zugeschlagen. */
	public void onAttack() {
		attackTick = Rotations.ticks();
	}

	/** Für den Mixin, einmal pro Tick: jetzt springen? */
	public boolean shouldJump(LocalPlayer player) {
		int now = Rotations.ticks();
		if (jumpTick == NEVER || now < jumpTick) {
			return false;
		}
		jumpTick = NEVER;
		return isEnabled() && mc.screen == null && player.onGround() && !player.isInWater() && !player.isInLava()
			&& !player.onClimbable() && !player.isPassenger() && !player.getAbilities().flying
			&& (!onlyAttacking.isOn() || now - attackTick <= ATTACK_VALID_TICKS)
			&& (!onlyNearEnemy.isOn() || enemyNear(player));
	}

	private boolean enemyNear(LocalPlayer player) {
		double range = enemyRange.get();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof LivingEntity living && e.distanceToSqr(player) <= range * range
				&& Targets.isWanted(living, true, true, false)) {
				return true;
			}
		}
		return false;
	}
}
