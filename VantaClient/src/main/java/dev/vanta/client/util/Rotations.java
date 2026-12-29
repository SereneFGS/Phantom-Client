package dev.vanta.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import dev.vanta.client.module.Modules;

/**
 * Weiche Drehungen für alle Module, die irgendwohin zielen.
 *
 * Ein Modul ruft in jedem Tick {@link #aim} auf und sagt damit nur, wohin es schauen möchte. Gedreht wird hier, und
 * zwar wie mit einer echten Maus: sanft anfahren, sanft abbremsen, höchstens mit der eingestellten Geschwindigkeit und
 * mit einer kleinen, langsam wandernden Abweichung. Ruft das Modul nicht mehr auf, endet die Drehung weich.
 *
 * Bewegungskorrektur: Bei {@link Mode#CAMERA_FREE} und {@link Mode#SILENT} gibt es zwei Blickrichtungen, die des
 * Spielers und die "freie", die du mit der Maus steuerst. Gelaufen wird immer zur freien Richtung. Dafür werden die
 * gedrückten Tasten in jedem Tick so umgerechnet, dass sie vom Spieler aus gesehen dorthin führen.
 */
public final class Rotations {
	public enum Mode {
		/** Dreht die eigene Kamera. Die Maus bleibt gekoppelt, gelaufen wird dorthin, wo man hinschaut. */
		CAMERA,
		/** Dreht die eigene Kamera. Maus und Laufrichtung bleiben frei, danach dreht die Kamera dorthin zurück. */
		CAMERA_FREE,
		/** Nur der Server sieht die Drehung, die eigene Kamera bleibt ruhig. */
		SILENT
	}

	/** So viele Ticks gilt ein Wunsch, ohne erneuert zu werden. */
	private static final int HOLD_TICKS = 2;
	/** Bis dahin ist die Kamera wieder in der freien Richtung. */
	private static final float RETURN_SECONDS = 0.6f;

	private static LocalPlayer owner;
	private static Mode mode;
	private static int priority;
	private static int tick;
	private static int lastRequest;
	private static float targetYaw;
	private static float targetPitch;
	private static float speed;
	private static float deviation;
	/** So schnell bewegt sich das Ziel selbst, in Grad pro Sekunde. */
	private static float rateYaw;
	private static float ratePitch;
	private static boolean following;
	/** null = nicht eingreifen, sonst: darf beim Laufen gesprintet werden, obwohl man woanders hinschaut? */
	private static Boolean sprint;

	private static float velocityYaw;
	private static float velocityPitch;
	private static float returning;
	private static long lastFrame;

	private static float freeYaw;
	private static float freePitch;
	private static float appliedYaw;
	private static float appliedPitch;

	private static float silentYaw;
	private static float silentPitch;
	private static boolean inTick;
	private static float savedYaw;
	private static float savedPitch;
	private static float savedYawO;
	private static float savedPitchO;
	private static float savedYawBob;
	private static float savedPitchBob;

	/** Beginn der Spur, auf der gelaufen wird. Neu gesetzt, sobald sich die Richtung ändert. */
	private static Vec3 laneStart;
	private static float laneYaw;
	/** Von einem Modul vorgegebener Abstand zur Spur (positiv = zu weit rechts) oder NaN. */
	private static double laneError = Double.NaN;
	private static float lastMoveYaw;

	private Rotations() {
	}

	// ------------------------------------------------------------------ Schnittstelle für Module

