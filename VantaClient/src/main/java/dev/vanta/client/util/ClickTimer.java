package dev.vanta.client.util;

import java.util.concurrent.ThreadLocalRandom;

import dev.vanta.client.setting.NumberSetting;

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

	/**
	 * Jeden Tick aufrufen. true = jetzt klicken.
	 *
	 * Der Rest nach einem Klick bleibt stehen. Würde er verworfen, käme man bei 12 CPS nur auf 10 (alle 2 Ticks) und bei
	 * 8 CPS nur auf 6,7 (alle 3 Ticks).
	 */
	public boolean tick() {
		if (cps <= 0) {
			cps = roll();
		}
		// Höchstens ein Klick Vorrat, sonst kommen nach einer Pause zwei Klicks auf einmal
		credit = Math.min(credit + cps / 20.0, 2.0);
		if (credit < 1.0) {
			return false;
		}
		credit = Math.min(credit - 1.0, 1.0);
		cps = roll();
		return true;
	}

	private int low() {
		return Math.min(min.getInt(), max.getInt());
	}

	private int high() {
		return Math.max(min.getInt(), max.getInt());
	}

	private double roll() {
		// Beide Grenzen eingeschlossen, sonst würde "Max CPS" nie ganz erreicht
		return low() == high() ? low() : low() + ThreadLocalRandom.current().nextDouble() * (high() - low());
	}
}
