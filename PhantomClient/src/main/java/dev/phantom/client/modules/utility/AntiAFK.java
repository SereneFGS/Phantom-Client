package dev.phantom.client.modules.utility;

import java.util.Random;

import net.minecraft.world.InteractionHand;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Keys;
import dev.phantom.client.util.Rotations;

/** Bewegt dich ab und zu ein bisschen, damit du nicht wegen AFK gekickt wirst. */
public class AntiAFK extends Module {
	public final NumberSetting interval = add(new NumberSetting("Abstand", "Sekunden zwischen den Aktionen.", 30, 5, 240, 5).suffix("s"));
	public final BoolSetting jump = add(new BoolSetting("Springen", "Ab und zu springen.", true));
	public final BoolSetting rotate = add(new BoolSetting("Umschauen", "Dreht dich ein kleines Stück.", true));
	public final BoolSetting swing = add(new BoolSetting("Arm schwingen", "Ab und zu den Arm schwingen.", true));

	private final Random random = new Random();
	private int timer;
	private int jumpTicks;
	private int turnTicks;
	private float turnYaw;

	public AntiAFK() {
		super("AntiAFK", "Bewegt dich ab und zu, damit du nicht wegen AFK gekickt wirst.", Category.UTILITY);
	}

	@Override
	protected void onEnable() {
		timer = 0;
		turnTicks = 0;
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
		if (turnTicks > 0) {
			turnTicks--;
			Rotations.aim(Rotations.Mode.CAMERA, turnYaw, mc.player.getXRot(), 60f, 1f, 1);
		}
		if (++timer < interval.getInt() * 20) {
			return;
		}
		timer = 0;
		if (jump.isOn() && mc.screen == null) {
			Keys.hold(mc.options.keyJump, true);
			jumpTicks = 2;
		}
		if (rotate.isOn()) {
			turnYaw = mc.player.getYRot() + (random.nextFloat() * 40f - 20f);
			turnTicks = 20;
		}
		if (swing.isOn()) {
			mc.player.swing(InteractionHand.MAIN_HAND);
		}
	}
}
