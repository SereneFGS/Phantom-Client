package dev.tryhide.client.modules.render;

import org.lwjgl.glfw.GLFW;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;

/**
 * Zoom, solange die Taste gehalten wird (Standard: C).
 */
public class Zoom extends Module {
	public final NumberSetting factor = add(new NumberSetting("Stärke", "Wie stark gezoomt wird.", 4.0, 1.5, 20.0, 0.5)
		.suffix("x"));
	public final BoolSetting scroll = add(new BoolSetting("Scrollen", "Mit dem Mausrad weiter rein/raus zoomen.", true));
	public final BoolSetting smooth = add(new BoolSetting("Weich", "Weicher Übergang beim Zoomen.", true));
	public final BoolSetting slowMouse = add(
		new BoolSetting("Maus verlangsamen", "Passt die Mausempfindlichkeit an den Zoom an.", true));

	private double scrollFactor = 1.0;
	private double current = 1.0;
	private long lastFrame = System.nanoTime();

	public Zoom() {
		super("Zoom", "Zoomt hinein, solange die Taste gehalten wird.", Category.RENDER);
		setKey(GLFW.GLFW_KEY_C);
	}

	@Override
	public boolean isHoldKey() {
		return true;
	}

	@Override
	public boolean savesState() {
		return false;
	}

	@Override
	protected boolean showsNotifications() {
		return false;
	}

	@Override
	protected void onEnable() {
		scrollFactor = 1.0;
	}

	private double target() {
		return isEnabled() ? Math.clamp(factor.get() * scrollFactor, 1.0, 50.0) : 1.0;
	}

	/** Wird pro Frame aus der Kamera aufgerufen. */
	public float modifyFov(float fov) {
		long now = System.nanoTime();
		double dt = Math.min(0.1, (now - lastFrame) / 1_000_000_000.0);
		lastFrame = now;

		double t = target();
		if (smooth.isOn()) {
			current += (t - current) * Math.min(1.0, dt * 14.0);
			if (Math.abs(current - t) < 0.001) {
				current = t;
			}
		} else {
			current = t;
		}
		return (float) (fov / current);
	}

	public double modifySensitivity(double sensitivity) {
		if (!slowMouse.isOn() || current <= 1.0001) {
			return sensitivity;
		}
		return sensitivity / current;
	}

	/** @return true, wenn das Scrollen verbraucht wurde. */
	public boolean onScroll(double amount) {
		if (!isEnabled() || !scroll.isOn() || amount == 0) {
			return false;
		}
		scrollFactor = Math.clamp(scrollFactor * (amount > 0 ? 1.15 : 1 / 1.15), 0.25, 8.0);
		return true;
	}
}
