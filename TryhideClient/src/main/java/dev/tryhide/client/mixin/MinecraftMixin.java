package dev.tryhide.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import dev.tryhide.client.module.Modules;
import dev.tryhide.client.modules.render.ESP;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	/** Lässt ESP-Ziele leuchten (Umriss durch Wände). */
	@ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
	private boolean tryhide$glow(boolean original, Entity entity) {
		ESP esp = Modules.ENTITY_ESP;
		if (original || esp == null || !esp.usesGlow()) {
			return original;
		}
		return esp.getColor(entity) != 0;
	}

	/** Timer: kürzere Tick-Dauer = schnelleres Spiel. */
	@ModifyReturnValue(method = "getTickTargetMillis", at = @At("RETURN"), require = 0)
	private float tryhide$timer(float original) {
		return Modules.TIMER == null ? original : Modules.TIMER.modifyMspt(original);
	}
}
