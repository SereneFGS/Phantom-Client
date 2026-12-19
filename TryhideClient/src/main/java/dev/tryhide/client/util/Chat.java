package dev.tryhide.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Nachrichten im Chat, die nur du siehst. */
public final class Chat {
	private Chat() {
	}

	public static Component prefixed(String text) {
		return Component.literal("\u00a75[Tryhide] \u00a7r" + text);
	}

	public static void info(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui == null) {
			return;
		}
		mc.gui.getChat().addClientSystemMessage(prefixed(text));
	}
}
