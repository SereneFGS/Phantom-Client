package dev.phantom.client.modules.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Rotations;
import dev.phantom.client.util.Targets;

/**
 * Greift automatisch das beste Ziel in Reichweite an.
 *
 * Ablauf:
 * 1. Ziel wählen und dabei bleiben, bis es tot, weg oder verdeckt ist. Sonst springt der Blick zwischen Gegnern
 * 2. Weich zum nächsten Punkt seiner Hitbox drehen, schon kurz bevor es in Reichweite ist
 * 3. Am Anfang des nächsten Ticks schlagen, wenn der Blick wirklich auf dem Ziel liegt und der Schlag aufgeladen ist
 */
public class KillAura extends Module {
	private static final int PRIORITY = 50;
	/** So viel früher wird schon zum Ziel gedreht. */
	private static final double AIM_EARLY = 0.7;

	public final NumberSetting range = add(new NumberSetting("Reichweite",
		"Maximaler Abstand von deinen Augen zum Ziel in Blöcken. Mehr als 3 erlauben Server normalerweise nicht. Im Kreativmodus kommen 2 dazu.", 3.0,
		1.0, 6.0, 0.1));
	public final ModeSetting priority = add(new ModeSetting("Priorität", "Welches Ziel zuerst angegriffen wird.",
		"Nähe", "Nähe", "Leben", "Fadenkreuz"));
	public final NumberSetting fov = add(new NumberSetting("FOV",
		"Nur Ziele in diesem Winkel um deine Blickrichtung angreifen (360 = rundum).", 360, 30, 360, 10).suffix("°"));
	public final BoolSetting players = add(new BoolSetting("Spieler", "Andere Spieler angreifen.", true));
	public final BoolSetting monsters = add(new BoolSetting("Monster", "Feindliche Mobs angreifen.", true));
	public final BoolSetting animals = add(new BoolSetting("Friedliche Mobs",
		"Auch angreifen: Tiere, Dorfbewohner, Golems usw., deine eigenen Haustiere nie.", true));
	public final BoolSetting invisibles = add(new BoolSetting("Unsichtbare", "Auch unsichtbare Ziele angreifen.", false));
	public final BoolSetting rotate = add(new BoolSetting("Drehen",
		"Zum Ziel drehen. Aus = auch schlagen, ohne hinzuschauen.", true));
	public final NumberSetting speed = add(
		new NumberSetting("Drehtempo", "So schnell dreht sich der Blick höchstens.", 600, 90, 1800, 30).suffix("°/s"))
		.visibleWhen(rotate::isOn);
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

	/** Wie gedreht wird. SilentAura überschreibt das. */
	protected Rotations.Mode rotationMode() {
		return Rotations.Mode.CAMERA;
	}

	private boolean isReady() {
		return inGame() && mc.gameMode != null && mc.screen == null && mc.player.isAlive() && !mc.player.isSpectator()
			&& !(pauseOnUse.isOn() && mc.player.isUsingItem());
	}

	@Override
	public void onTick() {
		if (!isReady()) {
			target = null;
			return;
		}
		LocalPlayer player = mc.player;
		if (target == null || target.level() != mc.level || !isValid(player, target, AIM_EARLY + 0.3)) {
			target = findTarget(player);
		}
		if (target == null || !rotate.isOn()) {
			return;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 point = Targets.aimPoint(eye, target, 1f);
		if (rotationMode() == Rotations.Mode.SILENT) {
			// Diese Drehung gilt erst nach der nächsten Bewegung. Bis dahin sind beide einen Schritt weiter
			point = point.add(target.getX() - target.xo - (player.getX() - player.xo), 0,
				target.getZ() - target.zo - (player.getZ() - player.zo));
		}
		Rotations.aim(rotationMode(), Rotations.yawTo(eye, point), Rotations.pitchTo(eye, point), speed.getFloat(), 1.5f,
			PRIORITY);
		Rotations.follow();
	}

	@Override
	public void onInteract() {
		if (target == null || !isReady() || !isValid(mc.player, target, 0)) {
			return;
		}
		if (rotate.isOn() && !isLookingAt(mc.player, target)) {
			return;
		}
		// Erst schlagen, wenn der Schlag voll aufgeladen ist. Sonst macht er kaum Schaden.
		if (NoCooldown.isReady(mc.player)) {
			mc.gameMode.attack(mc.player, target);
			mc.player.swing(InteractionHand.MAIN_HAND);
		}
	}

	private boolean isLookingAt(LocalPlayer player, LivingEntity entity) {
		Vec3 eye = player.getEyePosition();
		AABB box = entity.getBoundingBox().inflate(0.1);
		Vec3 look = Rotations.direction(Rotations.serverYaw(), Rotations.serverPitch()).scale(reach(player) + 1);
		return box.contains(eye) || box.clip(eye, eye.add(look)).isPresent();
	}

	/** Im Kreativmodus reicht der Arm auch in Minecraft 2 Blöcke weiter. */
	private double reach(LocalPlayer player) {
		return range.get() + (player.isCreative() ? 2 : 0);
	}

	private boolean isValid(LocalPlayer player, LivingEntity entity, double extraRange) {
		return Targets.isWanted(entity, players.isOn(), monsters.isOn(), animals.isOn())
			&& (invisibles.isOn() || !entity.isInvisible())
			&& Targets.reachDistance(player.getEyePosition(), entity) <= reach(player) + extraRange
			&& (throughWalls.isOn() || player.hasLineOfSight(entity));
	}

	private LivingEntity findTarget(LocalPlayer player) {
		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		Vec3 eye = player.getEyePosition();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || !isValid(player, living, AIM_EARLY)) {
				continue;
			}
			float angle = Targets.angle(player.getYRot(), player.getXRot(), eye, living.getBoundingBox().getCenter());
			if (angle > fov.get() / 2) {
				continue;
			}
			double distance = Targets.reachDistance(eye, living);
			double score = switch (priority.get()) {
				case "Leben" -> living.getHealth();
				case "Fadenkreuz" -> angle;
				default -> distance;
			};
			// Wer schon getroffen werden kann, kommt vor denen, die erst in die Nähe kommen
			if (distance > reach(player)) {
				score += 10_000;
			}
			if (score < bestScore) {
				bestScore = score;
				best = living;
			}
		}
		return best;
	}
}
