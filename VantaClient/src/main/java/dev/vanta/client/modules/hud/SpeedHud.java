package dev.vanta.client.modules.hud;

import java.util.List;
import java.util.Locale;

import net.minecraft.client.player.LocalPlayer;

import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.util.Lang;

/** Tempo in Blöcken pro Sekunde, aus der Bewegung zwischen zwei Ticks. */
public class SpeedHud extends LinesHud {
	public final BoolSetting vertical = add(new BoolSetting("Mit Höhe", "Auch Bewegung nach oben und unten mitzählen.", false));

	private double lastX;
	private double lastY;
	private double lastZ;
	private double bps;

	public SpeedHud() {
		super("Tempo-Anzeige", "Zeigt dein Tempo in Blöcken pro Sekunde.", 0.0, 0.66);
	}

	@Override
	public void onTick() {
		LocalPlayer p = mc.player;
		if (p == null) {
			return;
		}
		double dx = p.getX() - lastX;
		double dy = vertical.isOn() ? p.getY() - lastY : 0;
		double dz = p.getZ() - lastZ;
		lastX = p.getX();
		lastY = p.getY();
		lastZ = p.getZ();
		double now = Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0;
		if (now > 200) {
			now = 0; // Teleport
		}
		bps = bps * 0.6 + now * 0.4;
	}

	@Override
	protected void build(LocalPlayer player, List<String[]> out) {
		out.add(new String[] {Lang.tr("Tempo"), String.format(Locale.ROOT, "%.2f b/s", bps)});
	}
}
