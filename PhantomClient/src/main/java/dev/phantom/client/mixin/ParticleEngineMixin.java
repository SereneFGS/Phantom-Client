package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;

import dev.phantom.client.module.ModuleRunner;
import dev.phantom.client.module.Modules;

/** Partikel-Modul: ausgewählte Partikelarten gar nicht erst erzeugen. */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
	@Inject(method = "createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;",
		at = @At("HEAD"), cancellable = true)
	private void phantom$hideParticle(ParticleOptions options, double x, double y, double z, double xa, double ya,
		double za, CallbackInfoReturnable<Particle> cir) {
		if (ModuleRunner.ask(Modules.PARTICLES, false, m -> m.shouldHide(options))) {
			cir.setReturnValue(null);
		}
	}
}
