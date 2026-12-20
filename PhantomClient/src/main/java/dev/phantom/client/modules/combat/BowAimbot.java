package dev.phantom.client.modules.combat;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Rotations;
import dev.phantom.client.util.Targets;

/**
 * Zielt mit dem Bogen, während du ihn spannst.
 *
 * Ein Pfeil fliegt nicht geradeaus: Pro Tick wird er 1 % langsamer und fällt um 0,05 Blöcke pro Tick schneller. Wie
 * schnell er startet, bestimmt die Spannung (voll gespannt 3 Blöcke pro Tick). Genau diese Rechnung läuft hier vorab:
 * 1. Flugzeit schätzen und das Ziel so lange in seine Richtung weiterlaufen lassen
 * 2. Pfeil zu dieser Stelle simulieren und den Höhenfehler messen
 * 3. Um diesen Fehler höher zielen und wiederholen, bis Höhe und Flugzeit passen
 */
public class BowAimbot extends Module {
	private static final int PRIORITY = 60;
	private static final double DRAG = 0.99;
	private static final double GRAVITY = 0.05;

	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Legit: deine Kamera dreht sich mit. Silent: nur der Server sieht die Drehung.", "Legit", "Legit", "Silent"));
	public final ModeSetting selection = add(new ModeSetting("Zielauswahl", "Welches Ziel genommen wird.", "Fadenkreuz",
		"Fadenkreuz", "Nähe", "Leben"));
	public final NumberSetting range = add(
		new NumberSetting("Reichweite", "Maximaler Abstand zum Ziel.", 60, 5, 120, 5).suffix(" Bl."));
	public final NumberSetting fov = add(new NumberSetting("FOV",
		"Wie weit ein Ziel vom Fadenkreuz entfernt sein darf (360 = rundum).", 120, 10, 360, 10).suffix("°"));
	public final NumberSetting speed = add(
		new NumberSetting("Drehtempo", "So schnell dreht sich der Blick höchstens.", 360, 60, 1500, 30).suffix("°/s"));
	public final BoolSetting predict = add(
		new BoolSetting("Bewegung vorhersagen", "Dorthin zielen, wo das Ziel beim Einschlag sein wird.", true));
	public final BoolSetting ping = add(new BoolSetting("Ping ausgleichen",
		"Verzögerung zum Server bei der Vorhersage mitrechnen.", true)).visibleWhen(predict::isOn);
	public final BoolSetting marker = add(
		new BoolSetting("Zielpunkt zeigen", "Kleine Box am berechneten Treffpunkt.", true));
	public final BoolSetting players = add(new BoolSetting("Spieler", "Auf Spieler zielen.", true));
	public final BoolSetting monsters = add(new BoolSetting("Monster", "Auf feindliche Mobs zielen.", true));
	public final BoolSetting animals = add(new BoolSetting("Friedliche Mobs",
		"Auch darauf zielen: Tiere, Dorfbewohner, Golems usw., deine eigenen Haustiere nie.", true));
	public final BoolSetting throughWalls = add(
		new BoolSetting("Durch Wände", "Auch Ziele ohne freie Sichtlinie anvisieren.", false));

	private LivingEntity target;
	/** Geglättete Geschwindigkeit des Ziels in Blöcken pro Tick. */
	private Vec3 velocity = Vec3.ZERO;
	private Aim aim;

	/** Blickrichtung und der Punkt, den der Pfeil treffen soll. */
	private record Aim(float yaw, float pitch, Vec3 point) {
	}

	public BowAimbot() {
		super("BowAimbot", "Zielt beim Bogenspannen mit berechneter Flugbahn auf das Ziel.", Category.COMBAT);
	}

	@Override
	public String getSuffix() {
		return mode.get();
	}

	@Override
	protected void onDisable() {
		clear();
	}

	private void clear() {
		target = null;
		aim = null;
		velocity = Vec3.ZERO;
	}

