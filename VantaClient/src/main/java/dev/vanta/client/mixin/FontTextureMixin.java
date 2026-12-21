package dev.vanta.client.mixin;

import java.util.function.Supplier;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;

import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.vanta.client.VantaClient;

/** Unsere Schrift weich filtern. In voller Größe ändert das nichts, frei skalierte Texte (NameTags) bleiben glatt. */
@Mixin(FontTexture.class)
public abstract class FontTextureMixin extends AbstractTexture {
	@Inject(method = "<init>", at = @At("TAIL"))
	private void vanta$smooth(Supplier<String> label, GlyphRenderTypes renderTypes, boolean colored, CallbackInfo ci) {
		if (label.get().startsWith(VantaClient.MOD_ID + ":")) {
			sampler = RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR);
		}
	}
}
