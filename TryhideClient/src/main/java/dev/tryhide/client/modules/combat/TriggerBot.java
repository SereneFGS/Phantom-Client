package dev.tryhide.client.modules.combat;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;

/**
 * Schlägt automatisch zu, sobald dein Fadenkreuz auf einem Ziel liegt. Zielen musst du selbst.
 *
 * Ablauf pro Tick: Zeigt {@code mc.hitResult} auf ein passendes Wesen, wird nach einer kurzen Reaktionszeit
 * geschlagen, sobald der Angriffs-Cooldown voll ist. Wechselt das Ziel, beginnt die Reaktionszeit neu.
 */
public class TriggerBot extends Module {
	public final NumberSetting reaction = add(new NumberSetting("Reaktionszeit",
		"So viele Ticks muss ein Ziel im Fadenkreuz sein, bevor geschlagen wird (20 = 1 Sekunde).", 2, 0, 10, 1));
	public final BoolSetting waitCooldown = add(new BoolSetting("Cooldown abwarten",
		"Erst schlagen, wenn der Schlag voll aufgeladen ist.", true));
	public final BoolSetting players = add(new BoolSetting("Spieler", "Auf Spieler reagieren.", true));
	public final BoolSetting monsters = add(new BoolSetting("Monster", "Auf feindliche Mobs reagieren.", true));
	public final BoolSetting animals = add(new BoolSetting("Tiere", "Auf Tiere reagieren.", false));

	private Entity lastTarget;
	private int aimedTicks;

	public TriggerBot() {
		super("TriggerBot", "Schlägt automatisch zu, wenn du auf ein Ziel zielst.", Category.COMBAT);
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.screen != null || mc.gameMode == null || mc.player.isUsingItem()) {
			aimedTicks = 0;
			return;
		}
		if (!(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity target)
			|| !target.isAlive() || !isWanted(target)) {
			lastTarget = null;
			aimedTicks = 0;
			return;
		}
		if (target != lastTarget) {
			lastTarget = target;
			aimedTicks = 0;
		}
		if (aimedTicks++ < reaction.getInt()) {
			return;
		}
		if (waitCooldown.isOn() && mc.player.getAttackStrengthScale(0.5f) < 1f) {
			return;
		}
		mc.gameMode.attack(mc.player, target);
		mc.player.swing(InteractionHand.MAIN_HAND);
	}

	private boolean isWanted(LivingEntity entity) {
		if (entity instanceof Player player) {
			return players.isOn() && !player.isSpectator() && !AntiBot.isBot(player);
		}
		if (entity instanceof Enemy) {
			return monsters.isOn();
		}
		if (entity instanceof Animal) {
			return animals.isOn();
		}
		return false;
	}
}
