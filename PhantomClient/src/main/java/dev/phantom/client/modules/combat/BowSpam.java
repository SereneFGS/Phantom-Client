package dev.phantom.client.modules.combat;

import net.minecraft.world.item.BowItem;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.Modules;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Lässt den Bogen nach kurzer Zeit von selbst los. Solange du die Taste hältst, spannt Minecraft danach sofort neu.
 * Unter 3 Ticks schießt ein Bogen gar nicht, bei 20 Ticks ist er voll gespannt.
 */
public class BowSpam extends Module {
	public final NumberSetting ticks = add(new NumberSetting("Spannzeit",
		"Nach so vielen Ticks loslassen. Kürzer = mehr Pfeile, aber schwächer (20 = voll gespannt).", 5, 3, 20, 1));
	public final BoolSetting waitForAim = add(new BoolSetting("Auf BowAimbot warten",
		"Mit BowAimbot erst loslassen, wenn er das Ziel erfasst hat.", true));

	public BowSpam() {
		super("BowSpam", "Lässt den Bogen nach einstellbarer Zeit automatisch los.", Category.COMBAT);
	}

	@Override
	public String getSuffix() {
		return ticks.getInt() + " Ticks";
	}

	@Override
	public void onInteract() {
		if (!inGame() || mc.gameMode == null || !mc.player.isUsingItem()
			|| !(mc.player.getUseItem().getItem() instanceof BowItem) || mc.player.getTicksUsingItem() < ticks.getInt()) {
			return;
		}
		if (waitForAim.isOn() && Modules.BOW_AIMBOT.isStillTurning()) {
			return;
		}
		mc.gameMode.releaseUsingItem(mc.player);
	}
}
