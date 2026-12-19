package dev.tryhide.client.modules.combat;

import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;

/**
 * Klickt automatisch, solange du die Angriffstaste hältst und auf ein Wesen zielst.
 *
 * Idee: Jeder Tick sammelt "Klick-Guthaben" (CPS / 20). Sobald ein ganzer Klick zusammen ist, wird geschlagen. Die
 * CPS werden nach jedem Klick neu zwischen Min und Max ausgelost. Weil Module einmal pro Tick laufen (20-mal pro
 * Sekunde), sind höchstens 20 CPS möglich. Blöcke abbauen funktioniert ganz normal weiter, weil nur auf Wesen
 * geklickt wird.
 */
public class AutoClicker extends Module {
	public final NumberSetting minCps = add(new NumberSetting("Min CPS", "Langsamste Klickrate.", 8, 1, 20, 1));
	public final NumberSetting maxCps = add(new NumberSetting("Max CPS", "Schnellste Klickrate.", 12, 1, 20, 1));
	public final BoolSetting waitCooldown = add(new BoolSetting("Cooldown abwarten",
		"Nur klicken, wenn der Schlag voll aufgeladen ist (mehr Schaden, weniger Klicks).", false));
	public final BoolSetting onlyLiving = add(new BoolSetting("Nur Lebewesen",
		"Keine Boote, Rahmen, Kristalle usw. anklicken.", true));

	private double credit;
	private double currentCps;

	public AutoClicker() {
		super("AutoClicker", "Klickt automatisch, solange du die linke Maustaste hältst.", Category.COMBAT);
	}

	@Override
	protected void onEnable() {
		credit = 0;
		currentCps = rollCps();
	}

	@Override
	public String getSuffix() {
		int lo = Math.min(minCps.getInt(), maxCps.getInt());
		int hi = Math.max(minCps.getInt(), maxCps.getInt());
		return lo == hi ? lo + " CPS" : lo + "-" + hi + " CPS";
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.screen != null || mc.gameMode == null || !mc.options.keyAttack.isDown()
			|| mc.player.isUsingItem()) {
			credit = 0;
			return;
		}
		if (!(mc.hitResult instanceof EntityHitResult hit)) {
			credit = 0;
			return;
		}
		Entity target = hit.getEntity();
		if (onlyLiving.isOn() && !(target instanceof LivingEntity)) {
			return;
		}
		if (waitCooldown.isOn() && mc.player.getAttackStrengthScale(0.5f) < 1f) {
			return;
		}

		if (currentCps <= 0) {
			// Beim Laden der Konfiguration läuft onEnable nicht, dann hier auswürfeln.
			currentCps = rollCps();
		}
		credit = Math.min(credit + currentCps / 20.0, 1.0);
		if (credit < 1.0) {
			return;
		}
		credit -= 1.0;

		mc.gameMode.attack(mc.player, target);
		mc.player.swing(InteractionHand.MAIN_HAND);
		currentCps = rollCps();
	}

	private double rollCps() {
		int lo = Math.min(minCps.getInt(), maxCps.getInt());
		int hi = Math.max(minCps.getInt(), maxCps.getInt());
		return lo == hi ? lo : ThreadLocalRandom.current().nextDouble(lo, hi);
	}
}
