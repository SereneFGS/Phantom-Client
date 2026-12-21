package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import dev.vanta.client.VantaClient;
import dev.vanta.client.module.ModuleRunner;
import dev.vanta.client.module.Modules;
import dev.vanta.client.modules.combat.Reach;
import dev.vanta.client.modules.render.ESP;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	/** Lässt ESP-Ziele leuchten (Umriss durch Wände). */
	@ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
	private boolean vanta$glow(boolean original, Entity entity) {
		ESP esp = Modules.ENTITY_ESP;
		if (original || esp == null || !esp.usesGlow()) {
			return original;
		}
		return esp.getColor(entity) != 0;
	}

	/** Vor den echten Mausklicks: hier klicken die Module. */
	@Inject(method = "handleKeybinds()V", at = @At("HEAD"))
	private void vanta$interact(CallbackInfo ci) {
		ModuleRunner.interact();
	}

	/** Reach: Schläge, die der Server ablehnen würde, nicht ausführen. So bleibt der Angriffs-Cooldown voll. */
	@Inject(method = "startAttack()Z", at = @At("HEAD"), cancellable = true)
	private void vanta$skipTooFar(CallbackInfoReturnable<Boolean> cir) {
		if (ModuleRunner.ask(Modules.REACH, false, Reach::blocksClick)) {
			cir.setReturnValue(false);
		}
	}

	/** "Vanta Client 26.1.2 - ..." statt "Minecraft* 26.1.2 - ...". */
	@ModifyReturnValue(method = "createTitle", at = @At("RETURN"))
	private String vanta$title(String original) {
		int space = original.indexOf(' ');
		return VantaClient.NAME + (space < 0 ? "" : original.substring(space));
	}

	/** Timer: kürzere Tick-Dauer = schnelleres Spiel. */
	@ModifyReturnValue(method = "getTickTargetMillis", at = @At("RETURN"), require = 0)
	private float vanta$timer(float original) {
		return Modules.TIMER == null ? original : Modules.TIMER.modifyMspt(original);
	}
}
