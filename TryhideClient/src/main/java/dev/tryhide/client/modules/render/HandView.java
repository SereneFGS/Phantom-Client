package dev.tryhide.client.modules.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.world.InteractionHand;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;

/** Position, Größe und Drehung deiner Hand und Items in der Ego-Sicht. Die Nebenhand wird gespiegelt. */
public class HandView extends Module {
	public final NumberSetting posX = add(new NumberSetting("Seite", "Nach links oder rechts.", 0, -1, 1, 0.05));
	public final NumberSetting posY = add(new NumberSetting("Höhe", "Nach oben oder unten.", 0, -1, 1, 0.05));
	public final NumberSetting posZ = add(new NumberSetting("Abstand", "Näher oder weiter weg.", 0, -1, 1, 0.05));
	public final NumberSetting scale = add(new NumberSetting("Größe", "Größe von Hand und Items.", 1, 0.3, 2, 0.05).suffix("x"));
	public final NumberSetting rotX = add(new NumberSetting("Neigung", "Drehung nach vorne/hinten.", 0, -180, 180, 5).suffix("°"));
	public final NumberSetting rotY = add(new NumberSetting("Drehung", "Drehung zur Seite.", 0, -180, 180, 5).suffix("°"));
	public final NumberSetting rotZ = add(new NumberSetting("Kippen", "Seitlich kippen.", 0, -180, 180, 5).suffix("°"));
	public final BoolSetting noEatAnimation = add(new BoolSetting("Keine Ess-Animation", "Item wackelt beim Essen nicht.", false));
	public final BoolSetting noSwapAnimation = add(new BoolSetting("Keine Wechsel-Animation",
		"Item wird beim Wechseln sofort gezeigt.", false));

	public HandView() {
		super("Hand-Ansicht", "Position, Größe und Drehung deiner Hand und Items einstellen.", Category.RENDER);
	}

	@Override
	public boolean showsInArrayList() {
		return false;
	}

	/** Verändert die Matrix vor dem Zeichnen eines gehaltenen Items oder der leeren Hand. */
	public void apply(PoseStack pose, InteractionHand hand) {
		float mirror = hand == InteractionHand.OFF_HAND ? -1f : 1f;
		pose.translate(posX.getFloat() * mirror, posY.getFloat(), posZ.getFloat());
		pose.mulPose(Axis.XP.rotationDegrees(rotX.getFloat()));
		pose.mulPose(Axis.YP.rotationDegrees(rotY.getFloat() * mirror));
		pose.mulPose(Axis.ZP.rotationDegrees(rotZ.getFloat() * mirror));
		float s = scale.getFloat();
		pose.scale(s, s, s);
	}
}
