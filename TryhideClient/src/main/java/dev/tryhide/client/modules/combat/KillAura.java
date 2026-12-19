package dev.tryhide.client.modules.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;

/**
 * Greift automatisch das beste Ziel in Reichweite an.
 *
 * Ablauf pro Tick:
 * 1. Alle Wesen in der Welt durchgehen und gültige Ziele herausfiltern (Typ, Reichweite, Sichtlinie)
 * 2. Das beste Ziel nach Priorität wählen (am nächsten oder am wenigsten Leben)
 * 3. Kamera zum Ziel drehen
 * 4. Schlagen, sobald der Angriffs-Cooldown voll ist
 */
public class KillAura extends Module {
	public final NumberSetting range = add(new NumberSetting("Reichweite",
		"Maximaler Abstand zum Ziel in Blöcken.", 3.0, 1.0, 6.0, 0.1));
	public final ModeSetting priority = add(new ModeSetting("Priorität", "Welches Ziel zuerst angegriffen wird.",
		"Nähe", "Nähe", "Leben"));
	public final BoolSetting players = add(new BoolSetting("Spieler", "Andere Spieler angreifen.", true));
	public final BoolSetting monsters = add(new BoolSetting("Monster", "Feindliche Mobs angreifen.", true));
	public final BoolSetting animals = add(new BoolSetting("Tiere", "Tiere angreifen.", false));
	public final BoolSetting invisibles = add(new BoolSetting("Unsichtbare", "Auch unsichtbare Ziele angreifen.", false));
	public final BoolSetting rotate = add(new BoolSetting("Drehen", "Kamera zum Ziel drehen.", true));
	public final BoolSetting throughWalls = add(new BoolSetting("Durch Wände",
		"Auch Ziele ohne freie Sichtlinie angreifen.", false));
	public final BoolSetting pauseOnUse = add(new BoolSetting("Pause beim Essen",
		"Nicht angreifen, während du isst, trinkst oder mit dem Schild blockst.", true));

	private LivingEntity target;

	public KillAura() {
		this("KillAura", "Greift automatisch Ziele in deiner Reichweite an.");
	}

	/** Für Varianten wie SilentAura, die nur anders drehen. */
	protected KillAura(String name, String description) {
		super(name, description, Category.COMBAT);
	}

	@Override
	protected void onDisable() {
		target = null;
	}

	@Override
	public String getSuffix() {
		return priority.get();
	}

	/** Aktuelles Ziel, z. B. für eine Anzeige. */
	public LivingEntity getTarget() {
		return target;
	}

	@Override
	public void onTick() {
		target = null;
		if (!inGame() || mc.gameMode == null || mc.screen != null || !mc.player.isAlive()) {
			return;
		}
		if (pauseOnUse.isOn() && mc.player.isUsingItem()) {
			return;
		}

		target = findTarget();
		if (target == null) {
			return;
		}
		if (rotate.isOn()) {
			rotateTowards(mc.player, target);
		}

		// Erst schlagen, wenn der Schlag voll aufgeladen ist. Sonst macht er kaum Schaden.
		if (mc.player.getAttackStrengthScale(0.5f) < 1f) {
			return;
		}
		mc.gameMode.attack(mc.player, target);
		mc.player.swing(InteractionHand.MAIN_HAND);
	}

	private LivingEntity findTarget() {
		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		double maxRange = range.get();

		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || living == mc.player) {
				continue;
			}
			if (!living.isAlive() || living.isDeadOrDying() || !isWantedType(living)) {
				continue;
			}
			if (!invisibles.isOn() && living.isInvisible()) {
				continue;
			}
			double distance = mc.player.distanceTo(living);
			if (distance > maxRange) {
				continue;
			}
			if (!throughWalls.isOn() && !mc.player.hasLineOfSight(living)) {
				continue;
			}

			double score = priority.is("Leben") ? living.getHealth() : distance;
			if (score < bestScore) {
				bestScore = score;
				best = living;
			}
		}
		return best;
	}

	private boolean isWantedType(LivingEntity entity) {
		if (entity instanceof Player player) {
			return players.isOn() && !player.isSpectator() && !AntiBot.isBot(player);
		}
		if (entity instanceof Enemy) {
			return monsters.isOn();
		}
		if (entity instanceof Animal) {
			return animals.isOn();
		}
		return false; // Rüstungsständer, Dorfbewohner usw. nie
	}

	/** Dreht die Kamera auf die Körpermitte des Ziels. SilentAura überschreibt das. */
	protected void rotateTowards(LocalPlayer player, LivingEntity target) {
		float[] rot = rotationsTo(player, target);
		// Über den kürzesten Weg drehen, damit die Kamera nicht einmal komplett herumwirbelt.
		player.setYRot(player.getYRot() + Mth.wrapDegrees(rot[0] - player.getYRot()));
		player.setXRot(rot[1]);
	}

	/** Blickrichtung {Yaw, Pitch} von deinen Augen zur Körpermitte des Ziels. */
	protected static float[] rotationsTo(LocalPlayer player, Entity target) {
		double dx = target.getX() - player.getX();
		double dz = target.getZ() - player.getZ();
		double dy = target.getY() + target.getBbHeight() * 0.5 - player.getEyeY();

		float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
		return new float[] {yaw, Math.clamp(pitch, -90f, 90f)};
	}
}
