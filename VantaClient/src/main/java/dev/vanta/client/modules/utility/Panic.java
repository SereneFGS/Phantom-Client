package dev.vanta.client.modules.utility;

import dev.vanta.client.gui.ClickGuiScreen;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.setting.BoolSetting;

/** Schaltet mit einem Druck alle Module aus. */
public class Panic extends Module {
	public final BoolSetting hud = add(new BoolSetting("HUD auch", "Auch alle HUD-Elemente ausschalten.", false));

	private boolean turnOff;

	public Panic() {
		super("Panic", "Schaltet sofort alle Module aus. Am besten eine Taste dafür belegen.", Category.UTILITY);
	}

	@Override
	public boolean savesState() {
		return false;
	}

	@Override
	public boolean showsInArrayList() {
		return false;
	}

	@Override
	protected boolean showsNotifications() {
		return false;
	}

	@Override
	protected void onEnable() {
		for (Module m : Modules.all()) {
			if (m == this || !m.isEnabled()) {
				continue;
			}
			switch (m.getCategory()) {
				case CLIENT -> {
					continue;
				}
				case HUD -> {
					if (!hud.isOn()) {
						continue;
					}
				}
				default -> {
				}
			}
			m.setEnabled(false);
		}
		if (mc.screen instanceof ClickGuiScreen) {
			mc.setScreen(null);
		}
		turnOff = true;
	}

	@Override
	public void onTick() {
		if (turnOff) {
			turnOff = false;
			setEnabled(false);
		}
	}
}
