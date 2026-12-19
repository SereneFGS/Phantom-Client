package dev.tryhide.client.modules.combat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.ModeSetting;

/**
 * Lässt unnötige Schläge aus, damit dein Cooldown für die wichtigen bereit ist.
 *
 * Nach einem Treffer ist ein Ziel kurz unverwundbar ({@code hurtTime} zählt von 10 runter). Schläge in dieser Zeit
 * machen kaum Schaden, setzen aber deinen Cooldown zurück.
 * - Pause: solche Schläge werden einfach nicht abgeschickt.
 * - Kontern: Du schlägst nur zu, wenn du gerade selbst getroffen wurdest (lass den Gegner zuerst schlagen).
 *
 * Der Mixin {@code MultiPlayerGameModeMixin} bricht den Schlag ab, wenn {@link #shouldBlock} true sagt.
 * Das wirkt auf alle Schläge, auch von KillAura, TriggerBot und AutoClicker.
 */
public class HitSelect extends Module {
	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Pause: keine Schläge, solange das Ziel unverwundbar ist. Kontern: nur nach einem Treffer gegen dich.",
		"Pause", "Pause", "Kontern"));

	public HitSelect() {
		super("HitSelect", "Lässt nutzlose Schläge aus, damit der Cooldown bereit bleibt.", Category.COMBAT);
	}

	@Override
	public String getSuffix() {
		return mode.get();
	}

	/** Vom Mixin direkt vor jedem Schlag: true = diesen Schlag nicht abschicken. */
	public boolean shouldBlock(Entity target) {
		if (!isEnabled() || !inGame() || !(target instanceof LivingEntity living)) {
			return false;
		}
		if (mode.is("Pause")) {
			return living.hurtTime > 1;
		}
		return mc.player.hurtTime == 0;
	}
}
