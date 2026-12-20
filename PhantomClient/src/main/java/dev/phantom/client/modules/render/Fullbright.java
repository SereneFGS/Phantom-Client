package dev.phantom.client.modules.render;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.NumberSetting;

public class Fullbright extends Module {
	public final NumberSetting brightness = add(new NumberSetting("Helligkeit",
		"Wie hell alles ist. 100 = wie am hellsten Tag.", 100, 20, 100, 5).suffix("%"));

	public Fullbright() {
		super("Fullbright", "Macht alles taghell, auch in Höhlen und nachts.", Category.RENDER);
	}

	/** Helligkeit als Farbwert von 0 bis 255. */
	public int level() {
		return Math.round(brightness.getFloat() * 2.55f);
	}
}
