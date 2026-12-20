package dev.phantom.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Nachrichten im Chat, die nur du siehst. Die Texte werden übersetzt, %s steht für die Werte dahinter. */
public final class Chat {
	private Chat() {
	}

	public static Component prefixed(String text, Object... values) {
		return Component.literal("\u00a75[Phantom Client] \u00a7r" + Lang.tr(text, values));
	}

	public static void info(String text, Object... values) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui == null) {
			return;
		}
		mc.gui.getChat().addClientSystemMessage(prefixed(text, values));
	}
}
