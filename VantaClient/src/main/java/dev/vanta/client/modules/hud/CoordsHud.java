package dev.vanta.client.modules.hud;

import java.util.List;
import java.util.Locale;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;

import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.util.Lang;

public class CoordsHud extends LinesHud {
	public final BoolSetting facing = add(new BoolSetting("Blickrichtung", "Himmelsrichtung und Grad zeigen.", true));
	public final BoolSetting biome = add(new BoolSetting("Biom", "Das Biom, in dem du stehst.", true));
	public final BoolSetting decimals = add(new BoolSetting("Nachkommastellen", "Koordinaten mit einer Nachkommastelle.", false));

	public CoordsHud() {
		super("Koordinaten", "Deine Position mit Blickrichtung und Biom.", 0.0, 0.50);
	}

	@Override
	protected void build(LocalPlayer p, List<String[]> out) {
		String format = decimals.isOn() ? "%.1f" : "%.0f";
		out.add(new String[] {"X", String.format(Locale.ROOT, format, p.getX())});
		out.add(new String[] {"Y", String.format(Locale.ROOT, format, p.getY())});
		out.add(new String[] {"Z", String.format(Locale.ROOT, format, p.getZ())});
		if (facing.isOn()) {
			float yaw = Mth.wrapDegrees(p.getYRot());
			out.add(new String[] {Lang.tr("Richtung"), facingName(yaw) + String.format(Locale.ROOT, " %.0f°", yaw)});
		}
		if (biome.isOn()) {
			Holder<Biome> holder = mc.level.getBiome(p.blockPosition());
			String name = holder.unwrapKey()
				.map(key -> Component.translatable("biome." + key.identifier().getNamespace() + "."
					+ key.identifier().getPath()).getString())
				.orElse("?");
			out.add(new String[] {Lang.tr("Biom"), name});
		}
	}

	private static String facingName(float yaw) {
		yaw = ((yaw % 360) + 360) % 360;
		if (yaw >= 315 || yaw < 45) {
			return Lang.tr("Süden (+Z)");
		}
		if (yaw < 135) {
			return Lang.tr("Westen (-X)");
		}
		if (yaw < 225) {
			return Lang.tr("Norden (-Z)");
		}
		return Lang.tr("Osten (+X)");
	}
}
