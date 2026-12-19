package dev.tryhide.client.modules.combat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;

/**
 * Macht Ziele leichter zu treffen, indem ihre Hitbox fürs Anvisieren größer wird.
 *
 * Minecraft vergrößert beim Anvisieren jede Hitbox um {@code Entity.getPickRadius()} (normal 0). Der
 * {@code EntityMixin} addiert dort den Wert von hier. Gezeichnet wird nichts, die Ziele sehen normal aus.
 */
public class HitBoxes extends Module {
	public final NumberSetting size = add(new NumberSetting("Größe",
		"So viel größer wird die Hitbox auf jeder Seite (in Blöcken).", 0.3, 0.05, 1.0, 0.05));
	public final BoolSetting players = add(new BoolSetting("Spieler", "Hitboxen von Spielern vergrößern.", true));
	public final BoolSetting monsters = add(new BoolSetting("Monster", "Hitboxen von Monstern vergrößern.", false));

	public HitBoxes() {
		super("HitBoxes", "Vergrößert die Hitboxen von Zielen, damit du leichter triffst.", Category.COMBAT);
	}

	@Override
	public String getSuffix() {
		return size.getDisplay();
	}

	/** Vom Mixin: wie viel die Hitbox dieses Wesens größer werden soll. */
	public float extra(Entity entity) {
		if (!isEnabled() || entity == mc.player) {
			return 0f;
		}
		if (entity instanceof Player player) {
			return players.isOn() && !player.isSpectator() && !AntiBot.isBot(player) ? size.getFloat() : 0f;
		}
		if (entity instanceof Enemy) {
			return monsters.isOn() ? size.getFloat() : 0f;
		}
		return 0f;
	}
}
