package dev.vanta.client.modules.hud;

import java.util.List;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;

import dev.vanta.client.setting.BoolSetting;

public class PingHud extends LinesHud {
	public final BoolSetting colored = add(new BoolSetting("Farbig", "Guter Ping grün, schlechter rot.", true));

	private int latency;

	public PingHud() {
		super("Ping-Anzeige", "Zeigt die Verzögerung zum Server.", 0.0, 0.42);
	}

	@Override
	protected void build(LocalPlayer player, List<String[]> out) {
		latency = 0;
		if (mc.getConnection() != null) {
			PlayerInfo info = mc.getConnection().getPlayerInfo(player.getUUID());
			if (info != null) {
				latency = info.getLatency();
			}
		}
		out.add(new String[] {"Ping", latency + " ms"});
	}

	@Override
	protected int valueColor(int line) {
		if (!colored.isOn()) {
			return textColor();
		}
		return latency < 80 ? 0xFF69F0AE : latency < 160 ? 0xFFFFD740 : 0xFFFF5252;
	}
}
