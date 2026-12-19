package dev.tryhide.client.mixin;

import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

import dev.tryhide.client.macros.MacroManager;
import dev.tryhide.client.module.Modules;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
	@Inject(method = "keyPress(JILnet/minecraft/client/input/KeyEvent;)V", at = @At("HEAD"))
	private void tryhide$onKey(long window, int action, KeyEvent event, CallbackInfo ci) {
		if (!Modules.isReady()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (action == GLFW.GLFW_PRESS) {
			if (mc.screen == null && mc.player != null) {
				Modules.onKey(event.key(), true);
				MacroManager.onKey(event.key());
			}
		} else if (action == GLFW.GLFW_RELEASE) {
			// Loslassen immer weitergeben, damit gehaltene Module (Zoom) sicher ausgehen.
			Modules.onKey(event.key(), false);
		}
	}
}
