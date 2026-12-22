package dev.vanta.client.modules.hud;

import java.util.List;

import net.minecraft.client.player.LocalPlayer;

public class FpsHud extends LinesHud {
	public FpsHud() {
		super("FPS-Anzeige", "Zeigt die Bilder pro Sekunde.", 0.0, 0.30);
	}

	@Override
	protected void build(LocalPlayer player, List<String[]> out) {
		out.add(new String[] {"FPS", Integer.toString(mc.getFps())});
	}
}
