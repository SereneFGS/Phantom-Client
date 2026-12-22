package dev.vanta.client.modules.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.util.Lang;

/**
 * Zeigt, wie viele Totems du hast, und warnt, wenn die Nebenhand leer ist. Nachlegen musst du selbst.
 */
public class TotemHud extends HudModule {
	public final BoolSetting warning = add(
		new BoolSetting("Warnung", "Große Warnung in der Mitte, wenn kein Totem in der Nebenhand ist.", true));

	private ItemStack icon;

	public TotemHud() {
		super("Totem-Anzeige", "Anzahl deiner Totems und Warnung bei leerer Nebenhand.", 0.38, 0.92);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = ClientFont.get();
		Inventory inv = mc.player.getInventory();
		int count = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack stack = inv.getItem(i);
			if (stack.is(Items.TOTEM_OF_UNDYING)) {
				count += stack.getCount();
			}
		}
		boolean inOffhand = mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);

		String text = Integer.toString(count);
		int w = 22 + font.width(text) + 6;
		int h = 20;
		int accent = count == 0 ? 0xFFFF5252 : inOffhand ? 0xFF69F0AE : 0xFFFFD740;
		panel(g, x + 2, y + 2, w, h);
		if (icon == null) {
			icon = new ItemStack(Items.TOTEM_OF_UNDYING);
		}
		g.item(icon, x + 4, y + 4);
		g.text(font, text, x + 24, y + 8, accent, shadow());
		width = w + 4;
		height = h + 4;

		if (warning.isOn() && !inOffhand && count > 0) {
			boolean blink = (System.currentTimeMillis() / 400) % 2 == 0;
			if (blink) {
				String warn = Lang.tr("KEIN TOTEM IN DER NEBENHAND");
				int sw = g.guiWidth();
				int sh = g.guiHeight();
				// In der Bildschirmmitte, unabhängig von der Größe des Elements
				g.pose().pushMatrix();
				g.pose().identity();
				g.text(font, warn, (sw - font.width(warn)) / 2, sh / 2 + 18, 0xFFFF5252, shadow());
				g.pose().popMatrix();
			}
		}
	}
}
