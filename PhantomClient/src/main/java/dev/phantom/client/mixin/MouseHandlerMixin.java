package dev.phantom.client.mixin;

import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;

import dev.phantom.client.module.Modules;
import dev.phantom.client.util.ClickCounter;
import dev.phantom.client.util.PvpStats;
import dev.phantom.client.util.Rotations;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	/** Freecam: Mausbewegung dreht die Kamera statt den Spieler. */
	@WrapOperation(method = "turnPlayer(D)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void phantom$turn(LocalPlayer player, double deltaYaw, double deltaPitch, Operation<Void> original) {
		if (Modules.FREECAM != null && Modules.FREECAM.isActive()) {
			Modules.FREECAM.turn(deltaYaw, deltaPitch);
			return;
		}
		if (Modules.FREE_LOOK != null && Modules.FREE_LOOK.isActive()) {
			Modules.FREE_LOOK.turn(deltaYaw, deltaPitch);
			return;
		}
		if (Rotations.captureMouse(deltaYaw, deltaPitch)) {
			return;
		}
		original.call(player, deltaYaw, deltaPitch);
	}

	/** Läuft einmal pro Bild, auch ohne Mausbewegung: weiche Drehungen der Module. */
	@Inject(method = "handleAccumulatedMovement()V", at = @At("TAIL"))
	private void phantom$rotate(CallbackInfo ci) {
		Rotations.frame();
	}

	/** Zoom: Mausempfindlichkeit anpassen. */
	@ModifyExpressionValue(method = "turnPlayer(D)V",
		at = @At(value = "INVOKE", target = "Ljava/lang/Double;doubleValue()D"))
	private double phantom$sensitivity(double original) {
		if (Modules.ZOOM == null) {
			return original;
		}
		return Modules.ZOOM.modifySensitivity(original);
	}

	/** Zoom: Mausrad verändert die Zoomstärke statt den Hotbar-Slot. */
	@Inject(method = "onScroll(JDD)V", at = @At("HEAD"), cancellable = true)
	private void phantom$scroll(long window, double horizontal, double vertical, CallbackInfo ci) {
		if (Modules.ZOOM == null || Minecraft.getInstance().screen != null) {
			return;
		}
		if (Modules.ZOOM.onScroll(vertical)) {
			ci.cancel();
		}
	}

	/** CPS-Zähler. */
	@Inject(method = "onButton(JLnet/minecraft/client/input/MouseButtonInfo;I)V", at = @At("HEAD"))
	private void phantom$button(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
		if (action == GLFW.GLFW_PRESS && Minecraft.getInstance().screen == null) {
			ClickCounter.click(info.button());
			if (info.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
				PvpStats.onLeftClick();
			}
		}
	}
}
