package dev.vanta.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import dev.vanta.client.modules.client.CleanHud;

/** Nachrichten im Chat, die nur du siehst. Die Texte werden übersetzt, %s steht für die Werte dahinter. */
public final class Chat {
	private Chat() {
	}

	public static Component prefixed(String text, Object... values) {
		return Component.literal("\u00a77[\u00a7fVanta Client\u00a77] \u00a7r" + Lang.tr(text, values));
	}

	public static void info(String text, Object... values) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui == null || CleanHud.active()) {
			return;
		}
		mc.gui.getChat().addClientSystemMessage(prefixed(text, values));
	}
}
