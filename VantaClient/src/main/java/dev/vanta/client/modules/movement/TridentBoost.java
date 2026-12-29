package dev.vanta.client.modules.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.NumberSetting;

/**
 * Mehr Schwung beim Start mit einem Sog-Dreizack.
 *
 * Der {@code TridentItemMixin} ruft {@link #boost} genau dort auf, wo Minecraft dem Spieler den Schwung gibt. Das
 * passiert einmal pro Start, danach fliegt man ganz normal weiter.
 */
public class TridentBoost extends Module {
	public final NumberSetting horizontal = add(new NumberSetting("Horizontal",
		"Schwung zur Seite (1 = wie normal).", 1.3, 1.0, 3.0, 0.1).suffix("x"));
	public final NumberSetting vertical = add(new NumberSetting("Vertikal",
		"Schwung nach oben und unten (1 = wie normal).", 1.3, 1.0, 3.0, 0.1).suffix("x"));
	public final BoolSetting onlyElytra = add(new BoolSetting("Nur mit Elytra",
		"Nur verstärken, wenn du eine Elytra trägst.", false));
	public final NumberSetting maxSpeed = add(new NumberSetting("Höchsttempo",
		"Schneller macht dich der Boost nicht, damit du nicht in ungeladene Chunks fliegst (20 Blöcke/s sind 1 Block pro Tick).",
		80, 40, 160, 5).suffix(" Blöcke/s"));

	/** So viele Ticks Flug müssen vor dir schon geladen sein, sonst bleibt es beim normalen Schwung. */
	private static final int LOADED_TICKS = 20;

	public TridentBoost() {
		super("TridentBoost", "Mit einem Sog-Dreizack weiter und schneller fliegen.", Category.MOVEMENT);
	}

	/** Vom Mixin: Schwung, den Minecraft gleich dazugibt. Zurück kommt der verstärkte. */
	public Vec3 boost(LocalPlayer player, Vec3 push) {
		if (!isEnabled()
			|| onlyElytra.isOn() && !player.getItemBySlot(EquipmentSlot.CHEST).has(DataComponents.GLIDER)) {
			return push;
		}
		Vec3 before = player.getDeltaMovement();
		Vec3 normal = before.add(push);
		Vec3 boosted = before.add(push.x * horizontal.get(), push.y * vertical.get(), push.z * horizontal.get());
		// Nie langsamer als ohne das Modul
		double limit = Math.max(maxSpeed.get() / 20.0, normal.length());
		if (boosted.length() > limit) {
			boosted = boosted.scale(limit / boosted.length());
		}
		int x = Mth.floor(player.getX() + boosted.x * LOADED_TICKS) >> 4;
		int z = Mth.floor(player.getZ() + boosted.z * LOADED_TICKS) >> 4;
		if (!mc.level.getChunkSource().hasChunk(x, z)) {
			return push;
		}
		return boosted.subtract(before);
	}
}
