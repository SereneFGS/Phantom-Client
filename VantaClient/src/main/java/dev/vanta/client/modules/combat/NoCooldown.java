package dev.vanta.client.modules.combat;

import net.minecraft.client.player.LocalPlayer;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.util.Smash;

/**
 * Blendet den Angriffs-Cooldown aus oder lässt die Kampf-Module nicht mehr darauf warten.
 *
 * - Anzeige: {@code GuiMixin} zeichnet die Cooldown-Anzeige am Fadenkreuz und neben der Hotbar nicht mehr.
 * - Ignorieren: KillAura, SilentAura, TriggerBot und AutoClicker fragen vor jedem Schlag {@link #isReady} und
 * schlagen dann ohne Pause.
 *
 * Den Schaden berechnet der Server mit seinem eigenen Cooldown. Zu frühe Schläge sind dort weiterhin schwach.
 */
public class NoCooldown extends Module {
	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Anzeige: Cooldown-Anzeige ausblenden. Ignorieren: Kampf-Module warten nicht auf den Cooldown.",
		"Anzeige", "Anzeige", "Ignorieren"));

	public NoCooldown() {
		super("NoCooldown", "Blendet den Angriffs-Cooldown aus oder ignoriert ihn in Kampf-Modulen.", Category.COMBAT);
	}

	/** Für den Mixin: Cooldown-Anzeige nicht zeichnen. */
	public boolean hidesIndicator() {
		return isEnabled() && mode.is("Anzeige");
	}

	/** Darf ein Kampf-Modul jetzt schlagen? Ja, wenn der Schlag voll aufgeladen ist der Cooldown ignoriert wird oder ein Mace-Smash bereit ist. */
	public static boolean isReady(LocalPlayer player) {
		NoCooldown module = Modules.NO_COOLDOWN;
		return Smash.isReady(player) || (module != null && module.isEnabled() && module.mode.is("Ignorieren"))
			|| player.getAttackStrengthScale(0.5f) >= 1f;
	}
}
