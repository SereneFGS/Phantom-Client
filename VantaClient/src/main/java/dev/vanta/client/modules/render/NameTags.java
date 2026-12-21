package dev.vanta.client.modules.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.modules.combat.AntiBot;
import dev.vanta.client.render.Projection;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.gui.QuadBatch;
import dev.vanta.client.modules.client.Performance;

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
		QuadBatch batch = QuadBatch.begin();
		for (Player player : players) {
			Vec3 pos = player.getPosition(partialTicks);
			double[] s = projector.project(pos.x, pos.y + player.getBbHeight() + 0.3, pos.z);
			if (s == null) {
				continue;
			}
			if (!projector.isOnScreen(s, 200)) {
				continue;
			}
			// Auf ganze Bildschirmpixel legen, damit die Schrift scharf bleibt
			drawTag(batch, player, Math.round(s[0] * guiScale) / (float) guiScale, Math.round(s[1] * guiScale) / (float) guiScale, size);
		}
		batch.end(g);
		// Items sind eigene Elemente und kommen über die Flächen
		for (Tag tag : drawn) {
			drawItems(g, tag, size);
		}
		drawn.clear();
	}

	/** Inhalt eines Schildes. Wird nur alle paar Ticks neu gebaut (Leistung → Texte alle). */
	private static final class Tag {
		String name = "";
		String hp = "";
		String extra = "";
		int nameWidth;
		int hpWidth;
		int width;
		int hpColor;
		final List<ItemStack> stacks = new ArrayList<>();
		int updated = Integer.MIN_VALUE;
		/** Mitte der Unterkante im aktuellen Bild. */
		float x;
		float y;
	}

	private final Map<Integer, Tag> tags = new HashMap<>();
	private final List<Tag> drawn = new ArrayList<>();

	@Override
	public void onTick() {
		if (mc.level == null || mc.player == null) {
			tags.clear();
		} else if (mc.player.tickCount % 100 == 0) {
			tags.keySet().removeIf(id -> mc.level.getEntity(id) == null);
		}
	}

	@Override
	protected void onDisable() {
		tags.clear();
	}

	private Tag tag(Player player) {
		Tag tag = tags.computeIfAbsent(player.getId(), id -> new Tag());
		int age = mc.player.tickCount - tag.updated;
		if (age >= 0 && age < Performance.textTicks()) {
			return tag;
		}
		tag.updated = mc.player.tickCount;
		Font font = ClientFont.get();
		tag.name = player.getName().getString();
		tag.hp = health.isOn() ? Integer.toString(Math.max(1, Math.round(player.getHealth() + player.getAbsorptionAmount()))) : "";
		tag.hpColor = healthColor(player);
		tag.extra = extra(player);
		tag.nameWidth = font.width(tag.name);
		tag.hpWidth = font.width(tag.hp);
		tag.width = 7 + tag.nameWidth + (tag.hp.isEmpty() ? 0 : 4 + tag.hpWidth)
			+ (tag.extra.isEmpty() ? 0 : 4 + font.width(tag.extra));
		tag.stacks.clear();
		if (items.isOn()) {
			for (EquipmentSlot slot : SLOTS) {
				ItemStack stack = player.getItemBySlot(slot);
				if (!stack.isEmpty()) {
					tag.stacks.add(stack);
				}
			}
		}
		return tag;
	}

	private void drawTag(QuadBatch batch, Player player, float x, float y, float size) {
		Tag tag = tag(player);
		tag.x = x;
		tag.y = y;
		drawn.add(tag);
		int left = -tag.width / 2;
		batch.round(x + left * size, y - HEIGHT * size, x + (left + tag.width) * size, y, 2 * size, Theme.HUD_BOX);
		float textY = y + (-HEIGHT + 2) * size;
		int textX = left + 4;
		batch.text(tag.name, x + textX * size, textY, size, Theme.TEXT);
		textX += tag.nameWidth + 4;
		if (!tag.hp.isEmpty()) {
			batch.text(tag.hp, x + textX * size, textY, size, tag.hpColor);
			textX += tag.hpWidth + 4;
		}
		batch.text(tag.extra, x + textX * size, textY, size, Theme.TEXT_DIM);
		if (!tag.stacks.isEmpty()) {
			int w = tag.stacks.size() * ICON + 2;
			int top = -HEIGHT - ICON - 2;
			batch.round(x - w / 2 * size, y + top * size, x + (w - w / 2) * size, y + (-HEIGHT - 1) * size, 2 * size, Theme.HUD_BOX);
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
	private static void drawItems(GuiGraphicsExtractor g, Tag tag, float size) {
		int x = -(tag.stacks.size() * ICON + 2) / 2;
		for (ItemStack stack : tag.stacks) {
			g.pose().pushMatrix();
			g.pose().translate(tag.x, tag.y);
			g.pose().scale(size);
			g.pose().translate(x + 1, -HEIGHT - ICON - 1.5f);
			g.pose().scale(ICON / 16f);
			g.item(stack, 0, 0);
			g.itemDecorations(mc.font, stack, 0, 0);
			g.pose().popMatrix();
			x += ICON;
		}
	}
}
