package dev.vanta.client.modules.render;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;

/** Schaltet allen Nebel aus: Sichtweiten-Nebel, Wasser, Lava, Nether, Pulverschnee. Logik im FogRendererMixin. */
public class NoFog extends Module {
	public NoFog() {
		super("Kein Nebel", "Kein Nebel mehr, auch nicht unter Wasser, in Lava oder im Nether.", Category.RENDER);
	}
}
