package dev.vanta.client.packs;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import dev.vanta.client.VantaClient;

/** Xaeros Minimap ein- und ausblenden. Der Mod kann fehlen, deshalb geht alles über Reflection. */
public final class XaeroMinimap {
	private XaeroMinimap() {
	}

	public static boolean isLoaded() {
		return FabricLoader.getInstance().isModLoaded("xaerominimap");
	}

	/** @return null, wenn sich das nicht lesen lässt */
	public static Boolean isShown() {
		try {
			Class<?> hud = Class.forName("xaero.common.HudMod");
			Object configs = hud.getMethod("getHudConfigs").invoke(hud.getField("INSTANCE").get(null));
			Object manager = configs.getClass().getMethod("getClientConfigManager").invoke(configs);
			Object option = Class.forName("xaero.hud.minimap.common.config.option.MinimapProfiledConfigOptions")
				.getField("DISPLAY_MINIMAP").get(null);
			Class<?> type = Class.forName("xaero.lib.common.config.option.ConfigOption");
			return (Boolean) manager.getClass().getMethod("getEffective", type).invoke(manager, option);
		} catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
			return null;
		}
	}

	/** Dasselbe wie Xaeros eigene Taste "Minimap umschalten". */
	public static boolean toggle() {
		if (Minecraft.getInstance().player == null) {
			return false; // Xaero braucht dafür eine Welt
		}
		try {
			Object function = Class.forName("xaero.hud.minimap.controls.key.function.MinimapKeyMappingFunctions")
				.getField("TOGGLE_MAP").get(null);
			Class.forName("xaero.hud.controls.key.function.KeyMappingFunction").getMethod("onPress").invoke(function);
			return true;
		} catch (ReflectiveOperationException | LinkageError e) {
			VantaClient.LOGGER.warn("Xaeros Minimap ließ sich nicht umschalten", e);
			return false;
		}
	}
}
