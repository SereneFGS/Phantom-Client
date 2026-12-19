package dev.phantom.client.modules.utility;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.NumberSetting;

/**
 * Timer: Lässt das Spiel bei dir schneller (oder langsamer) laufen.
 *
 * Minecraft rechnet normal mit 50 ms pro Tick (20 Ticks pro Sekunde). Der {@code MinecraftMixin} teilt diese Zeit
 * durch das eingestellte Tempo: Bei 2.0 dauert ein Tick nur 25 ms, also läuft bei dir alles doppelt so schnell,
 * auch deine Bewegung. Der Server rechnet weiter normal und merkt den Unterschied.
 */
public class GameTimer extends Module {
	public final NumberSetting speed = add(new NumberSetting("Tempo",
		"Wie schnell das Spiel bei dir läuft (1.0 = normal).", 1.5, 0.1, 5.0, 0.1).suffix("x"));

	public GameTimer() {
		super("Timer", "Lässt das Spiel bei dir schneller oder langsamer laufen.", Category.UTILITY);
	}

	@Override
	public String getSuffix() {
		return speed.getDisplay();
	}

	/** Vom Mixin: Millisekunden pro Tick anpassen. */
	public float modifyMspt(float mspt) {
		return isEnabled() ? (float) (mspt / speed.get()) : mspt;
	}
}