	/**
	 * Wunsch für den nächsten Tick, muss in jedem Tick erneuert werden.
	 *
	 * @param speed höchste Drehgeschwindigkeit in Grad pro Sekunde
	 * @param deviation größte zufällige Abweichung in Grad
	 * @param priority bei mehreren Modulen gewinnt die höhere Zahl
	 */
	public static void aim(Mode wanted, float yaw, float pitch, float speed, float deviation, int priority) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		checkOwner(player);
		if (isAiming() && priority < Rotations.priority) {
			return;
		}
		float changeYaw = Mth.wrapDegrees(yaw - targetYaw);
		float changePitch = pitch - targetPitch;
		if (mode == wanted && lastRequest == tick - 1 && Math.abs(changeYaw) + Math.abs(changePitch) < 10f) {
			rateYaw = Mth.lerp(0.4f, rateYaw, changeYaw * 20f);
			ratePitch = Mth.lerp(0.4f, ratePitch, changePitch * 20f);
		} else {
			rateYaw = 0; // neues Ziel
			ratePitch = 0;
		}
		following = false;
		if (mode != wanted) {
			start(player, wanted);
		}
		Rotations.priority = priority;
		Rotations.speed = Math.max(20f, speed);
		Rotations.deviation = deviation;
		targetYaw = yaw;
		targetPitch = Mth.clamp(pitch, -90f, 90f);
		lastRequest = tick;
		returning = 0;
		sprint = null;
		laneError = Double.NaN;
	}

	/** Nach {@link #aim}: Spur vorgeben, error = wie weit man gerade zu weit rechts läuft. */
	public static void setLane(double error) {
		laneError = error;
	}

	/** Nach {@link #aim}: Das Ziel bewegt sich. Der Blick eilt so weit voraus, dass er nicht hinterherhinkt. */
	public static void follow() {
		following = true;
	}

	/** Nach {@link #aim}: Sprinten unabhängig von der Blickrichtung erlauben oder ganz verhindern. */
	public static void setSprint(boolean allowed) {
		sprint = allowed;
	}

	/** Zielt gerade ein Modul (und wird nicht nur zurückgedreht)? */
	public static boolean isAiming() {
		return mode != null && tick - lastRequest < HOLD_TICKS;
	}

	/** Blickrichtung, die der Server sieht. Danach richtet sich, was wirklich getroffen wird. */
	public static float serverYaw() {
		LocalPlayer player = Minecraft.getInstance().player;
		return mode == Mode.SILENT || player == null ? silentYaw : player.getYRot();
	}

	public static float serverPitch() {
		LocalPlayer player = Minecraft.getInstance().player;
		return mode == Mode.SILENT || player == null ? silentPitch : player.getXRot();
	}

	/** Blickrichtung, die du mit der Maus steuerst. */
	public static float freeYaw() {
		if (mode == Mode.CAMERA_FREE) {
			return freeYaw;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		return inTick ? savedYaw : player == null ? 0 : player.getYRot();
	}

	/** Winkel zwischen der Blickrichtung, die der Server sieht, und diesem Ziel. */
	public static float angleTo(float yaw, float pitch) {
		double dot = direction(serverYaw(), serverPitch()).dot(direction(yaw, pitch));
		return (float) Math.toDegrees(Math.acos(Mth.clamp(dot, -1.0, 1.0)));
	}

	public static Vec3 direction(float yaw, float pitch) {
		double y = Math.toRadians(yaw);
		double p = Math.toRadians(pitch);
		return new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
	}

	public static float yawTo(Vec3 from, Vec3 to) {
		return (float) Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
	}

	public static float pitchTo(Vec3 from, Vec3 to) {
		double dx = to.x - from.x;
		double dz = to.z - from.z;
		return (float) -Math.toDegrees(Math.atan2(to.y - from.y, Math.sqrt(dx * dx + dz * dz)));
	}

	/** Waagerechte Laufrichtung (Länge 1) oder null, wenn keine Lauftaste gedrückt ist. */
	public static Vec3 moveDirection() {
		return isMoving() ? direction(moveYaw(), 0) : null;
	}

	/** Wird gerade eine Lauftaste gedrückt? */
	public static boolean isMoving() {
		if (Modules.FREECAM.isActive()) {
			return false; // die Tasten steuern gerade nur die Kamera
		}
		Options options = Minecraft.getInstance().options;
		return options.keyUp.isDown() != options.keyDown.isDown() || options.keyLeft.isDown() != options.keyRight.isDown();
	}

	/** Richtung, in die du mit deinen Tasten laufen willst. Ohne Taste: die freie Blickrichtung. */
	public static float moveYaw() {
		Options options = Minecraft.getInstance().options;
		int forward = (options.keyUp.isDown() ? 1 : 0) - (options.keyDown.isDown() ? 1 : 0);
		int left = (options.keyLeft.isDown() ? 1 : 0) - (options.keyRight.isDown() ? 1 : 0);
		return freeYaw() - (float) Math.toDegrees(Math.atan2(left, forward));
	}

	// ------------------------------------------------------------------ Drehen

	private static void checkOwner(LocalPlayer player) {
		if (owner != player) {
			// Neue Welt, Respawn oder Serverwechsel
			owner = player;
			mode = null;
			inTick = false;
		}
	}

	private static void start(LocalPlayer player, Mode wanted) {
		if (mode == Mode.CAMERA_FREE && wanted == Mode.SILENT) {
			silentYaw = player.getYRot();
			silentPitch = player.getXRot();
			setCamera(player, freeYaw, freePitch);
		} else if (wanted == Mode.SILENT) {
			silentYaw = player.getYRot();
			silentPitch = player.getXRot();
		} else if (mode != Mode.CAMERA_FREE) {
			freeYaw = player.getYRot();
			freePitch = player.getXRot();
		}
		if (mode == null) {
			velocityYaw = 0;
			velocityPitch = 0;
		}
		appliedYaw = player.getYRot();
		appliedPitch = player.getXRot();
		laneStart = null;
		mode = wanted;
	}

	/** Zähler der Client-Ticks. */
	public static int ticks() {
		return tick;
	}

	/** Am Ende jedes Client-Ticks, bevor die Module an der Reihe sind. */
	public static void tick() {
		tick++;
	}

	/** In jedem Bild nach der Mausbewegung: dreht die eigene Kamera ein Stück weiter. */
	public static void frame() {
		long now = System.nanoTime();
		float seconds = Math.min(0.1f, (now - lastFrame) / 1.0E9f);
		lastFrame = now;
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			mode = null;
			return;
		}
		checkOwner(player);
		if (mode == null || mode == Mode.SILENT || seconds <= 0) {
			return;
		}
		if (mode == Mode.CAMERA_FREE
			&& (Math.abs(player.getYRot() - appliedYaw) > 0.01f || Math.abs(player.getXRot() - appliedPitch) > 0.01f)) {
			// Der Server hat den Spieler gedreht (z. B. beim Teleport)
			freeYaw = player.getYRot();
			freePitch = player.getXRot();
		}
		boolean aiming = isAiming();
		if (!aiming && mode == Mode.CAMERA) {
			mode = null;
			return;
		}
		float[] next = step(player.getYRot(), player.getXRot(), aiming, freeYaw, freePitch, seconds);
		if (next == null) {
			setCamera(player, freeYaw, freePitch);
			mode = null;
		} else {
			setCamera(player, next[0], next[1]);
		}
	}

	/** Nächste Blickrichtung oder null, wenn die Rückdrehung fertig ist. */
	private static float[] step(float yaw, float pitch, boolean aiming, float homeYaw, float homePitch, float seconds) {
		// In kleinen Schritten rechnen. Ein ganzer Tick auf einmal würde die Feder stark ausbremsen
		int parts = Math.max(1, (int) Math.ceil(seconds / 0.011f));
		float[] result = {yaw, pitch};
		for (int i = 0; i < parts && result != null; i++) {
			result = smallStep(result[0], result[1], aiming, homeYaw, homePitch, seconds / parts);
		}
		return result;
	}

	private static float[] smallStep(float yaw, float pitch, boolean aiming, float homeYaw, float homePitch, float seconds) {
		float smooth = 36f / speed;
		float limit = speed;
		float toYaw;
		float toPitch;
		if (aiming) {
			double t = System.nanoTime() / 1.0E9;
			// Eine gedämpfte Feder läuft einem bewegten Ziel genau um smooth Sekunden hinterher
			float lead = following ? smooth : 0;
			toYaw = targetYaw + rateYaw * lead + deviation * wander(t, 0);
			toPitch = Mth.clamp(targetPitch + ratePitch * lead + deviation * 0.25f * wander(t, 17), -90f, 90f);
		} else {
			returning += seconds;
			float left = 1f - returning / RETURN_SECONDS;
			if (left <= 0 || Math.abs(Mth.wrapDegrees(homeYaw - yaw)) + Math.abs(homePitch - pitch) < 0.2f) {
				return null;
			}
			toYaw = homeYaw;
			toPitch = homePitch;
			// Zum Ende hin immer direkter, damit die Kamera auch bei bewegter Maus ankommt
			smooth = Math.min(smooth, 0.1f) * left;
			limit = Math.max(speed, 720f) / Math.max(0.05f, left);
		}
		float[] y = damp(Mth.wrapDegrees(toYaw - yaw), velocityYaw, smooth, limit, seconds);
		float[] p = damp(toPitch - pitch, velocityPitch, smooth, limit, seconds);
		velocityYaw = y[1];
		velocityPitch = p[1];
		return new float[]{yaw + y[0], Mth.clamp(pitch + p[0], -90f, 90f)};
	}

	/**
	 * Gedämpfte Feder: beschleunigt und bremst weich, ohne über das Ziel hinauszuschwingen.
	 * Ergebnis: Änderung in diesem Schritt und neue Geschwindigkeit.
	 */
	private static float[] damp(float distance, float velocity, float smoothTime, float maxSpeed, float seconds) {
		float smooth = Math.max(0.001f, smoothTime);
		float omega = 2f / smooth;
		float x = omega * seconds;
		float decay = 1f / (1f + x + 0.48f * x * x + 0.235f * x * x * x);
		float change = Mth.clamp(-distance, -maxSpeed * smooth, maxSpeed * smooth);
		float temp = (velocity + omega * change) * seconds;
		float nextVelocity = (velocity - omega * temp) * decay;
		float move = -change + (change + temp) * decay;
		if (distance > 0 == move > distance) {
			return new float[]{distance, 0};
		}
		return new float[]{move, nextVelocity};
	}

	/** Langsame, unregelmäßige Schwankung zwischen -1 und 1, wie eine nicht ganz ruhige Hand. */
	private static float wander(double t, double phase) {
		return (float) (Math.sin(t * 1.7 + phase) * 0.5 + Math.sin(t * 2.9 + phase * 2.3) * 0.3
			+ Math.sin(t * 5.3 + phase * 0.7) * 0.2);
	}

	private static void setCamera(LocalPlayer player, float yaw, float pitch) {
		player.yRotO += yaw - player.getYRot();
		player.xRotO += pitch - player.getXRot();
		player.setYRot(yaw);
		player.setXRot(pitch);
		appliedYaw = yaw;
		appliedPitch = pitch;
	}

	/** Mausbewegung. true = sie dreht nur die freie Richtung, nicht den Spieler. */
	public static boolean captureMouse(double deltaYaw, double deltaPitch) {
		if (mode != Mode.CAMERA_FREE) {
			return false;
		}
		freeYaw += (float) deltaYaw * 0.15f;
		freePitch = Mth.clamp(freePitch + (float) deltaPitch * 0.15f, -90f, 90f);
		return true;
	}

	// ------------------------------------------------------------------ Silent: nur während des Spieler-Ticks

	/** Vor dem Spieler-Tick: Bewegung und Pakete benutzen die Silent-Blickrichtung. */
	public static void beginPlayerTick(LocalPlayer player) {
		checkOwner(player);
		if (mode != Mode.SILENT || inTick) {
			return;
		}
		savedYaw = player.getYRot();
		savedPitch = player.getXRot();
		float[] next = step(silentYaw, silentPitch, isAiming(), savedYaw, savedPitch, 0.05f);
		if (next == null) {
			mode = null;
			return;
		}
		silentYaw = next[0];
		silentPitch = next[1];
		savedYawO = player.yRotO;
		savedPitchO = player.xRotO;
		savedYawBob = player.yBob;
		savedPitchBob = player.xBob;
		player.setYRot(silentYaw);
		player.setXRot(silentPitch);
		inTick = true;
	}

	public static void endPlayerTick(LocalPlayer player) {
		if (!inTick || owner != player) {
			return;
		}
		inTick = false;
		player.setYRot(savedYaw);
		player.setXRot(savedPitch);
		player.yRotO = savedYawO;
		player.xRotO = savedPitchO;
		// Die Hand soll der eigenen Kamera folgen, nicht der unsichtbaren Drehung
		player.yBobO = savedYawBob;
		player.xBobO = savedPitchBob;
		player.yBob = savedYawBob + (savedYaw - savedYawBob) * 0.5f;
		player.xBob = savedPitchBob + (savedPitch - savedPitchBob) * 0.5f;
	}

	// ------------------------------------------------------------------ Bewegungskorrektur

	/** Läuft man gerade in eine andere Richtung, als der Spieler schaut? */
	public static boolean fixesMovement() {
		return mode == Mode.CAMERA_FREE || inTick;
	}

	/**
	 * Rechnet die Lauftasten um: gesucht ist die Tasten-Kombination, die vom Blick des Spielers aus am besten zur
	 * gewünschten Richtung führt. Es gibt nur acht davon. Deshalb merkt sich die Korrektur die
	 * Spur und lenkt gegen, sobald man seitlich davon abkommt. So läuft man im Schnitt genau geradeaus.
	 *
	 * @return neue Tasten oder null, wenn nichts zu ändern ist
	 */
	public static Input fixInput(LocalPlayer player, Input keys) {
		int forward = (keys.forward() ? 1 : 0) - (keys.backward() ? 1 : 0);
		int left = (keys.left() ? 1 : 0) - (keys.right() ? 1 : 0);
		if (!fixesMovement() || forward == 0 && left == 0) {
			laneStart = null;
			return null;
		}
		float wantedYaw = freeYaw() - (float) Math.toDegrees(Math.atan2(left, forward));
		Vec3 right = direction(wantedYaw + 90f, 0);
		double error = laneStart == null ? 0 : player.position().subtract(laneStart).multiply(1, 0, 1).dot(right);
		if (laneStart == null || Math.abs(Mth.wrapDegrees(wantedYaw - laneYaw)) > 3f || Math.abs(error) > 1.0) {
			laneStart = player.position();
			laneYaw = wantedYaw;
			error = 0;
		}
		if (!Double.isNaN(laneError) && isAiming()) {
			error = laneError;
		}
		Vec3 wanted = direction(wantedYaw, 0).subtract(right.scale(Mth.clamp(error * 3, -1.0, 1.0)));
		double best = Double.NEGATIVE_INFINITY;
		int bestForward = 0;
		int bestLeft = 0;
		for (int f = -1; f <= 1; f++) {
			for (int l = -1; l <= 1; l++) {
				if (f == 0 && l == 0) {
					continue;
				}
				Vec3 dir = direction(player.getYRot() - (float) Math.toDegrees(Math.atan2(l, f)), 0);
				double score = dir.dot(wanted);
				if (score > best) {
					best = score;
					bestForward = f;
					bestLeft = l;
				}
			}
		}
		return new Input(bestForward > 0, bestForward < 0, bestLeft > 0, bestLeft < 0, keys.jump(), keys.shift(),
			keys.sprint());
	}

	public static Vec2 moveVector(Input keys) {
		float forward = (keys.forward() ? 1 : 0) - (keys.backward() ? 1 : 0);
		float left = (keys.left() ? 1 : 0) - (keys.right() ? 1 : 0);
		return new Vec2(left, forward).normalized();
	}

	/** Minecraft sprintet nur vorwärts. Entscheidet mit, ob das bei gedrehtem Blick auch gilt. */
	public static boolean forwardImpulse(boolean original) {
		if (!fixesMovement() || !isAiming() || sprint == null) {
			return original || Modules.SPRINT.sprintsEverywhere();
		}
		return sprint && Minecraft.getInstance().options.keyUp.isDown();
	}

	/** Richtung, in die ein Sprint-Sprung Schwung gibt. */
	public static float jumpYaw(float original) {
		return fixesMovement() && isAiming() && sprint == Boolean.TRUE
			|| !fixesMovement() && Modules.SPRINT.sprintsEverywhere() ? moveYaw() : original;
	}
}