	/** Für BowSpam: Es gibt ein Ziel, aber der Blick ist noch nicht dort. */
	public boolean isStillTurning() {
		return isEnabled() && aim != null && Rotations.angleTo(aim.yaw(), aim.pitch()) > 1.5f;
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.screen != null || !mc.player.isAlive() || !mc.player.isUsingItem()
			|| !(mc.player.getUseItem().getItem() instanceof BowItem)) {
			clear();
			return;
		}
		LocalPlayer player = mc.player;
		// Beim einmal gewählten Ziel bleiben, sonst springt der Blick zwischen zwei Gegnern hin und her
		if (target == null || target.level() != mc.level || !isValid(player, target, 1.2)) {
			target = findTarget(player);
			velocity = Vec3.ZERO;
		}
		if (target == null) {
			aim = null;
			return;
		}
		Vec3 moved = new Vec3(target.getX() - target.xo, target.getY() - target.yo, target.getZ() - target.zo);
		velocity = velocity.equals(Vec3.ZERO) ? moved : velocity.lerp(moved, 0.4);
		aim = solve(player, target);
		if (aim != null) {
			Rotations.aim(mode.is("Legit") ? Rotations.Mode.CAMERA : Rotations.Mode.SILENT, aim.yaw(), aim.pitch(),
				speed.getFloat(), Math.min(0.3f, 4f / player.distanceTo(target)), PRIORITY);
			Rotations.follow();
		}
	}

	private boolean isValid(LocalPlayer player, LivingEntity entity, double tolerance) {
		return Targets.isWanted(entity, players.isOn(), monsters.isOn(), animals.isOn())
			&& player.distanceTo(entity) <= range.get() * tolerance
			&& (throughWalls.isOn() || player.hasLineOfSight(entity));
	}

	private LivingEntity findTarget(LocalPlayer player) {
		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		Vec3 eye = player.getEyePosition();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living)) {
				continue;
			}
			float angle = Targets.angle(Rotations.freeYaw(), player.getXRot(), eye, living.getBoundingBox().getCenter());
			if (angle > fov.get() / 2 || !isValid(player, living, 1)) {
				continue;
			}
			double score = switch (selection.get()) {
				case "Nähe" -> player.distanceTo(living);
				case "Leben" -> living.getHealth();
				default -> angle;
			};
			if (score < bestScore) {
				bestScore = score;
				best = living;
			}
		}
		return best;
	}

	private Aim solve(LocalPlayer player, LivingEntity entity) {
		// Am Anfang des Spannens mindestens mit halber Kraft rechnen, sonst schaut man erst einmal in den Himmel
		double power = Math.max(0.5, BowItem.getPowerForTime(player.getTicksUsingItem() + 1)) * 3.0;
		Vec3 start = new Vec3(player.getX(), player.getEyeY() - 0.1, player.getZ());
		// Der Pfeil bekommt die eigene Bewegung mit
		Vec3 own = new Vec3(player.getX() - player.xo, player.onGround() ? 0 : player.getDeltaMovement().y,
			player.getZ() - player.zo);
		double delay = predict.isOn() && ping.isOn() ? latencyTicks(entity) : 0;

		double flight = start.distanceTo(entity.position()) / power;
		double raise = 0;
		Vec3 point = null;
		double yaw = 0;
		double pitch = 0;
		for (int i = 0; i < 12; i++) {
			point = predict(entity, flight + delay);
			double carried = (1 - Math.pow(DRAG, flight)) / (1 - DRAG);
			double dx = point.x - start.x - own.x * carried;
			double dy = point.y - start.y - own.y * carried;
			double dz = point.z - start.z - own.z * carried;
			double distance = Math.hypot(dx, dz);
			yaw = Math.atan2(-dx, dz);
			pitch = Math.atan2(dy + raise, Math.max(0.01, distance));
			if (pitch > 1.2) {
				return null; // zu weit weg für diese Spannung
			}
			double[] arrow = fly(power, pitch, distance);
			if (arrow == null) {
				return null;
			}
			raise += dy - arrow[0];
			flight = arrow[1];
		}
		return new Aim((float) Math.toDegrees(yaw), (float) -Math.toDegrees(pitch), point);
	}

	/** Pfeil fliegen lassen, bis er diese Entfernung erreicht. Ergebnis: Höhe dort und Flugzeit in Ticks. */
	private static double[] fly(double power, double pitch, double distance) {
		double vx = Math.cos(pitch) * power;
		double vy = Math.sin(pitch) * power;
		double x = 0;
		double y = 0;
		for (int tick = 0; tick < 200; tick++) {
			if (x + vx >= distance) {
				double part = (distance - x) / vx;
				return new double[]{y + vy * part, tick + part};
			}
			x += vx;
			y += vy;
			vx *= DRAG;
			vy = vy * DRAG - GRAVITY;
		}
		return null;
	}

	/** Trefferpunkt am Ziel nach dieser Zeit: läuft gleichmäßig weiter, in der Luft fällt es bis zum Boden. */
	private Vec3 predict(LivingEntity entity, double ticks) {
		Vec3 pos = entity.position();
		double height = entity.getBbHeight() * 0.6;
		if (!predict.isOn()) {
			return pos.add(0, height, 0);
		}
		double y = pos.y;
		if (!entity.onGround() && !entity.isInWater() && !entity.isNoGravity()) {
			double vy = velocity.y;
			AABB box = entity.getBoundingBox();
			for (int i = 0; i < Math.min(ticks, 40); i++) {
				if (vy < 0 && !mc.level.noCollision(entity, box.move(velocity.x * i, y - pos.y + vy, velocity.z * i))) {
					break;
				}
				y += vy;
				vy = (vy - 0.08) * 0.98;
			}
		}
		return new Vec3(pos.x + velocity.x * ticks, y + height, pos.z + velocity.z * ticks);
	}

	/**
	 * So viele Ticks ist das Ziel auf dem Server schon weiter, als man es sieht: Der Server meldet Bewegungen nur alle
	 * paar Ticks, Minecraft glättet sie über 3 Ticks, und der eigene Schuss ist auch noch unterwegs.
	 */
	private double latencyTicks(LivingEntity entity) {
		PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
		return 2.5 + entity.getType().updateInterval() / 2.0 + (info == null ? 0 : Mth.clamp(info.getLatency(), 0, 500) / 50.0);
	}

	@Override
	public void onRender3D(Render3D r) {
		if (marker.isOn() && aim != null && target != null) {
			AABB box = AABB.ofSize(aim.point(), 0.3, 0.3, 0.3);
			r.fillBox(box, 0x50FF5252, true);
			r.outlineBox(box, 0xFFFF5252, 1f, true);
		}
	}
}
