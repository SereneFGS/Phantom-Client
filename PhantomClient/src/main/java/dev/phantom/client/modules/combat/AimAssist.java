package dev.phantom.client.modules.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Zieht dein Fadenkreuz sanft zum Ziel, während du selbst zielst.
 *
 * Unterschied zu KillAura: AimAssist schlägt nie selbst und dreht pro Bild nur ein kleines Stück. Du behältst die
 * Kontrolle, die Maus wird nur in Richtung Ziel "gezogen".
 *
 * Ablauf pro Bild (Frame, nicht Tick, damit es flüssig aussieht):
 * 1. Ziel suchen: in Reichweite, im Sichtfeld (FOV) und mit dem kleinsten Winkel zu deinem Fadenkreuz
 * 2. Winkel zum Ziel berechnen (dieselbe Rechnung wie bei KillAura)
 * 3. Nur einen Bruchteil davon drehen. Der Bruchteil hängt von der Zeit seit dem letzten Bild ab, damit es bei 60
 *    und bei 240 FPS gleich schnell ist: Anteil = 1 - e^(-Stärke * Sekunden)
 */
public class AimAssist extends Module {
	public final NumberSetting range = add(new NumberSetting("Reichweite",
		"Maximaler Abstand zum Ziel in Blöcken.", 4.5, 1.0, 8.0, 0.1).suffix(" Bl."));
	public final NumberSetting fov = add(new NumberSetting("FOV",
		"Wie weit ein Ziel vom Fadenkreuz entfernt sein darf (Winkel in Grad).", 60, 10, 180, 5).suffix("°"));
	public final NumberSetting strength = add(new NumberSetting("Stärke",
		"Wie stark zum Ziel gezogen wird. Höher = schneller.", 5, 1, 20, 0.5));
	public final BoolSetting onlyClick = add(new BoolSetting("Nur beim Klicken",
		"Nur helfen, solange du die linke Maustaste hältst.", true));
	public final BoolSetting vertical = add(new BoolSetting("Vertikal",
		"Auch nach oben und unten nachziehen, nicht nur zur Seite.", true));
	public final BoolSetting players = add(new BoolSetting("Spieler", "Auf Spieler zielen.", true));
	public final BoolSetting monsters = add(new BoolSetting("Monster", "Auf feindliche Mobs zielen.", true));
	public final BoolSetting animals = add(new BoolSetting("Tiere", "Auf Tiere zielen.", false));
	public final BoolSetting throughWalls = add(new BoolSetting("Durch Wände",
		"Auch Ziele ohne freie Sichtlinie anvisieren.", false));

	private long lastFrameNanos;

	public AimAssist() {
		super("AimAssist", "Zieht dein Fadenkreuz sanft zum nächsten Ziel.", Category.COMBAT);
	}

	@Override
	protected void onEnable() {
		lastFrameNanos = 0;
	}

	@Override
	public String getSuffix() {
		return fov.getDisplay();
	}

	@Override
	public void onRender3D(Render3D render) {
		long now = System.nanoTime();
		float seconds = lastFrameNanos == 0 ? 0f : (now - lastFrameNanos) / 1_000_000_000f;
		lastFrameNanos = now;
		seconds = Math.min(seconds, 0.1f); // nach Rucklern nicht auf einmal herumreißen

		if (!inGame() || mc.screen != null || seconds <= 0f || !mc.player.isAlive()) {
			return;
		}
		if (onlyClick.isOn() && !mc.options.keyAttack.isDown()) {
			return;
		}
		if ((Modules.FREECAM != null && Modules.FREECAM.isActive())
			|| (Modules.FREE_LOOK != null && Modules.FREE_LOOK.isActive())) {
			return;
		}

		LocalPlayer player = mc.player;
		LivingEntity target = findTarget(player);
		if (target == null) {
			return;
		}

		float[] wanted = rotationsTo(player, target);
		float deltaYaw = Mth.wrapDegrees(wanted[0] - player.getYRot());
		float deltaPitch = vertical.isOn() ? wanted[1] - player.getXRot() : 0f;

		float share = 1f - (float) Math.exp(-strength.get() * seconds);
		// turn() ist dieselbe Methode, die Minecraft für Mausbewegungen benutzt. Sie rechnet intern mal 0,15.
		player.turn(deltaYaw * share / 0.15, deltaPitch * share / 0.15);
	}

	/** Das Ziel mit dem kleinsten Winkel zum Fadenkreuz, das in Reichweite und im FOV liegt. */
	private LivingEntity findTarget(LocalPlayer player) {
		LivingEntity best = null;
		float bestAngle = fov.get().floatValue() / 2f;
		double maxRange = range.get();

		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || living == player) {
				continue;
			}
			if (!living.isAlive() || living.isDeadOrDying() || living.isInvisible() || !isWantedType(living)) {
				continue;
			}
			if (player.distanceTo(living) > maxRange) {
				continue;
			}
			if (!throughWalls.isOn() && !player.hasLineOfSight(living)) {
				continue;
			}

			float[] rot = rotationsTo(player, living);
			float dYaw = Mth.wrapDegrees(rot[0] - player.getYRot());
			float dPitch = rot[1] - player.getXRot();
			float angle = (float) Math.sqrt(dYaw * dYaw + dPitch * dPitch);
			if (angle <= bestAngle) {
				bestAngle = angle;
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
		return false;
	}

	/** Blickrichtung (Yaw, Pitch) von deinen Augen zur Körpermitte des Ziels. */
	private static float[] rotationsTo(LocalPlayer player, Entity target) {
		double dx = target.getX() - player.getX();
		double dz = target.getZ() - player.getZ();
		double dy = target.getY() + target.getBbHeight() * 0.5 - player.getEyeY();
		float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
		return new float[] {yaw, Math.clamp(pitch, -90f, 90f)};
	}
}
