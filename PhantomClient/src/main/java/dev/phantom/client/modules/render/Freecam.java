package dev.phantom.client.modules.render;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ColorSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Löst die Kamera vom Spieler. Der Spieler bleibt stehen, die Kamera fliegt frei.
 */
public class Freecam extends Module {
	public final NumberSetting speed = add(new NumberSetting("Tempo", "Fluggeschwindigkeit der Kamera.", 1.0, 0.1, 5.0, 0.1));
	public final NumberSetting verticalSpeed = add(
		new NumberSetting("Vertikal-Tempo", "Geschwindigkeit hoch/runter (Springen/Schleichen).", 0.8, 0.1, 5.0, 0.1));
	public final BoolSetting hideHand = add(new BoolSetting("Hand ausblenden", "Blendet die eigene Hand aus.", true));
	public final BoolSetting markPlayer = add(
		new BoolSetting("Spieler markieren", "Zeigt eine Box um deinen echten Körper.", true));
	public final ColorSetting markColor = add(new ColorSetting("Markierungsfarbe", "Farbe der Box um deinen Körper.", 0xC0FFFFFF))
		.visibleWhen(markPlayer::isOn);
	public final BoolSetting disableOnDamage = add(
		new BoolSetting("Aus bei Schaden", "Schaltet Freecam aus, wenn du Schaden bekommst.", true));
	public final BoolSetting reloadChunks = add(
		new BoolSetting("Chunks neu laden", "Lädt beim Ausschalten die Chunks neu (gegen Grafikfehler).", false));

	private Vec3 pos = Vec3.ZERO;
	private Vec3 prevPos = Vec3.ZERO;
	private float yaw;
	private float pitch;
	private float lastHealth;

	public Freecam() {
		super("Freecam", "Kamera frei durch die Welt fliegen lassen, während du stehen bleibst.", Category.RENDER);
	}

	@Override
	public boolean savesState() {
		return false;
	}

	@Override
	protected void onEnable() {
		if (!inGame()) {
			setEnabledSilently(false);
			return;
		}
		Entity view = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
		pos = view.getEyePosition(1f);
		prevPos = pos;
		yaw = view.getViewYRot(1f);
		pitch = view.getViewXRot(1f);
		lastHealth = mc.player.getHealth();
	}

	@Override
	protected void onDisable() {
		if (reloadChunks.isOn() && mc.levelRenderer != null) {
			mc.levelRenderer.allChanged();
		}
	}

	/** Steuert gerade die Kamera (Eingaben gehen nicht an den Spieler). */
	public boolean isActive() {
		return isEnabled() && inGame();
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			setEnabled(false);
			return;
		}
		LocalPlayer player = mc.player;
		float health = player.getHealth();
		if (disableOnDamage.isOn() && health < lastHealth) {
			setEnabled(false);
			return;
		}
		lastHealth = health;

		prevPos = pos;
		if (mc.screen != null) {
			return;
		}

		float forward = 0;
		float strafe = 0;
		if (mc.options.keyUp.isDown()) {
			forward++;
		}
		if (mc.options.keyDown.isDown()) {
			forward--;
		}
		if (mc.options.keyLeft.isDown()) {
			strafe++;
		}
		if (mc.options.keyRight.isDown()) {
			strafe--;
		}

		double rad = yaw * Mth.DEG_TO_RAD;
		double sin = Math.sin(rad);
		double cos = Math.cos(rad);
		double dx = strafe * cos - forward * sin;
		double dz = strafe * sin + forward * cos;
		double len = Math.sqrt(dx * dx + dz * dz);
		double hSpeed = speed.get() * (mc.options.keySprint.isDown() ? 2.0 : 1.0);
		if (len > 0) {
			dx = dx / len * hSpeed;
			dz = dz / len * hSpeed;
		}

		double dy = 0;
		if (mc.options.keyJump.isDown()) {
			dy += verticalSpeed.get();
		}
		if (mc.options.keyShift.isDown()) {
			dy -= verticalSpeed.get();
		}

		pos = pos.add(dx, dy, dz);
	}

	public Vec3 getPos(float partialTicks) {
		return new Vec3(Mth.lerp(partialTicks, prevPos.x, pos.x), Mth.lerp(partialTicks, prevPos.y, pos.y),
			Mth.lerp(partialTicks, prevPos.z, pos.z));
	}

	public float getYaw() {
		return yaw;
	}

	public float getPitch() {
		return pitch;
	}

	/** Gleiche Formel wie Entity#turn. */
	public void turn(double deltaYaw, double deltaPitch) {
		yaw += (float) (deltaYaw * 0.15);
		pitch = Math.clamp(pitch + (float) (deltaPitch * 0.15), -90f, 90f);
	}

	public boolean shouldHideHand() {
		return isActive() && hideHand.isOn();
	}

	@Override
	public void onRender3D(Render3D r) {
		if (!isActive() || !markPlayer.isOn()) {
			return;
		}
		float pt = r.partialTicks();
		LocalPlayer p = mc.player;
		double x = Mth.lerp(pt, p.xOld, p.getX());
		double y = Mth.lerp(pt, p.yOld, p.getY());
		double z = Mth.lerp(pt, p.zOld, p.getZ());
		Vec3 offset = new Vec3(x - p.getX(), y - p.getY(), z - p.getZ());
		r.outlineBox(p.getBoundingBox().move(offset).inflate(0.05), markColor.getArgb(), 2f, true);
	}
}
