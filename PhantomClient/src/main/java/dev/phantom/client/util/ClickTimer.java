package dev.phantom.client.util;

import java.util.concurrent.ThreadLocalRandom;

import dev.phantom.client.setting.NumberSetting;

/**
 * Verteilt Klicks gleichmäßig mit einer zufälligen Rate zwischen zwei Werten.
 *
 * Jeder Tick sammelt "Klick-Guthaben" (CPS / 20). Sobald ein ganzer Klick zusammen ist, wird geklickt und die Rate neu
 * ausgelost. Weil Module einmal pro Tick laufen, sind höchstens 20 CPS möglich.
 */
public final class ClickTimer {
	private final NumberSetting min;
	private final NumberSetting max;
	private double credit;
	private double cps;

	public ClickTimer(NumberSetting min, NumberSetting max) {
		this.min = min;
		this.max = max;
	}

	public void reset() {
		credit = 0;
	}

	/** Jeden Tick aufrufen. true = jetzt klicken. */
	public boolean tick() {
		if (cps <= 0) {
			cps = roll();
		}
		credit = Math.min(credit + cps / 20.0, 1.0);
		if (credit < 1.0) {
			return false;
		}
		credit = 0;
		cps = roll();
		return true;
	}

	public String getDisplay() {
		return low() == high() ? low() + " CPS" : low() + "-" + high() + " CPS";
	}

	private int low() {
		return Math.min(min.getInt(), max.getInt());
	}

	private int high() {
		return Math.max(min.getInt(), max.getInt());
	}

	private double roll() {
		return low() == high() ? low() : ThreadLocalRandom.current().nextDouble(low(), high());
	}
}
