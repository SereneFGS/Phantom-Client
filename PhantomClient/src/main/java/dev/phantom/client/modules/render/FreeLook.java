package dev.phantom.client.modules.render;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.CameraType;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/** Kamera in der dritten Person frei drehen, während du weiter geradeaus läufst. */
public class FreeLook extends Module {
	public final BoolSetting hold = add(new BoolSetting("Halten", "Nur aktiv, solange die Taste gedrückt ist.", true));
	public final NumberSetting sensitivity = add(
		new NumberSetting("Empfindlichkeit", "Wie schnell sich die Kamera dreht.", 1.0, 0.2, 3.0, 0.1).suffix("x"));

	private float yaw;
	private float pitch;
	private CameraType previous;

	public FreeLook() {
		super("FreeLook", "Kamera frei um dich drehen, während du geradeaus läufst. Standardtaste: linke Alt-Taste.",
			Category.RENDER);
		setKey(GLFW.GLFW_KEY_LEFT_ALT);
	}

	@Override
	public boolean isHoldKey() {
		return hold.isOn();
	}

	@Override
	public boolean savesState() {
		return false;
	}

	@Override
	public boolean showsInArrayList() {
		return false;
	}

	@Override
	protected boolean showsNotifications() {
		return false;
	}

	@Override
	protected void onEnable() {
		if (!inGame()) {
			previous = null;
			return;
		}
		yaw = mc.player.getYRot();
		pitch = mc.player.getXRot();
		previous = mc.options.getCameraType();
		if (previous != CameraType.THIRD_PERSON_BACK) {
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		}
	}

	@Override
	protected void onDisable() {
		if (previous != null && mc.options.getCameraType() != previous) {
			mc.options.setCameraType(previous);
		}
		previous = null;
	}

	public boolean isActive() {
		return isEnabled() && inGame() && (Modules.FREECAM == null || !Modules.FREECAM.isActive());
	}

	public void turn(double deltaYaw, double deltaPitch) {
		float s = sensitivity.getFloat();
		yaw += (float) (deltaYaw * 0.15 * s);
		pitch = Math.clamp(pitch + (float) (deltaPitch * 0.15 * s), -90f, 90f);
	}

	public float getYaw() {
		return yaw;
	}

	public float getPitch() {
		return pitch;
	}
}
