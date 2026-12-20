package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import dev.phantom.client.module.ModuleRunner;
import dev.phantom.client.module.Modules;
import dev.phantom.client.modules.render.ESP;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	/** Lässt ESP-Ziele leuchten (Umriss durch Wände). */
	@ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
	private boolean phantom$glow(boolean original, Entity entity) {
		ESP esp = Modules.ENTITY_ESP;
		if (original || esp == null || !esp.usesGlow()) {
			return original;
		}
		return esp.getColor(entity) != 0;
	}

	/** Vor den echten Mausklicks: hier klicken die Module. */
	@Inject(method = "handleKeybinds()V", at = @At("HEAD"))
	private void phantom$interact(CallbackInfo ci) {
		ModuleRunner.interact();
	}

	/** Timer: kürzere Tick-Dauer = schnelleres Spiel. */
	@ModifyReturnValue(method = "getTickTargetMillis", at = @At("RETURN"), require = 0)
	private float phantom$timer(float original) {
		return Modules.TIMER == null ? original : Modules.TIMER.modifyMspt(original);
	}
}
