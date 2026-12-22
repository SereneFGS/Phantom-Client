package dev.vanta.client.modules.hud;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;

import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.util.Lang;

public class ClockHud extends LinesHud {
	private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("HH:mm");
	private static final DateTimeFormatter LONG = DateTimeFormatter.ofPattern("HH:mm:ss");

	public final BoolSetting time = add(new BoolSetting("Uhrzeit", "Die Uhrzeit deines Computers.", true));
	public final BoolSetting seconds = add(new BoolSetting("Sekunden", "Uhrzeit mit Sekunden.", false))
		.visibleWhen(time::isOn);
	public final BoolSetting server = add(new BoolSetting("Server-IP", "Adresse des Servers, auf dem du spielst.", true));

	public ClockHud() {
		super("Uhrzeit & Server", "Zeigt die Uhrzeit und die Server-IP.", 0.0, 0.72);
	}

	@Override
	protected void build(LocalPlayer player, List<String[]> out) {
		if (time.isOn()) {
			out.add(new String[] {Lang.tr("Uhrzeit"), LocalTime.now().format(seconds.isOn() ? LONG : SHORT)});
		}
		if (server.isOn()) {
			ServerData data = mc.getCurrentServer();
			String ip = data != null && data.ip != null ? data.ip : Lang.tr("Einzelspieler");
			out.add(new String[] {"Server", ip});
		}
	}
}
