package dev.phantom.client.modules.render;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;

public class NoRender extends Module {
	public final BoolSetting fire = add(new BoolSetting("Feuer", "Kein Feuer-Overlay, wenn du brennst.", true));
	public final BoolSetting hurtCam = add(new BoolSetting("Schaden-Wackeln", "Kein Kamera-Wackeln bei Schaden.", true));
	public final BoolSetting pumpkin = add(new BoolSetting("Kürbis", "Kein Kürbis-Overlay auf dem Kopf.", true));
	public final BoolSetting water = add(new BoolSetting("Unterwasser", "Kein Unterwasser-Overlay.", true));
	public final BoolSetting powderSnow = add(new BoolSetting("Pulverschnee", "Kein Frost-Rahmen im Pulverschnee.", true));

	public NoRender() {
		super("NoRender", "Blendet störende Overlays und Effekte aus.", Category.RENDER);
	}

	public boolean hides(BoolSetting setting) {
		return isEnabled() && setting.isOn();
	}
}
