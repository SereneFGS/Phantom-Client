package dev.vanta.client.render;

import net.minecraft.world.entity.Entity;

import dev.vanta.client.module.ModuleRunner;
import dev.vanta.client.module.Modules;

/**
 * Welche Wesen Minecraft zeichnen muss, obwohl es sie sonst weglässt: hinter verdeckten Chunk-Abschnitten oder weiter
 * weg als die Entity-Sichtweite. Glow und Chams hängen am gezeichneten Körper und fehlten dort sonst.
 */
public final class SeenThroughWalls {
	private SeenThroughWalls() {
	}

	public static boolean contains(Entity entity) {
		return ModuleRunner.ask(Modules.ENTITY_ESP, false, m -> m.usesGlow() && m.isTarget(entity))
			|| ModuleRunner.ask(Modules.WALLHACK, false, m -> m.isEnabled() && m.isWanted(entity));
	}
}
