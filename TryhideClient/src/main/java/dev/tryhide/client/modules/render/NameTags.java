package dev.tryhide.client.modules.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.render.Projection;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;

/**
 * Eigene, gut lesbare Namen über Spielern: Name, Leben, Ping, Entfernung und darüber Rüstung und Items.
 *
 * Wie bei den Waypoints wird die Position über dem Kopf mit {@link Projection} in Bildschirm-Koordinaten
 * umgerechnet und dann im HUD (onRender2D) gezeichnet. Deshalb sind die Nametags immer gleich groß und durch Wände
 * sichtbar. Die normalen Namen blendet der {@code LivingEntityRendererMixin} aus.
 */
public class NameTags extends Module {
	public final NumberSetting scale = add(new NumberSetting("Größe", "", 1.0, 0.5, 2.0, 0.1).suffix("x"));
	public final NumberSetting range = add(new NumberSetting("Reichweite", "Maximale Entfernung in Blöcken.", 64, 8, 256, 8));
	public final BoolSetting health = add(new BoolSetting("Leben", "Leben (mit Absorption) anzeigen.", true));
	public final BoolSetting ping = add(new BoolSetting("Ping", "Ping aus der Tab-Liste anzeigen.", true));
	public final BoolSetting distance = add(new BoolSetting("Entfernung", "Entfernung in Blöcken anzeigen.", true));
	public final BoolSetting items = add(new BoolSetting("Rüstung", "Rüstung und Items in den Händen anzeigen.", true));
	public final BoolSetting hideVanilla = add(new BoolSetting("Vanilla-Namen aus",
		"Die normalen Namen über Spielern ausblenden.", true));

	public NameTags() {
		super("NameTags", "Große Nametags mit Leben, Ping, Entfernung und Rüstung.", Category.RENDER);
	}

	/** Für den LivingEntityRendererMixin. */
	public boolean hidesVanillaName(Entity entity) {
		return isEnabled() && hideVanilla.isOn() && entity instanceof Player && entity != mc.player;
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!inGame()) {
			return;
		}
		Font font = mc.font;
		Projection.Projector projector = Projection.create(g.guiWidth(), g.guiHeight());
		float size = scale.getFloat();

		for (Player player : mc.level.players()) {
			if (player == mc.player || player.isSpectator() || mc.player.distanceTo(player) > range.get()) {
				continue;
			}
			Vec3 pos = player.getPosition(partialTicks);
			double[] s = projector.project(pos.x, pos.y + player.getBbHeight() + 0.45, pos.z);
			if (s == null) {
				continue;
			}

			String text = label(player);
			int boxWidth = font.width(text) + 6;
			g.pose().pushMatrix();
			g.pose().translate((float) s[0], (float) s[1]);
			g.pose().scale(size);
			g.fill(-boxWidth / 2, -12, -boxWidth / 2 + boxWidth, 0, 0xB0101014);
			g.text(font, text, -boxWidth / 2 + 3, -10, 0xFFFFFFFF, true);
			if (items.isOn()) {
				drawItems(g, player);
			}
			g.pose().popMatrix();
		}
	}

	private String label(Player player) {
		StringBuilder text = new StringBuilder(player.getName().getString());
		if (health.isOn()) {
			float hp = player.getHealth() + player.getAbsorptionAmount();
			String color = hp > 14 ? "\u00a7a" : hp > 7 ? "\u00a7e" : "\u00a7c";
			text.append(' ').append(color).append(String.format(Locale.ROOT, "%.0f", hp)).append("\u00a7f\u2764");
		}
		if (ping.isOn() && mc.getConnection() != null) {
			PlayerInfo info = mc.getConnection().getPlayerInfo(player.getUUID());
			if (info != null) {
				text.append(" \u00a77").append(info.getLatency()).append("ms");
			}
		}
		if (distance.isOn()) {
			text.append(" \u00a77").append(Math.round(mc.player.distanceTo(player))).append('m');
		}
		return text.toString();
	}

	/** Haupthand, Rüstung (Kopf bis Füße) und Nebenhand als kleine Icons über dem Namen. */
	private static void drawItems(GuiGraphicsExtractor g, Player player) {
		List<ItemStack> stacks = new ArrayList<>();
		stacks.add(player.getMainHandItem());
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
			EquipmentSlot.FEET}) {
			stacks.add(player.getItemBySlot(slot));
		}
		stacks.add(player.getOffhandItem());
		stacks.removeIf(ItemStack::isEmpty);
		int x = -stacks.size() * 16 / 2;
		for (ItemStack stack : stacks) {
			g.item(stack, x, -30);
			x += 16;
		}
	}
}
