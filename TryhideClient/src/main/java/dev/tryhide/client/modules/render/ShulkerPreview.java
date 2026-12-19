package dev.tryhide.client.modules.render;

import java.util.Arrays;
import java.util.List;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.render.ShulkerTooltip;
import dev.tryhide.client.setting.BoolSetting;

/** Zeigt den Inhalt einer Shulkerkiste als Raster im Tooltip. */
public class ShulkerPreview extends Module {
	private static final int DEFAULT_SHULKER = 0x976997;

	public final BoolSetting tint = add(new BoolSetting("Kistenfarbe",
		"Hintergrund in der Farbe der Shulkerkiste.", true));
	public final BoolSetting counts = add(new BoolSetting("Anzahl zeigen", "Stapelgröße an den Items anzeigen.", true));

	public ShulkerPreview() {
		super("Shulker-Vorschau", "Zeigt den Inhalt von Shulkerkisten als Raster, wenn du mit der Maus drüberfährst.",
			Category.RENDER);
	}

	@Override
	public boolean showsInArrayList() {
		return false;
	}

	/** Tooltip-Bild für das Item oder null, wenn es keine gefüllte Shulkerkiste ist. */
	public TooltipComponent preview(ItemStack stack) {
		if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)
			|| !(blockItem.getBlock() instanceof ShulkerBoxBlock shulker)) {
			return null;
		}
		ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
		if (contents == null || !contents.nonEmptyItems().iterator().hasNext()) {
			return null;
		}
		ItemStack[] items = new ItemStack[27];
		Arrays.fill(items, ItemStack.EMPTY);
		List<ItemStack> list = contents.allItemsCopyStream().toList();
		for (int i = 0; i < list.size() && i < items.length; i++) {
			items[i] = list.get(i);
		}
		int rgb = 0x5A5A66;
		if (tint.isOn()) {
			var dye = shulker.getColor();
			rgb = dye == null ? DEFAULT_SHULKER : dye.getTextureDiffuseColor() & 0xFFFFFF;
		}
		return new ShulkerTooltip.Data(items, rgb, counts.isOn());
	}
}
