package dev.vanta.client.blocksearch;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

/** Passende Farbe für jeden Block der Block-Suche: Erze wie ihr Edelstein, alles andere wie auf einer Karte. */
public final class BlockColors {
	private BlockColors() {
	}

	/** Erze sind auf Karten grau wie Stein, deshalb eigene Farben. */
	private static final Map<String, Integer> ORES = Map.of("diamond", 0x4FE3E3, "emerald", 0x2EE05A, "gold", 0xFFD700,
		"iron", 0xE0B08A, "redstone", 0xFF2020, "lapis", 0x2850FF, "copper", 0xE07840, "coal", 0x707070, "quartz", 0xF0EAD6);
	private static final int DEFAULT = 0xFFFFFF;
	/** Dunklere Farben wären durch Wände kaum zu sehen. */
	private static final int MIN_BRIGHTNESS = 130;

	private static final Map<Block, Integer> CACHE = new ConcurrentHashMap<>();

	public static int of(Block block) {
		return CACHE.computeIfAbsent(block, BlockColors::compute);
	}

	private static int compute(Block block) {
		String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
		if (path.endsWith("_ore")) {
			for (Map.Entry<String, Integer> ore : ORES.entrySet()) {
				if (path.contains(ore.getKey())) {
					return ore.getValue();
				}
			}
		}
		int rgb = block.defaultMapColor().col & 0xFFFFFF;
		int r = rgb >> 16;
		int g = rgb >> 8 & 0xFF;
		int b = rgb & 0xFF;
		int max = Math.max(r, Math.max(g, b));
		if (max == 0) {
			return DEFAULT; // z. B. Glas
		}
		if (max >= MIN_BRIGHTNESS) {
			return rgb;
		}
		return r * MIN_BRIGHTNESS / max << 16 | g * MIN_BRIGHTNESS / max << 8 | b * MIN_BRIGHTNESS / max;
	}
}
