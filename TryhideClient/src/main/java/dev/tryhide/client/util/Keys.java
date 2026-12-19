package dev.tryhide.client.util;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import dev.tryhide.client.mixin.KeyMappingAccessor;

/** Hilfen für Tastenbelegungen. */
public final class Keys {
	private Keys() {
	}

	/** Ist die Taste wirklich gedrückt (unabhängig davon, ob ein Menü offen ist)? */
	public static boolean isPhysicallyDown(KeyMapping mapping) {
		InputConstants.Key key = ((KeyMappingAccessor) mapping).tryhide$getKey();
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

	/** Setzt die Taste auf ihren echten Zustand zurück. */
	public static void reset(KeyMapping mapping) {
		mapping.setDown(isPhysicallyDown(mapping));
	}
}
