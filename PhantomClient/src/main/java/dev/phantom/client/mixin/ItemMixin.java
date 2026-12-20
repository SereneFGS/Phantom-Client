package dev.phantom.client.mixin;

import java.util.Optional;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import dev.phantom.client.module.ModuleRunner;
import dev.phantom.client.module.Modules;

/** Shulker-Vorschau: eigenes Tooltip-Bild für gefüllte Shulkerkisten. */
@Mixin(Item.class)
public abstract class ItemMixin {
	@Inject(method = "getTooltipImage", at = @At("HEAD"), cancellable = true)
	private void phantom$shulkerPreview(ItemStack stack, CallbackInfoReturnable<Optional<TooltipComponent>> cir) {
		if (Modules.SHULKER_PREVIEW == null || !Modules.SHULKER_PREVIEW.isEnabled()) {
			return;
		}
		TooltipComponent data = ModuleRunner.ask(Modules.SHULKER_PREVIEW, null, m -> m.preview(stack));
		if (data != null) {
			cir.setReturnValue(Optional.of(data));
		}
	}
}
