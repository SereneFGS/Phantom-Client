package dev.phantom.client.modules.movement;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;

import dev.phantom.client.gui.ClickGuiScreen;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.util.Keys;

/** Laufen, während Inventar oder Kisten offen sind. */
public class InventoryMove extends Module {
	public final BoolSetting jump = add(new BoolSetting("Springen", "Leertaste funktioniert auch im Inventar.", true));
	public final BoolSetting sneak = add(new BoolSetting("Schleichen", "Schleichen funktioniert auch im Inventar.", false));
	public final BoolSetting clickGui = add(new BoolSetting("Im ClickGUI",
		"Auch im Menü des Phantom Clients laufen. Vorsicht: Tippen startet dort die Suche.", false));

	public InventoryMove() {
		super("InventoryMove", "Laufen, während das Inventar oder eine Kiste offen ist.", Category.MOVEMENT);
	}

	@Override
	public void onTick() {
		Screen screen = mc.screen;
		if (!inGame() || screen == null || !allowed(screen)) {
			return;
		}
		List<KeyMapping> keys = new ArrayList<>(List.of(mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft,
			mc.options.keyRight, mc.options.keySprint));
		if (jump.isOn()) {
			keys.add(mc.options.keyJump);
		}
		if (sneak.isOn()) {
			keys.add(mc.options.keyShift);
		}
		for (KeyMapping key : keys) {
			Keys.reset(key);
		}
	}

	private boolean allowed(Screen screen) {
		if (screen instanceof ClickGuiScreen) {
			return clickGui.isOn();
		}
		if (screen instanceof CreativeModeInventoryScreen) {
			return false;
		}
		if (screen instanceof AbstractContainerScreen<?>) {
			return screen.children().stream().noneMatch(EditBox.class::isInstance);
		}
		return false;
	}
}
