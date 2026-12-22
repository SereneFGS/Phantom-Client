package dev.vanta.client.modules.hud;

import java.util.List;

import net.minecraft.client.player.LocalPlayer;

import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.util.ClickCounter;

public class CpsHud extends LinesHud {
	public final BoolSetting left = add(new BoolSetting("Links", "Klicks der linken Maustaste zeigen.", true));
	public final BoolSetting right = add(new BoolSetting("Rechts", "Klicks der rechten Maustaste zeigen.", true));

	public CpsHud() {
		super("CPS-Anzeige", "Zeigt deine Klicks pro Sekunde, links und rechts.", 0.0, 0.36);
	}

	@Override
	protected void build(LocalPlayer player, List<String[]> out) {
		String value;
		if (left.isOn() && right.isOn()) {
			value = ClickCounter.left() + " | " + ClickCounter.right();
		} else if (right.isOn()) {
			value = Integer.toString(ClickCounter.right());
		} else {
			value = Integer.toString(ClickCounter.left());
		}
		out.add(new String[] {"CPS", value});
	}
}
