package dev.phantom.client.modules.combat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.util.SlotSwap;

/**
 * Bricht Schilde: Blockt ein Gegner, wird vor dem Schlag auf die Axt gewechselt. Ein Axt-Treffer schaltet das Schild
 * für 5 Sekunden aus. Danach geht es zurück zur alten Waffe.
 */
public class AutoShieldBreak extends Module {
	public final BoolSetting autoHit = add(new BoolSetting("Automatisch schlagen",
		"Selbst zuschlagen, sobald du auf einen blockenden Spieler zielst.", true));
	public final BoolSetting swapBack = add(new BoolSetting("Zurückwechseln",
		"Danach wieder die vorherige Waffe auswählen.", true));

	private final SlotSwap slots = new SlotSwap();
	private int restoreTicks;
	private int hitCooldown;

	public AutoShieldBreak() {
		super("AutoShieldBreak", "Wechselt bei blockenden Gegnern auf die Axt und bricht ihr Schild.", Category.COMBAT);
	}

	@Override
	protected void onDisable() {
		slots.release(swapBack.isOn());
	}

	/** Vom Mixin direkt vor jedem Schlag. */
	public void beforeAttack(Entity target) {
		if (!isEnabled() || !inGame() || !isBlockingPlayer(target)) {
			return;
		}
		int axe = findAxe();
		if (axe < 0) {
			return;
		}
		slots.select(axe, false);
		restoreTicks = 3;
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			return;
		}
		if (hitCooldown > 0) {
			hitCooldown--;
		}
		if (slots.isActive() && --restoreTicks <= 0) {
			slots.release(swapBack.isOn());
		}
		if (!autoHit.isOn() || hitCooldown > 0 || mc.screen != null || mc.gameMode == null || mc.player.isUsingItem()) {
			return;
		}
		if (!(mc.hitResult instanceof EntityHitResult hit) || !isBlockingPlayer(hit.getEntity()) || findAxe() < 0) {
			return;
		}
		// Der Mixin ruft dabei beforeAttack auf und wechselt auf die Axt.
		mc.gameMode.attack(mc.player, hit.getEntity());
		mc.player.swing(InteractionHand.MAIN_HAND);
		hitCooldown = 4;
	}

	private boolean isBlockingPlayer(Entity entity) {
		return entity instanceof Player player && player != mc.player && player.isBlocking()
			&& !AntiBot.isBot(player);
	}

	/** Beste Axt in der Hotbar (Netherit vor Diamant vor Eisen …), -1 = keine. */
	private static int findAxe() {
		Inventory inv = mc.player.getInventory();
		int best = -1;
		int bestTier = 0;
		for (int slot = 0; slot < 9; slot++) {
			String path = BuiltInRegistries.ITEM.getKey(inv.getItem(slot).getItem()).getPath();
			if (!path.endsWith("_axe")) {
				continue;
			}
			int tier = path.startsWith("netherite_") ? 6 : path.startsWith("diamond_") ? 5 : path.startsWith("iron_") ? 4
				: path.startsWith("stone_") ? 3 : path.startsWith("golden_") ? 2 : 1;
			if (tier > bestTier) {
				bestTier = tier;
				best = slot;
			}
		}
		return best;
	}
}
