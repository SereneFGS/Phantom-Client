package dev.vanta.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.Vec3;

import dev.vanta.client.module.ModuleRunner;
import dev.vanta.client.module.Modules;

/** TridentBoost: der eine Schubs beim Start mit einem Sog-Dreizack, nur für den eigenen Spieler. */
@Mixin(TridentItem.class)
public abstract class TridentItemMixin {
	@WrapOperation(method = "releaseUsing",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;push(DDD)V"))
	private void vanta$tridentBoost(Player player, double x, double y, double z, Operation<Void> original) {
		Vec3 push = new Vec3(x, y, z);
		if (player instanceof LocalPlayer self && self == Minecraft.getInstance().player) {
			push = ModuleRunner.ask(Modules.TRIDENT_BOOST, push, m -> m.boost(self, new Vec3(x, y, z)));
		}
		original.call(player, push.x, push.y, push.z);
	}
}
