package dev.phantom.client.modules.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;

/**
 * Macht aus Schlägen am Boden kritische Treffer.
 *
 * Minecraft gibt einen Krit nur, wenn du gerade fällst (nicht auf dem Boden, Fallhöhe über 0), nicht sprintest, nicht
 * im Wasser oder an einer Leiter bist und der Schlag voll aufgeladen ist. Das prüft der Server anhand deiner
 * Bewegungs-Pakete.
 *
 * Trick: Direkt vor dem Schlag (Mixin {@code MultiPlayerGameModeMixin}) werden zwei Bewegungs-Pakete geschickt:
 * 1/16 Block nach oben und wieder zurück, beide mit "nicht auf dem Boden". Für den Server bist du damit gerade ein
 * winziges Stück gefallen, und der Schlag zählt als Krit.
 *
 * Beim Sprinten gibt Minecraft nie Krits. Dagegen hilft auch dieses Modul nicht.
 */
public class Criticals extends Module {
	private static final double HOP = 0.0625;

	public final BoolSetting onlyCharged = add(new BoolSetting("Nur volle Schläge",
		"Nur bei voll aufgeladenem Schlag auslösen. Sonst gibt Minecraft sowieso keinen Krit.", true));

	public Criticals() {
		super("Criticals", "Macht aus Schlägen am Boden kritische Treffer.", Category.COMBAT);
	}

	/** Vom Mixin direkt vor jedem Schlag aufgerufen. */
	public void beforeAttack(Entity target) {
		if (!isEnabled() || !inGame() || !(target instanceof LivingEntity)) {
			return;
		}
		LocalPlayer player = mc.player;
		if (!player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable()
			|| player.isPassenger() || player.getAbilities().flying) {
			return;
		}
		if (onlyCharged.isOn() && player.getAttackStrengthScale(0.5f) < 0.9f) {
			return;
		}

		double x = player.getX();
		double y = player.getY();
		double z = player.getZ();
		player.connection.send(new ServerboundMovePlayerPacket.Pos(x, y + HOP, z, false, player.horizontalCollision));
		player.connection.send(new ServerboundMovePlayerPacket.Pos(x, y, z, false, player.horizontalCollision));
	}
}
