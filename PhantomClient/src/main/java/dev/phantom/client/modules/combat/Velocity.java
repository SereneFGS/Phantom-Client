package dev.phantom.client.modules.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Smash;

/**
 * Verringert Rückstoß (Knockback).
 *
 * Rückstoß kommt vom Server als Paket, das deine Bewegung neu setzt (Schläge, Pfeile, Angel) oder etwas dazu addiert
 * (Explosionen, Windkugeln). Der Mixin {@code ClientPacketListenerMixin} merkt sich deine Bewegung kurz bevor
 * Minecraft das Paket anwendet und ruft danach {@link #apply} auf. Hier wird dann nur ein Teil der Änderung behalten:
 *
 * neu = vorher + (nachher - vorher) * Prozent
 *
 * Abbremsen und Windstoß nach einem eigenen Mace-Schlag sind kein Rückstoß und bleiben ganz.
 *
 * Bei 0 % bewegst du dich also einfach so weiter wie vorher.
 */
public class Velocity extends Module {
	public final NumberSetting horizontal = add(new NumberSetting("Horizontal",
		"Wie viel seitlicher Rückstoß ankommt (0 % = keiner).", 0, 0, 100, 5).suffix("%"));
	public final NumberSetting vertical = add(new NumberSetting("Vertikal",
		"Wie viel Rückstoß nach oben ankommt (0 % = keiner).", 0, 0, 100, 5).suffix("%"));
	public final BoolSetting explosions = add(new BoolSetting("Explosionen",
		"Auch Rückstoß von Kristallen, Ankern, TNT und Windkugeln verringern. Windkugel-Sprünge werden dann schwächer.",
		true));

	public Velocity() {
		super("Velocity", "Verringert den Rückstoß, wenn du getroffen wirst.", Category.COMBAT);
	}

	/** Vom Mixin: aktuelle Bewegung merken, bevor Minecraft das Paket anwendet. */
	public Vec3 capture(boolean explosion) {
		if (!isEnabled() || mc.player == null || (explosion && (!explosions.isOn() || Smash.takeWindBurst()))) {
			return null;
		}
		return mc.player.getDeltaMovement();
	}

	/** Vom Mixin: nach dem Paket nur den eingestellten Anteil der Änderung behalten. */
	public void apply(Vec3 before) {
		LocalPlayer player = mc.player;
		if (before == null || player == null || !isEnabled()) {
			return;
		}
		Vec3 after = player.getDeltaMovement();
		if (after.equals(before)) {
			return; // Das Paket war für ein anderes Wesen.
		}
		if (Smash.isBrake(after)) {
			return; // Kein Rückstoß: Nach einem Mace-Treffer bremst der Server den Fall.
		}
		double h = horizontal.get() / 100.0;
		double v = vertical.get() / 100.0;
		player.setDeltaMovement(
			before.x + (after.x - before.x) * h,
			before.y + (after.y - before.y) * v,
			before.z + (after.z - before.z) * h);
	}
}
