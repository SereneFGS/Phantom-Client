package dev.tryhide.client.modules.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.render.Render3D;
import dev.tryhide.client.setting.ColorSetting;
import dev.tryhide.client.setting.NumberSetting;

/** Markiert 1x1-Löcher, die rundum aus Grundgestein oder Obsidian bestehen. */
public class HoleESP extends Module {
	private static final Set<String> BLAST_PROOF = Set.of("obsidian", "crying_obsidian", "reinforced_deepslate",
		"netherite_block", "ender_chest", "respawn_anchor", "ancient_debris");

	private record Hole(AABB box, boolean bedrock) {
	}

	public final NumberSetting range = add(new NumberSetting("Reichweite", "Suchradius zur Seite.", 8, 3, 16, 1).suffix("m"));
	public final NumberSetting vertical = add(new NumberSetting("Höhe", "Suchradius nach oben und unten.", 4, 1, 10, 1).suffix("m"));
	public final NumberSetting boxHeight = add(new NumberSetting("Box-Höhe", "Wie hoch die Markierung ist.", 0.2, 0.05, 1.0, 0.05));
	public final ColorSetting bedrockColor = add(new ColorSetting("Grundgestein", "Farbe für Löcher nur aus Grundgestein.",
		0xFF4CAF50));
	public final ColorSetting mixedColor = add(new ColorSetting("Obsidian", "Farbe für Löcher mit Obsidian.", 0xFFFFC107));

	private List<Hole> holes = new ArrayList<>();
	private int timer;

	public HoleESP() {
		super("HoleESP", "Markiert sichere 1x1-Löcher aus Grundgestein oder Obsidian.", Category.RENDER);
	}

	@Override
	public String getSuffix() {
		return Integer.toString(holes.size());
	}

	@Override
	protected void onDisable() {
		holes = new ArrayList<>();
	}

	/** 0 = nicht sicher, 1 = Obsidian o. Ä., 2 = Grundgestein. */
	private int safety(int x, int y, int z) {
		BlockState state = mc.level.getBlockState(new BlockPos(x, y, z));
		String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		if (path.equals("bedrock")) {
			return 2;
		}
		return BLAST_PROOF.contains(path) ? 1 : 0;
	}

	private boolean isAir(int x, int y, int z) {
		return mc.level.getBlockState(new BlockPos(x, y, z)).isAir();
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			holes = new ArrayList<>();
			return;
		}
		if (timer-- > 0) {
			return;
		}
		timer = 10;
		List<Hole> found = new ArrayList<>();
		int px = (int) Math.floor(mc.player.getX());
		int py = (int) Math.floor(mc.player.getY());
		int pz = (int) Math.floor(mc.player.getZ());
		int r = range.getInt();
		int v = vertical.getInt();
		double h = boxHeight.get();
		for (int x = px - r; x <= px + r; x++) {
			for (int z = pz - r; z <= pz + r; z++) {
				for (int y = py - v; y <= py + v; y++) {
					if (!isAir(x, y, z) || !isAir(x, y + 1, z) || !isAir(x, y + 2, z)) {
						continue;
					}
					int below = safety(x, y - 1, z);
					if (below == 0) {
						continue;
					}
					int n = safety(x, y, z - 1);
					int s = safety(x, y, z + 1);
					int e = safety(x + 1, y, z);
					int w = safety(x - 1, y, z);
					if (n == 0 || s == 0 || e == 0 || w == 0) {
						continue;
					}
					boolean bedrock = below == 2 && n == 2 && s == 2 && e == 2 && w == 2;
					found.add(new Hole(new AABB(x, y, z, x + 1, y + h, z + 1), bedrock));
				}
			}
		}
		holes = found;
	}

	@Override
	public void onRender3D(Render3D r) {
		for (Hole hole : holes) {
			int rgb = (hole.bedrock() ? bedrockColor : mixedColor).getRgb();
			r.fillBox(hole.box(), (60 << 24) | rgb, false);
			r.outlineBox(hole.box(), (220 << 24) | rgb, 1.5f, false);
		}
	}
}
