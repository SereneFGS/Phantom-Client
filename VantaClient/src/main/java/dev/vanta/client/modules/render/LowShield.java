package dev.vanta.client.modules.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.NumberSetting;

/**
 * Schild in der Ego-Sicht tiefer und kleiner, damit man mehr sieht. Getrennt für die linke und rechte Hand, gemeint ist
 * die Seite auf dem Bildschirm (mit "Linkshänder" in den Optionen tauschen die Hände die Seite).
 */
public class LowShield extends Module {
	public final NumberSetting rightHeight = add(new NumberSetting("Höhe rechts",
		"So weit wird der Schild in der rechten Hand nach unten geschoben.", 0.25, 0, 0.8, 0.05));
	public final NumberSetting rightSize = add(new NumberSetting("Größe rechts",
		"Größe des Schilds in der rechten Hand.", 0.8, 0.3, 1.5, 0.05).suffix("x"));
	public final NumberSetting leftHeight = add(new NumberSetting("Höhe links",
		"So weit wird der Schild in der linken Hand nach unten geschoben.", 0.25, 0, 0.8, 0.05));
	public final NumberSetting leftSize = add(new NumberSetting("Größe links",
		"Größe des Schilds in der linken Hand.", 0.8, 0.3, 1.5, 0.05).suffix("x"));

	public LowShield() {
		super("Low Shield", "Schild in der Hand tiefer und kleiner, damit du mehr siehst.", Category.RENDER);
	}

	@Override
	public boolean showsInArrayList() {
		return false;
	}

	/** Vom Mixin, direkt vor dem Zeichnen des Items in der Hand. */
	public void apply(PoseStack pose, Player player, InteractionHand hand, ItemStack stack) {
		if (!isEnabled() || !(stack.getItem() instanceof ShieldItem)) {
			return;
		}
		HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
		boolean right = arm == HumanoidArm.RIGHT;
		float down = (right ? rightHeight : leftHeight).getFloat();
		float size = (right ? rightSize : leftSize).getFloat();
		pose.translate(0f, -down, 0f);
		pose.scale(size, size, size);
	}
}
