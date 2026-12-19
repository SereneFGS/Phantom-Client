package dev.tryhide.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.tryhide.client.modules.render.FreeLook;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.module.Modules;
import dev.tryhide.client.modules.render.Freecam;
import dev.tryhide.client.render.Projection;

@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	private boolean detached;

	@Shadow
	public abstract boolean isPanoramicMode();

	@Shadow
	protected abstract void setPosition(Vec3 pos);

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Inject(method = "update(Lnet/minecraft/client/DeltaTracker;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V", shift = At.Shift.AFTER))
	private void tryhide$freecam(DeltaTracker deltaTracker, CallbackInfo ci) {
		Freecam freecam = Modules.FREECAM;
		if (freecam == null || !freecam.isActive()) {
			return;
		}
		float partialTicks = deltaTracker.getGameTimeDeltaPartialTick(true);
		detached = true;
		setPosition(freecam.getPos(partialTicks));
		if (!isPanoramicMode()) {
			setRotation(freecam.getYaw(), freecam.getPitch());
		}
	}

	@ModifyReturnValue(method = "calculateFov(F)F", at = @At("RETURN"))
	private float tryhide$zoom(float original) {
		float fov = Modules.ZOOM == null ? original : Modules.ZOOM.modifyFov(original);
		Projection.setFov(fov);
		return fov;
	}

	/** FreeLook: Kamera dreht sich frei, der Spieler schaut weiter geradeaus. */
	@WrapOperation(method = "alignWithEntity(F)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V"))
	private void tryhide$freeLook(Camera camera, float yaw, float pitch, Operation<Void> original) {
		FreeLook freeLook = Modules.FREE_LOOK;
		if (freeLook != null && freeLook.isActive()) {
			original.call(camera, freeLook.getYaw(), freeLook.getPitch());
			return;
		}
		original.call(camera, yaw, pitch);
	}
}

