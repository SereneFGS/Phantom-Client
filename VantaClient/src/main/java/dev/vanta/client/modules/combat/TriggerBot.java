package dev.vanta.client.modules.combat;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.Smash;
import dev.vanta.client.util.Targets;

/**
 * Schlägt automatisch zu, sobald dein Fadenkreuz auf einem Ziel liegt. Zielen musst du selbst.
 *
 * Ablauf pro Tick: Zeigt {@code mc.hitResult} auf ein passendes Wesen, wird nach einer kurzen Reaktionszeit
 * geschlagen, sobald der Angriffs-Cooldown voll ist. Wechselt das Ziel, beginnt die Reaktionszeit neu.
 */
public class TriggerBot extends Module {
	public final NumberSetting reaction = add(new NumberSetting("Reaktionszeit",
		"So viele Ticks muss ein Ziel im Fadenkreuz sein, bevor geschlagen wird (20 = 1 Sekunde). Gilt nicht für einen Smash mit dem Mace.", 2, 0, 10, 1));
	public final BoolSetting waitCooldown = add(new BoolSetting("Cooldown abwarten",
		"Erst schlagen, wenn der Schlag voll aufgeladen ist.", true));
	public final BoolSetting players = add(new BoolSetting("Spieler", "Auf Spieler reagieren.", true));
	public final BoolSetting monsters = add(new BoolSetting("Monster", "Auf feindliche Mobs reagieren.", true));
	public final BoolSetting animals = add(new BoolSetting("Friedliche Mobs",
		"Auch darauf reagieren: Tiere, Dorfbewohner, Golems usw., deine eigenen Haustiere nie.", true));

	private Entity lastTarget;
	private int aimedTicks;

	public TriggerBot() {
		super("TriggerBot", "Schlägt automatisch zu, wenn du auf ein Ziel zielst.", Category.COMBAT);
	}

	@Override
	public void onInteract() {
		if (!inGame() || mc.screen != null || mc.gameMode == null || mc.player.isUsingItem()) {
			aimedTicks = 0;
			return;
		}
		if (!(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof LivingEntity target)
			|| !Targets.isWanted(target, players.isOn(), monsters.isOn(), animals.isOn())) {
			lastTarget = null;
			aimedTicks = 0;
			return;
		}
		if (target != lastTarget) {
			lastTarget = target;
			aimedTicks = 0;
		}
		// Für einen Mace-Smash bleiben im Fall nur ein paar Ticks
		if (aimedTicks++ < reaction.getInt() && !Smash.isReady(mc.player)) {
			return;
		}
		if (Modules.REACH.isTooFar(target)) {
			return;
		}
		if (waitCooldown.isOn() && !NoCooldown.isReady(mc.player)) {
			return;
		}
		mc.gameMode.attack(mc.player, target);
		mc.player.swing(InteractionHand.MAIN_HAND);
	}
}
