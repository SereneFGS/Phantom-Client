package dev.phantom.client.modules.combat;

import com.google.gson.JsonObject;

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
import dev.phantom.client.util.ClickTimer;
import dev.phantom.client.util.Gear;
import dev.phantom.client.util.Rotations;
import dev.phantom.client.util.Smash;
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
	public final ModeSetting weapon = add(new ModeSetting("Nur mit", "Nur schlagen, wenn du diese Waffe hältst.", "Allem",
		"Allem", "Schwert/Axt/Mace", "Schwert", "Axt", "Mace"));
	public final ModeSetting rotation = add(new ModeSetting("Rotation",
		"Kamera: dein Blick dreht mit. Kamera frei: dreht mit, aber du läufst weiter, wohin du willst. "
			+ "Unsichtbar: nur der Server sieht die Drehung. Keine: schlagen, ohne hinzuschauen.",
		"Kamera", "Kamera", "Kamera frei", "Unsichtbar", "Keine")).visibleWhen(() -> !(this instanceof SilentAura));
	public final NumberSetting speed = add(
		new NumberSetting("Drehtempo", "So schnell dreht sich der Blick höchstens.", 600, 90, 1800, 30).suffix("°/s"))
		.visibleWhen(this::rotates);
	public final ModeSetting tempo = add(new ModeSetting("Schlagtempo",
		"Cooldown: nur voll aufgeladene Schläge, meistens der meiste Schaden. CPS: feste Klickrate. Ein Smash mit dem "
			+ "Mace wartet auf keins von beiden.", "Cooldown", "Cooldown",
		"CPS"));
	public final NumberSetting minCps = add(new NumberSetting("Min CPS", "Langsamste Klickrate.", 8, 1, 20, 1))
		.visibleWhen(() -> tempo.is("CPS"));
	public final NumberSetting maxCps = add(new NumberSetting("Max CPS", "Schnellste Klickrate.", 12, 1, 20, 1))
		.visibleWhen(() -> tempo.is("CPS"));
	public final BoolSetting throughWalls = add(new BoolSetting("Durch Wände",
		"Auch Ziele ohne freie Sichtlinie angreifen.", false));
	public final BoolSetting pauseOnUse = add(new BoolSetting("Pause beim Essen",
		"Nicht angreifen, während du isst, trinkst oder mit dem Schild blockst.", true));

	private final ClickTimer clicks = new ClickTimer(minCps, maxCps);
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

	/** Wie gedreht wird. SilentAura überschreibt das. */
	protected Rotations.Mode rotationMode() {
		return switch (rotation.get()) {
			case "Kamera frei" -> Rotations.Mode.CAMERA_FREE;
			case "Unsichtbar" -> Rotations.Mode.SILENT;
			default -> Rotations.Mode.CAMERA;
		};
	}

	protected boolean rotates() {
		return !rotation.is("Keine");
	}

	/** Früher gab es nur den Schalter "Drehen". */
	@Override
	public void migrate(JsonObject settings) {
		if (settings.has("Drehen") && !settings.has(rotation.getName()) && !settings.get("Drehen").getAsBoolean()) {
			rotation.set("Keine");
		}
	}

	private boolean isReady() {
		return inGame() && mc.gameMode != null && mc.screen == null && mc.player.isAlive() && !mc.player.isSpectator()
			&& Gear.matches(weapon.get(), mc.player.getMainHandItem()) && !(pauseOnUse.isOn() && mc.player.isUsingItem());
	}

	@Override
	public void onTick() {
		if (!isReady()) {
			target = null;
			return;
		}
		LocalPlayer player = mc.player;
		if (target == null || target.level() != mc.level || !isValid(player, target, aimEarly(player) + 0.3)) {
			target = findTarget(player);
		}
		if (target == null || !rotates()) {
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
			clicks.reset();
			return;
		}
		if (rotates() && !isLookingAt(mc.player, target)) {
			return;
		}
		if (Smash.isReady(mc.player) || (tempo.is("CPS") ? clicks.tick() : NoCooldown.isReady(mc.player))) {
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

	/** Wie viel früher wird gezielt? Im Fall mit dem Mace weiter voraus, sonst bleibt zum Drehen keine Zeit. */
	private double aimEarly(LocalPlayer player) {
		return AIM_EARLY + (Smash.isReady(player) ? Math.max(0, -player.getDeltaMovement().y) * 5 : 0);
	}

	private LivingEntity findTarget(LocalPlayer player) {
		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		Vec3 eye = player.getEyePosition();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || !isValid(player, living, aimEarly(player))) {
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
