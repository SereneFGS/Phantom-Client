package dev.vanta.client.modules.render;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.NumberSetting;

/** Feuer-Overlay im Bildschirm niedriger und durchsichtiger, siehe {@code ScreenEffectRendererMixin}. */
public class LowFire extends Module {
	public final NumberSetting height = add(new NumberSetting("Höhe",
		"So weit wird das Feuer nach unten geschoben (0 = normal).", 0.3, 0, 0.6, 0.05));
	public final NumberSetting opacity = add(new NumberSetting("Deckkraft",
		"Wie stark das Feuer zu sehen ist.", 60, 5, 100, 5).suffix("%"));
	public final BoolSetting hide = add(new BoolSetting("Ganz ausblenden",
		"Kein Feuer-Overlay mehr, wenn du brennst.", false));

	public LowFire() {
		super("Low Fire", "Feuer-Overlay im Bildschirm niedriger und durchsichtiger.", Category.RENDER);
	}

	@Override
	public boolean showsInArrayList() {
		return false;
	}

	public boolean hides() {
		return isEnabled() && hide.isOn();
	}

	/** Neue Verschiebung nach oben (Minecraft: -0.3). */
	public float offsetY(float original) {
		return isEnabled() ? original - height.getFloat() : original;
	}

	public float alpha(float original) {
		return isEnabled() ? original * opacity.getFloat() / 100f : original;
	}
}
