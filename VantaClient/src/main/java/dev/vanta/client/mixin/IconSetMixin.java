package dev.vanta.client.mixin;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.List;
import java.util.stream.Stream;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.IconSet;

import net.minecraft.server.packs.resources.IoSupplier;

import dev.vanta.client.VantaClient;

/** Symbol des Spielfensters. */
@Mixin(IconSet.class)
public abstract class IconSetMixin {
	@ModifyReturnValue(method = "getStandardIcons", at = @At("RETURN"))
	private List<IoSupplier<InputStream>> vanta$icons(List<IoSupplier<InputStream>> original) {
		return Stream.of(16, 32, 64, 128, 256).map(size -> (IoSupplier<InputStream>) () -> {
			String path = "/assets/vantaclient/icons/icon_" + size + ".png";
			InputStream in = VantaClient.class.getResourceAsStream(path);
			if (in == null) {
				throw new FileNotFoundException(path);
			}
			return in;
		}).toList();
	}
}
