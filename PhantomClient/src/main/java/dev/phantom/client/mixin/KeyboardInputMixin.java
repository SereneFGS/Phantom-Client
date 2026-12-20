package dev.phantom.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;

import dev.phantom.client.util.Rotations;
import dev.phantom.client.module.ModuleRunner;
import dev.phantom.client.module.Modules;

/** Bewegungskorrektur: Lauftasten passend zur gedrehten Blickrichtung umrechnen, siehe {@link Rotations}. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends ClientInput {
	@Inject(method = "tick()V", at = @At("TAIL"))
	private void phantom$fixMovement(CallbackInfo ci) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || player.input != this) {
			return;
		}
		Input fixed = Rotations.fixInput(player, keyPresses);
		if (fixed != null) {
			keyPresses = fixed;
			moveVector = Rotations.moveVector(fixed);
		}
		if (!keyPresses.shift() && ModuleRunner.ask(Modules.SAFE_WALK, false, m -> m.shouldSneak(player))) {
			keyPresses = new Input(keyPresses.forward(), keyPresses.backward(), keyPresses.left(), keyPresses.right(),
				keyPresses.jump(), true, keyPresses.sprint());
		}
	}
}
