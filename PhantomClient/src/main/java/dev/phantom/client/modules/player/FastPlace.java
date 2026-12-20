package dev.phantom.client.modules.player;

import net.minecraft.world.item.BlockItem;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.UseRate;

public class FastPlace extends Module {
	public final NumberSetting delay = add(new NumberSetting("Pause",
		"Ticks Pause zwischen zwei Rechtsklicks (Minecraft normal: 3).", 0, 0, 3, 1));
	public final BoolSetting onlyBlocks = add(new BoolSetting("Nur Blöcke",
		"Nur beim Bauen, nicht z. B. bei Erfahrungsflaschen oder Perlen.", false));

	private final UseRate useRate = new UseRate();

	public FastPlace() {
		super("FastPlace", "Setzt Blöcke ohne Verzögerung, solange Rechtsklick gehalten wird.", Category.PLAYER);
	}

	@Override
	public void onTick() {
		if (inGame() && (!onlyBlocks.isOn() || mc.player.getMainHandItem().getItem() instanceof BlockItem
			|| mc.player.getOffhandItem().getItem() instanceof BlockItem)) {
			useRate.tick(delay.getInt());
		}
	}
}
