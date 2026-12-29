package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;

import dev.vanta.client.util.Rotations;
import dev.vanta.client.module.ModuleRunner;
import dev.vanta.client.module.Modules;

/** Bewegungskorrektur: Lauftasten passend zur gedrehten Blickrichtung umrechnen, siehe {@link Rotations}. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends ClientInput {
	@Inject(method = "tick()V", at = @At("TAIL"))
	private void vanta$fixMovement(CallbackInfo ci) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || player.input != this) {
			return;
		}
		Input fixed = Rotations.fixInput(player, keyPresses);
		if (fixed != null) {
			keyPresses = fixed;
			moveVector = Rotations.moveVector(fixed);
		}
		boolean jump = ModuleRunner.ask(Modules.JUMP_RESET, false, m -> m.shouldJump(player)) || keyPresses.jump();
		// FastBridge zuerst fragen: Es zählt seine Schleich-Ticks bei jedem Aufruf herunter. Die Tasten werden vor der
		// Bewegung dieses Ticks gelesen, das Schleichen gilt also schon für sie.
		boolean bridge = ModuleRunner.ask(Modules.FAST_BRIDGE, false, m -> m.shouldSneak(player, moveVector));
		boolean sneak = keyPresses.shift() || bridge
			|| ModuleRunner.ask(Modules.SAFE_WALK, false, m -> m.shouldSneak(player));
		if (jump != keyPresses.jump() || sneak != keyPresses.shift()) {
			keyPresses = new Input(keyPresses.forward(), keyPresses.backward(), keyPresses.left(), keyPresses.right(),
				jump, sneak, keyPresses.sprint());
		}
	}
}
