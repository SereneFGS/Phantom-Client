package dev.vanta.client.modules.utility;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.BoolSetting;

/** Meldet im Chat, wenn ein Spieler ein Totem verbraucht. Zählen passiert in PopTracker. */
public class PopCounter extends Module {
	public final BoolSetting own = add(new BoolSetting("Eigene Pops", "Auch deine eigenen Totems melden.", true));
	public final BoolSetting deaths = add(new BoolSetting("Tode melden", "Melden, wenn jemand nach Pops stirbt.", true));

	public PopCounter() {
		super("PopCounter", "Meldet im Chat, wie viele Totems ein Spieler verbraucht hat.", Category.UTILITY);
	}
}
