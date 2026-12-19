package dev.tryhide.client.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

import dev.tryhide.client.gui.Theme;

/** Tooltip-Raster 9x3 für die Shulker-Vorschau. */
public final class ShulkerTooltip {
	private ShulkerTooltip() {
	}

	private static final int SLOT = 18;
	private static final int PAD = 3;
	private static final int BOX_W = 9 * SLOT + PAD * 2;
	private static final int BOX_H = 3 * SLOT + PAD * 2;

	public record Data(ItemStack[] items, int rgb, boolean counts) implements TooltipComponent {
	}

	public static final class Component implements ClientTooltipComponent {
		private final Data data;

		public Component(Data data) {
			this.data = data;
		}

		@Override
		public int getHeight(Font font) {
			return BOX_H + 3;
		}

		@Override
		public int getWidth(Font font) {
			return BOX_W;
		}

		@Override
		public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor g) {
			int rgb = data.rgb();
			int bg = 0xF0000000 | (Theme.mix(0xFF000000 | rgb, 0xFF121216, 0.72f) & 0xFFFFFF);
			int border = 0xFF000000 | rgb;
			int slot = 0x50000000;
			int slotEdge = 0x30FFFFFF;

			g.fill(x, y, x + BOX_W, y + BOX_H, bg);
			g.fill(x, y, x + BOX_W, y + 1, border);
			g.fill(x, y + BOX_H - 1, x + BOX_W, y + BOX_H, border);
			g.fill(x, y, x + 1, y + BOX_H, border);
			g.fill(x + BOX_W - 1, y, x + BOX_W, y + BOX_H, border);

			ItemStack[] items = data.items();
			for (int i = 0; i < 27; i++) {
				int sx = x + PAD + (i % 9) * SLOT;
				int sy = y + PAD + (i / 9) * SLOT;
				g.fill(sx, sy, sx + SLOT - 1, sy + SLOT - 1, slot);
				g.fill(sx, sy + SLOT - 1, sx + SLOT - 1, sy + SLOT, slotEdge);
				g.fill(sx + SLOT - 1, sy, sx + SLOT, sy + SLOT, slotEdge);
				ItemStack stack = i < items.length ? items[i] : ItemStack.EMPTY;
				if (stack == null || stack.isEmpty()) {
					continue;
				}
				g.item(stack, sx + 1, sy + 1);
				if (data.counts()) {
					g.itemDecorations(font, stack, sx + 1, sy + 1, null);
				}
			}
		}
	}
}
