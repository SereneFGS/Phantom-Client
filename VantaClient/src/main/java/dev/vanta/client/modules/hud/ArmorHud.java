package dev.vanta.client.modules.hud;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ModeSetting;

public class ArmorHud extends HudModule {
	public final BoolSetting mainHand = add(new BoolSetting("Hand-Items", "Auch Haupt- und Nebenhand anzeigen.", true));
	public final ModeSetting durability = add(
		new ModeSetting("Haltbarkeit", "Anzeige der Haltbarkeit.", "Prozent", "Prozent", "Zahl", "Aus"));

	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
		EquipmentSlot.FEET};

	public ArmorHud() {
		super("ArmorHUD", "Zeigt Rüstung und Haltbarkeit.", 0.62, 0.92);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = ClientFont.get();
		LocalPlayer p = mc.player;
		List<ItemStack> stacks = new ArrayList<>();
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

		int px = x + 2;
		int py = y + 2;
		for (ItemStack stack : stacks) {
			g.item(stack, px + 2, py + 1);
			if (!durability.is("Aus") && stack.isDamageableItem()) {
				int max = stack.getMaxDamage();
				int left = max - stack.getDamageValue();
				float pct = max > 0 ? left / (float) max : 1f;
				String text = durability.is("Zahl") ? Integer.toString(left) : Math.round(pct * 100) + "%";
				int color = Theme.mix(0xFFFF5252, 0xFF69F0AE, pct);
				int tw = font.width(text);
				g.pose().pushMatrix();
				float sc = 0.75f;
				g.pose().translate(px + 10 - tw * sc / 2f, py + 19);
				g.pose().scale(sc);
				g.text(font, text, 0, 0, color, true);
				g.pose().popMatrix();
			}
			px += slotW;
		}
	}
}
