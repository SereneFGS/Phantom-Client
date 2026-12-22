package dev.vanta.client.modules.hud;

import java.util.Locale;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Draw;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.hud.HudRenderer;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.util.PvpStats;
import dev.vanta.client.util.Lang;

/**
 * Zeigt Infos zu deinem aktuellen Gegner: Name, Leben, Rüstung, Entfernung.
 */
public class TargetHud extends HudModule {
	public final BoolSetting onlyPlayers = add(new BoolSetting("Nur Spieler", "Nur bei Spielern anzeigen, nicht bei Mobs.", true));
	public final BoolSetting armor = add(new BoolSetting("Rüstung", "Rüstung und Item des Gegners zeigen.", true));
	public final BoolSetting head = add(new BoolSetting("Kopf", "Den Kopf des Gegners mit seinem Skin zeigen.", true));

	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
		EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private LivingEntity shown;
	private float shownHealth;
	private float appear;

	public TargetHud() {
		super("TargetHUD", "Infos zu deinem Gegner: Leben, Rüstung, Entfernung.", 0.55, 0.62);
	}

	private LivingEntity findTarget() {
		Entity last = PvpStats.lastTarget();
		if (last instanceof LivingEntity living && living.isAlive() && valid(living)
			&& living.distanceToSqr(mc.player) < 20 * 20) {
			return living;
		}
		if (mc.crosshairPickEntity instanceof LivingEntity living && living.isAlive() && valid(living)) {
			return living;
		}
		return null;
	}

	private boolean valid(LivingEntity e) {
		return !onlyPlayers.isOn() || e instanceof Player;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		int w = 150;
		int h = armor.isOn() ? 52 : 34;
		width = w + 4;
		height = h + 4;

		LivingEntity target = findTarget();
		if (target != null) {
			if (target != shown) {
				shown = target;
				shownHealth = target.getHealth();
			}
		}
		appear = Draw.approach(appear, target != null ? 1f : 0f, HudRenderer.frameSeconds(), 12f);
		if (appear < 0.02f || shown == null) {
			return;
		}

		Font font = ClientFont.get();
		float health = shown.getHealth() + shown.getAbsorptionAmount();
		float max = Math.max(1f, shown.getMaxHealth());
		shownHealth = Draw.approach(shownHealth, shown.getHealth(), HudRenderer.frameSeconds(), 12f);

		int px = x + 2;
		int py = y + 2;
		int alphaScale = Math.round(appear * 255);
		Draw.roundRect(g, px, py, px + w, py + h, 4, Theme.fade(boxColor(), appear));

		// Kopf mit Skin, bei Mobs die Initiale
		String name = shown.getName().getString();
		if (head.isOn() && shown instanceof AbstractClientPlayer player) {
			PlayerFaceExtractor.extractRenderState(g, player.getSkin(), px + 6, py + 5, 22, Theme.withAlpha(0xFFFFFF, alphaScale));
		} else {
			Draw.roundRect(g, px + 6, py + 5, px + 28, py + 27, 3, Theme.withAlpha(Theme.accent(), Math.round(0x90 * appear)));
			String initial = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
			g.text(font, initial, px + 17 - font.width(initial) / 2, py + 12, Theme.withAlpha(Theme.textOn(Theme.accent()), alphaScale), false);
		}

		g.text(font, name, px + 34, py + 5, Theme.withAlpha(textColor() & 0xFFFFFF, alphaScale), shadow());

		double dist = Math.sqrt(shown.distanceToSqr(mc.player));
		float myHealth = mc.player.getHealth() + mc.player.getAbsorptionAmount();
		String diff;
		int diffColor;
		if (health < myHealth - 0.5f) {
			diff = Lang.tr("Vorteil");
			diffColor = 0x69F0AE;
		} else if (health > myHealth + 0.5f) {
			diff = Lang.tr("Nachteil");
			diffColor = 0xFF5252;
		} else {
			diff = Lang.tr("Gleich");
			diffColor = 0xFFD740;
		}
		String info = String.format(Locale.ROOT, "%.1f\u2764  %.1fm", health, dist);
		g.text(font, info, px + 34, py + 16, Theme.withAlpha(0xA6A6A6, alphaScale), false);
		g.text(font, diff, px + w - 6 - font.width(diff), py + 5, Theme.withAlpha(diffColor, alphaScale), false);

		// Lebensbalken
		int barX1 = px + 6;
		int barX2 = px + w - 6;
		int barY = py + 29;
		Draw.roundRect(g, barX1, barY, barX2, barY + 3, 1, Theme.withAlpha(0x2A2A2A, alphaScale));
		float ratio = Math.clamp(shownHealth / max, 0f, 1f);
		int fillX = barX1 + Math.round((barX2 - barX1) * ratio);
		int healthColor = ratio > 0.5f ? Theme.mix(0xFFFFD43B, 0xFF3BFF6A, (ratio - 0.5f) * 2f)
			: Theme.mix(0xFFFF3B3B, 0xFFFFD43B, ratio * 2f);
		Draw.roundRect(g, barX1, barY, fillX, barY + 3, 1, Theme.withAlpha(healthColor, alphaScale));

		if (armor.isOn() && appear > 0.9f) {
			int ix = px + 6;
			for (EquipmentSlot slot : SLOTS) {
				ItemStack stack = shown.getItemBySlot(slot);
				if (!stack.isEmpty()) {
					g.item(stack, ix, py + 34);
				}
				ix += 18;
			}
		}
	}
}
