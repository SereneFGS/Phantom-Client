package dev.phantom.client.modules.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Rotations;
import dev.phantom.client.util.Targets;

/**
 * Zieht dein Fadenkreuz sanft zum Ziel, während du selbst zielst.
 *
 * Unterschied zu KillAura: AimAssist schlägt nie selbst, und die Maus bleibt immer bei dir.
 *
 * In jedem Tick wird das Ziel gewählt, und es bleibt dasselbe, solange es im Sichtfeld ist. In jedem Bild wird dann ein
 * kleines Stück gedreht:
 * 1. Stelle der Hitbox suchen, die deinem Fadenkreuz am nächsten ist. Liegt es schon darauf, passiert nichts
 * 2. Einen Anteil des Winkels drehen, der von der Zeit seit dem letzten Bild abhängt. So ist es bei 60 und bei 240 FPS
 * gleich schnell: Anteil = 1 - e^(-Stärke * Sekunden)
 * 3. Der Zug setzt weich ein, statt beim ersten Bild zu rucken
 */
public class AimAssist extends Module {
	/** So lange dauert es, bis der Zug seine volle Stärke hat. */
	private static final float EASE_SECONDS = 0.2f;

	public final NumberSetting range = add(new NumberSetting("Reichweite",
		"Maximaler Abstand zum Ziel in Blöcken.", 4.5, 1.0, 8.0, 0.1).suffix(" Bl."));
	public final NumberSetting fov = add(new NumberSetting("FOV",
		"Wie weit ein Ziel vom Fadenkreuz entfernt sein darf (Winkel in Grad).", 60, 10, 180, 5).suffix("°"));
	public final NumberSetting strength = add(new NumberSetting("Stärke",
		"Wie stark zum Ziel gezogen wird. Höher = schneller.", 5, 1, 20, 0.5));
	public final BoolSetting onlyClick = add(new BoolSetting("Nur mit Linksklick",
		"Nur helfen, solange du die linke Maustaste hältst.", false));
	public final BoolSetting vertical = add(new BoolSetting("Vertikal",
		"Auch nach oben und unten nachziehen, nicht nur zur Seite.", true));
	public final BoolSetting players = add(new BoolSetting("Spieler", "Auf Spieler zielen.", true));
	public final BoolSetting monsters = add(new BoolSetting("Monster", "Auf feindliche Mobs zielen.", true));
	public final BoolSetting animals = add(new BoolSetting("Friedliche Mobs",
		"Auch darauf zielen: Tiere, Dorfbewohner, Golems usw., deine eigenen Haustiere nie.", true));
	public final BoolSetting throughWalls = add(new BoolSetting("Durch Wände",
		"Auch Ziele ohne freie Sichtlinie anvisieren.", false));

	private LivingEntity target;
	private long lastFrameNanos;
	private float ease;

	public AimAssist() {
		super("AimAssist", "Zieht dein Fadenkreuz sanft zum nächsten Ziel.", Category.COMBAT);
	}

	@Override
	protected void onDisable() {
		target = null;
	}

	@Override
	public String getSuffix() {
		return fov.getDisplay();
	}

	@Override
	public void onTick() {
		LivingEntity before = target;
		if (!inGame() || mc.screen != null || !mc.player.isAlive() || onlyClick.isOn() && !mc.options.keyAttack.isDown()
			|| Modules.FREECAM.isActive() || Modules.FREE_LOOK.isActive()) {
			target = null;
		} else if (target == null || target.level() != mc.level || !isValid(mc.player, target)
			|| angleTo(mc.player, target) > fov.get() * 0.6) {
			target = findTarget(mc.player);
		}
		if (target != before) {
			ease = 0;
			lastFrameNanos = System.nanoTime(); // nach dem Einschalten ist der alte Wert beliebig lange her
		}
	}

	@Override
	public void onRender3D(Render3D render) {
		long now = System.nanoTime();
		float seconds = Math.min((now - lastFrameNanos) / 1.0E9f, 0.1f); // nach Rucklern nicht auf einmal herumreißen
		lastFrameNanos = now;
		if (target == null || seconds <= 0f || !inGame() || mc.screen != null || Rotations.isAiming()) {
			return;
		}
		LocalPlayer player = mc.player;
		float partialTicks = render.partialTicks();
		Vec3 eye = player.getEyePosition(partialTicks);
		AABB box = target.getBoundingBox().move(target.getPosition(partialTicks).subtract(target.position()));
		Vec3 look = eye.add(Rotations.direction(player.getYRot(), player.getXRot()).scale(box.getCenter().distanceTo(eye)));
		double insetX = box.getXsize() * 0.25;
		double insetY = box.getYsize() * 0.15;
		double insetZ = box.getZsize() * 0.25;
		Vec3 point = new Vec3(Mth.clamp(look.x, box.minX + insetX, box.maxX - insetX),
			Mth.clamp(look.y, box.minY + insetY, box.maxY - insetY),
			Mth.clamp(look.z, box.minZ + insetZ, box.maxZ - insetZ));
		ease = Math.min(1f, ease + seconds / EASE_SECONDS);
		float share = (1f - (float) Math.exp(-strength.get() * seconds)) * ease;
		float deltaYaw = Mth.wrapDegrees(Rotations.yawTo(eye, point) - player.getYRot());
		float deltaPitch = vertical.isOn() ? Rotations.pitchTo(eye, point) - player.getXRot() : 0f;
		// turn() ist dieselbe Methode, die Minecraft für Mausbewegungen benutzt. Sie rechnet intern mal 0,15.
		player.turn(deltaYaw * share / 0.15, deltaPitch * share / 0.15);
	}

	private static float angleTo(LocalPlayer player, LivingEntity entity) {
		Vec3 eye = player.getEyePosition();
		return Targets.angle(player.getYRot(), player.getXRot(), eye, Targets.aimPoint(eye, entity, 1f));
	}

	private boolean isValid(LocalPlayer player, LivingEntity entity) {
		return Targets.isWanted(entity, players.isOn(), monsters.isOn(), animals.isOn()) && !entity.isInvisible()
			&& Targets.reachDistance(player.getEyePosition(), entity) <= range.get()
			&& (throughWalls.isOn() || player.hasLineOfSight(entity));
	}

	/** Das Ziel mit dem kleinsten Winkel zum Fadenkreuz, das in Reichweite und im FOV liegt. */
	private LivingEntity findTarget(LocalPlayer player) {
		LivingEntity best = null;
		float bestAngle = fov.getFloat() / 2f;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || living == player || player.distanceToSqr(living) > 400) {
				continue;
			}
			float angle = angleTo(player, living);
			if (angle <= bestAngle && isValid(player, living)) {
				bestAngle = angle;
				best = living;
			}
		}
		return best;
	}
}
