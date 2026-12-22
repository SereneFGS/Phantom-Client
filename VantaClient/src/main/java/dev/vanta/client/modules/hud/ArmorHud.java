package dev.vanta.client.modules.hud;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Draw;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.Lang;

public class ArmorHud extends HudModule {
	public final BoolSetting mainHand = add(new BoolSetting("Hand-Items", "Auch Haupt- und Nebenhand anzeigen.", true));
	public final ModeSetting durability = add(
		new ModeSetting("Haltbarkeit", "Anzeige der Haltbarkeit.", "Prozent", "Prozent", "Zahl", "Aus"));
	public final NumberSetting warnAt = add(new NumberSetting("Warnung ab",
		"Unter so viel Haltbarkeit blinkt das Teil rot (0 = keine Warnung).", 15, 0, 50, 5).suffix("%"));
	public final BoolSetting warnCenter = add(new BoolSetting("Warnung in der Mitte",
		"Zusätzlich ein Hinweis in der Bildschirmmitte.", false)).visibleWhen(() -> warnAt.get() > 0);

	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
		EquipmentSlot.FEET};

	private final List<ItemStack> stacks = new ArrayList<>();

	public ArmorHud() {
		super("ArmorHUD", "Zeigt Rüstung und Haltbarkeit, warnt bei wenig Haltbarkeit.", 0.62, 0.92);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = ClientFont.get();
		LocalPlayer p = mc.player;
		stacks.clear();
		if (mainHand.isOn()) {
			stacks.add(p.getItemBySlot(EquipmentSlot.MAINHAND));
		}
		for (EquipmentSlot slot : ARMOR) {
			stacks.add(p.getItemBySlot(slot));
		}
		if (mainHand.isOn()) {
			stacks.add(p.getItemBySlot(EquipmentSlot.OFFHAND));
		}
		stacks.removeIf(ItemStack::isEmpty);

		int slotW = 20;
		int w = Math.max(20, stacks.size() * slotW);
		int h = durability.is("Aus") ? 18 : 28;
		width = w + 4;
		height = h + 4;
		if (stacks.isEmpty()) {
			return;
		}

		boolean blink = (System.currentTimeMillis() / 400) % 2 == 0;
		boolean anyLow = false;
		int px = x + 2;
		int py = y + 2;
		for (ItemStack stack : stacks) {
			float pct = 1f;
			int left = 0;
			if (stack.isDamageableItem()) {
				int max = stack.getMaxDamage();
				left = max - stack.getDamageValue();
				pct = max > 0 ? left / (float) max : 1f;
			}
			boolean low = stack.isDamageableItem() && pct * 100 < warnAt.get();
			anyLow |= low;
			if (low && blink) {
				Draw.roundRect(g, px, py, px + 20, py + 18, 3, 0x90FF3B3B);
			}
			g.item(stack, px + 2, py + 1);
			if (!durability.is("Aus") && stack.isDamageableItem()) {
				String text = durability.is("Zahl") ? Integer.toString(left) : Math.round(pct * 100) + "%";
				int color = Theme.mix(0xFFFF5252, 0xFF69F0AE, pct);
				int tw = font.width(text);
				g.pose().pushMatrix();
				float sc = 0.75f;
				g.pose().translate(px + 10 - tw * sc / 2f, py + 19);
				g.pose().scale(sc);
				g.text(font, text, 0, 0, color, shadow());
				g.pose().popMatrix();
			}
			px += slotW;
		}

		if (anyLow && warnCenter.isOn() && blink) {
			String warn = Lang.tr("RÜSTUNG FAST KAPUTT");
			g.pose().pushMatrix();
			g.pose().identity();
			g.text(font, warn, (g.guiWidth() - font.width(warn)) / 2, g.guiHeight() / 2 + 30, 0xFFFF5252, shadow());
			g.pose().popMatrix();
		}
	}
}
