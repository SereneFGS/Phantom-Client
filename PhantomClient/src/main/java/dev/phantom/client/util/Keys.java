package dev.phantom.client.util;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import dev.phantom.client.mixin.KeyMappingAccessor;

/** Tasten für den Spieler drücken und wieder loslassen. */
public final class Keys {
	private Keys() {
	}

	/** Ist die Taste wirklich gedrückt (unabhängig davon, ob ein Menü offen ist)? */
	public static boolean isPhysicallyDown(KeyMapping mapping) {
		InputConstants.Key key = ((KeyMappingAccessor) mapping).phantom$getKey();
		Window window = Minecraft.getInstance().getWindow();
		int code = key.getValue();
		if (code < 0) {
			return false;
		}
		if (key.getType() == InputConstants.Type.MOUSE) {
			return GLFW.glfwGetMouseButton(window.handle(), code) == GLFW.GLFW_PRESS;
		}
		return InputConstants.isKeyDown(window, code);
	}

	/**
	 * Taste halten oder loslassen. Absichtlich nicht mit setDown: Ist in den Optionen "Umschalten" statt "Halten"
	 * eingestellt, würde setDown(true) in jedem Tick zwischen an und aus wechseln.
	 */
	public static void hold(KeyMapping mapping, boolean down) {
		((KeyMappingAccessor) mapping).phantom$setHeld(down);
	}

	/** Setzt die Taste auf ihren echten Zustand zurück. */
	public static void reset(KeyMapping mapping) {
		hold(mapping, isPhysicallyDown(mapping));
	}
}
