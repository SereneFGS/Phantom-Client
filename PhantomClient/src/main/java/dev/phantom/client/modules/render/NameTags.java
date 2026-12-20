package dev.phantom.client.modules.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.gui.Draw;
import dev.phantom.client.gui.Theme;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.modules.combat.AntiBot;
import dev.phantom.client.render.Projection;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Kompakte Schilder über Spielern: Name und Leben, darüber kleine Icons mit Rüstung und Items in den Händen.
 *
 * Die Position über dem Kopf wird mit {@link Projection} in Bildschirm-Koordinaten umgerechnet und im HUD
 * (onRender2D) gezeichnet. Deshalb sind die Schilder in jeder Entfernung gleich groß und durch Wände sichtbar. Die
 * normalen Namen blendet der {@code LivingEntityRendererMixin} aus.
 */
public class NameTags extends Module {
	private static final int HEIGHT = 11;
	private static final int ICON = 12;
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
		EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

	public final NumberSetting scale = add(
		new NumberSetting("Schildgröße", "Größe der Schilder, unabhängig von der Entfernung.", 0.8, 0.4, 2.0, 0.1).suffix("x"));
	public final NumberSetting range = add(new NumberSetting("Reichweite", "Maximale Entfernung in Blöcken.", 64, 8, 256, 8));
	public final BoolSetting health = add(new BoolSetting("Leben", "Leben (mit Absorption) als Zahl anzeigen.", true));
	public final BoolSetting items = add(new BoolSetting("Rüstung", "Rüstung und Items in den Händen anzeigen.", true));
	public final BoolSetting ping = add(new BoolSetting("Ping anzeigen", "Ping aus der Tab-Liste.", false));
	public final BoolSetting distance = add(new BoolSetting("Entfernung anzeigen", "Entfernung in Blöcken.", false));
	public final BoolSetting hideVanilla = add(new BoolSetting("Vanilla-Namen aus",
		"Die normalen Namen über Spielern ausblenden.", true));

	public NameTags() {
		super("NameTags", "Kompakte Schilder über Spielern mit Leben, Rüstung und Item in der Hand.", Category.RENDER);
	}

	/** Für den LivingEntityRendererMixin. */
	public boolean hidesVanillaName(Entity entity) {
		return isEnabled() && hideVanilla.isOn() && entity instanceof Player player && entity != mc.player
			&& !AntiBot.isBot(player);
	}

	/**
	 * Rundet die Größe so, dass ein Schriftpixel immer ganze Bildschirmpixel belegt. Sonst wird die Minecraft-Schrift
	 * beim Verkleinern unleserlich.
	 */
	private float crispScale() {
		int guiScale = Math.max(1, mc.getWindow().getGuiScale());
		return Math.max(1, Math.round(scale.getFloat() * guiScale)) / (float) guiScale;
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!inGame()) {
			return;
		}
		List<Player> players = new ArrayList<>();
		double maxSq = range.get() * range.get();
		for (Player player : mc.level.players()) {
			if (player != mc.player && !player.isSpectator() && player.isAlive()
				&& mc.player.distanceToSqr(player) <= maxSq && !AntiBot.isBot(player)) {
				players.add(player);
			}
		}
		if (players.isEmpty()) {
			return;
		}
		// Von fern nach nah, damit nahe Schilder oben liegen
		players.sort(Comparator.comparingDouble((Player p) -> mc.player.distanceToSqr(p)).reversed());

		int guiScale = Math.max(1, mc.getWindow().getGuiScale());
		float size = crispScale();
		Projection.Projector projector = Projection.create(g.guiWidth(), g.guiHeight());
		for (Player player : players) {
			Vec3 pos = player.getPosition(partialTicks);
			double[] s = projector.project(pos.x, pos.y + player.getBbHeight() + 0.3, pos.z);
			if (s == null) {
				continue;
			}
			g.pose().pushMatrix();
			// Auf ganze Bildschirmpixel legen, damit die Schrift scharf bleibt
			g.pose().translate(Math.round(s[0] * guiScale) / (float) guiScale, Math.round(s[1] * guiScale) / (float) guiScale);
			g.pose().scale(size);
			drawTag(g, player);
			g.pose().popMatrix();
			g.guiRenderState.up();
		}
	}

	private void drawTag(GuiGraphicsExtractor g, Player player) {
		Font font = mc.font;
		String name = player.getName().getString();
		String hp = health.isOn() ? Integer.toString(Math.max(1, Math.round(player.getHealth() + player.getAbsorptionAmount())))
			: "";
		String extra = extra(player);
		int w = 7 + font.width(name) + (hp.isEmpty() ? 0 : 4 + font.width(hp)) + (extra.isEmpty() ? 0 : 4 + font.width(extra));
		int x = -w / 2;
		Draw.roundRect(g, x, -HEIGHT, x + w, 0, 2, Theme.HUD_BOX);
		int textX = x + 4;
		g.text(font, name, textX, -HEIGHT + 2, Theme.TEXT, true);
		textX += font.width(name) + 4;
		if (!hp.isEmpty()) {
			g.text(font, hp, textX, -HEIGHT + 2, healthColor(player), true);
			textX += font.width(hp) + 4;
		}
		if (!extra.isEmpty()) {
			g.text(font, extra, textX, -HEIGHT + 2, Theme.TEXT_DIM, true);
		}
		if (items.isOn()) {
			drawItems(g, player);
		}
	}

	private static int healthColor(Player player) {
		float ratio = (player.getHealth() + player.getAbsorptionAmount()) / Math.max(1f, player.getMaxHealth());
		return ratio > 0.6f ? 0xFF55E36B : ratio > 0.3f ? 0xFFFFD23F : 0xFFFF5252;
	}

	private String extra(Player player) {
		StringBuilder text = new StringBuilder();
		if (ping.isOn() && mc.getConnection() != null) {
			PlayerInfo info = mc.getConnection().getPlayerInfo(player.getUUID());
			if (info != null) {
				text.append(info.getLatency()).append("ms");
			}
		}
		if (distance.isOn()) {
			text.append(text.isEmpty() ? "" : " ").append(Math.round(mc.player.distanceTo(player))).append('m');
		}
		return text.toString();
	}

	/** Haupthand, Rüstung (Kopf bis Füße) und Nebenhand als Reihe über dem Schild. */
	private static void drawItems(GuiGraphicsExtractor g, Player player) {
		List<ItemStack> stacks = new ArrayList<>();
		for (EquipmentSlot slot : SLOTS) {
			ItemStack stack = player.getItemBySlot(slot);
			if (!stack.isEmpty()) {
				stacks.add(stack);
			}
		}
		if (stacks.isEmpty()) {
			return;
		}
		int w = stacks.size() * ICON + 2;
		int x = -w / 2;
		int top = -HEIGHT - ICON - 2;
		Draw.roundRect(g, x, top, x + w, -HEIGHT - 1, 2, Theme.HUD_BOX);
		for (ItemStack stack : stacks) {
			g.pose().pushMatrix();
			g.pose().translate(x + 1, top + 0.5f);
			g.pose().scale(ICON / 16f);
			g.item(stack, 0, 0);
			g.itemDecorations(mc.font, stack, 0, 0);
			g.pose().popMatrix();
			x += ICON;
		}
	}
}
