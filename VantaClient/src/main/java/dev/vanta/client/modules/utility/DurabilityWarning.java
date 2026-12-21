package dev.vanta.client.modules.utility;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.Chat;
import dev.vanta.client.gui.Draw;
import dev.vanta.client.util.Lang;

/** Warnt, wenn Rüstung oder das Item in der Hand fast kaputt ist. */
public class DurabilityWarning extends Module {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
		EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

	public final NumberSetting threshold = add(new NumberSetting("Ab", "Warnen, wenn noch so viel Haltbarkeit übrig ist.", 10, 1, 50, 1)
		.suffix("%"));
	public final BoolSetting sound = add(new BoolSetting("Ton", "Warnton abspielen.", true));
	public final BoolSetting chat = add(new BoolSetting("Im Chat", "Warnung auch im Chat.", true));
	public final BoolSetting screen = add(new BoolSetting("Auf dem Bildschirm", "Große Warnung in der Mitte.", true));

	private final Map<EquipmentSlot, Boolean> warned = new HashMap<>();
	private String message;
	private long messageTime;

	public DurabilityWarning() {
		super("Haltbarkeits-Warnung", "Warnt, wenn Rüstung oder Werkzeug fast kaputt ist.", Category.UTILITY);
	}

	@Override
	public boolean showsInArrayList() {
		return false;
	}

	private static String slotName(EquipmentSlot slot) {
		return switch (slot) {
			case HEAD -> "Helm";
			case CHEST -> "Brustpanzer";
			case LEGS -> "Hose";
			case FEET -> "Schuhe";
			case OFFHAND -> "Nebenhand";
			default -> "Hand";
		};
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			return;
		}
		for (EquipmentSlot slot : SLOTS) {
			ItemStack stack = mc.player.getItemBySlot(slot);
			if (stack == null || stack.isEmpty() || !stack.isDamageableItem() || stack.getMaxDamage() <= 0) {
				warned.remove(slot);
				continue;
			}
			int left = stack.getMaxDamage() - stack.getDamageValue();
			int percent = Math.round(left * 100f / stack.getMaxDamage());
			boolean low = percent <= threshold.getInt();
			if (!low) {
				warned.remove(slot);
				continue;
			}
			if (Boolean.TRUE.equals(warned.get(slot))) {
				continue;
			}
			warned.put(slot, true);
			String text = Lang.tr("%s (%s) hat nur noch %s%%!", Lang.tr(slotName(slot)), stack.getHoverName().getString(), percent);
			if (chat.isOn()) {
				Chat.info("\u00a7c" + text);
			}
			if (sound.isOn()) {
				mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.6f, 1f));
			}
			message = text;
			messageTime = System.currentTimeMillis();
		}
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!screen.isOn() || message == null || System.currentTimeMillis() - messageTime > 3000) {
			return;
		}
		Font font = ClientFont.get();
		int w = font.width(message) + 12;
		int x = g.guiWidth() / 2 - w / 2;
		int y = g.guiHeight() / 2 - 40;
		Draw.box(g, x, y, w, 16);
		g.text(font, message, x + 6, y + 4, 0xFFFF8A80, true);
	}
}
