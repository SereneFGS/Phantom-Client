package dev.tryhide.client.modules.utility;

import java.util.Random;

import net.minecraft.world.InteractionHand;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;
import dev.tryhide.client.util.Keys;

/** Bewegt dich ab und zu ein bisschen, damit du nicht wegen AFK gekickt wirst. */
public class AntiAFK extends Module {
	public final NumberSetting interval = add(new NumberSetting("Abstand", "Sekunden zwischen den Aktionen.", 30, 5, 240, 5).suffix("s"));
	public final BoolSetting jump = add(new BoolSetting("Springen", "", true));
	public final BoolSetting rotate = add(new BoolSetting("Umschauen", "Dreht dich ein kleines Stück.", true));
	public final BoolSetting swing = add(new BoolSetting("Arm schwingen", "", true));

	private final Random random = new Random();
	private int timer;
	private int jumpTicks;

	public AntiAFK() {
		super("AntiAFK", "Bewegt dich ab und zu, damit du nicht wegen AFK gekickt wirst.", Category.UTILITY);
	}

	@Override
	protected void onEnable() {
		timer = 0;
	}

	@Override
	protected void onDisable() {
		if (jumpTicks > 0) {
			jumpTicks = 0;
			Keys.reset(mc.options.keyJump);
		}
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			return;
		}
		if (jumpTicks > 0 && --jumpTicks == 0) {
			Keys.reset(mc.options.keyJump);
		}
		if (++timer < interval.getInt() * 20) {
			return;
		}
		timer = 0;
		if (jump.isOn() && mc.screen == null) {
			mc.options.keyJump.setDown(true);
			jumpTicks = 2;
		}
		if (rotate.isOn()) {
			mc.player.setYRot(mc.player.getYRot() + (random.nextFloat() * 40f - 20f));
		}
		if (swing.isOn()) {
			mc.player.swing(InteractionHand.MAIN_HAND);
		}
	}
}
