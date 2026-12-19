package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import dev.phantom.client.module.Modules;

@Mixin(Entity.class)
public abstract class EntityMixin {
	/** NoSlow: Seelensand und Honig bremsen nicht. */
	@Inject(method = "getBlockSpeedFactor()F", at = @At("RETURN"), cancellable = true)
	private void phantom$blockSpeed(CallbackInfoReturnable<Float> cir) {
		if (Modules.NO_SLOW == null || !Modules.NO_SLOW.isEnabled() || !Modules.NO_SLOW.blocks.isOn()) {
			return;
		}
		if ((Object) this != Minecraft.getInstance().player) {
			return;
		}
		if (cir.getReturnValueF() < 1f) {
			cir.setReturnValue(1f);
		}
	}

	/** HitBoxes: Beim Anvisieren wird die Hitbox um diesen Wert vergrößert. */
	@Inject(method = "getPickRadius()F", at = @At("RETURN"), cancellable = true, require = 0)
	private void phantom$hitBoxes(CallbackInfoReturnable<Float> cir) {
		if (Modules.HIT_BOXES == null) {
			return;
		}
		float extra = Modules.HIT_BOXES.extra((Entity) (Object) this);
		if (extra > 0f) {
			cir.setReturnValue(cir.getReturnValueF() + extra);
		}
	}
}
