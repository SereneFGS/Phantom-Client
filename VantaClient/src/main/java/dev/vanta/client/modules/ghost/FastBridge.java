package dev.vanta.client.modules.ghost;

import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.Modules;
import dev.vanta.client.modules.client.CleanHud;
import dev.vanta.client.modules.movement.SafeWalk;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.Blocks;
import dev.vanta.client.util.InventoryMoves;
import dev.vanta.client.util.Placement;

/**
 * Hilft beim schnellen Rückwärts-Bridgen: An der Blockkante wird kurz geschlichen und der Block gesetzt, auf den du
 * gerade schaust. Gedreht wird nichts, es zählt nur dein echtes Fadenkreuz.
 *
 * - Eagle: nur an der Kante schleichen, setzen musst du selbst.
 * - Legit: an der Kante schleichen, setzen und danach noch kurz weiter schleichen, wie von Hand.
 * - Speed: so kurz wie möglich schleichen und so früh wie möglich setzen.
 *
 * Geschlichen wird über den {@code KeyboardInputMixin} (wie SafeWalk Legit), gesetzt in {@link #onInteract}, also genau
 * dort, wo Minecraft echte Rechtsklicks verarbeitet.
 */
public class FastBridge extends Module {
	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Eagle: nur an der Kante schleichen. Legit: kurz schleichen und setzen, wie von Hand. Speed: kaum schleichen, schneller setzen.",
		"Legit", "Eagle", "Legit", "Speed"));
	public final NumberSetting delay = add(new NumberSetting("Setz-Verzögerung",
		"So viele Ticks Pause zwischen zwei Blöcken (20 = 1 Sekunde).", 1, 0, 10, 1))
		.visibleWhen(() -> !mode.is("Eagle"));
	public final NumberSetting delayRandom = add(new NumberSetting("Zufall",
		"Bis zu so viele Ticks kommen jedes Mal zufällig dazu.", 1, 0, 5, 1)).visibleWhen(() -> !mode.is("Eagle"));
	public final NumberSetting sneakTicks = add(new NumberSetting("Schleich-Dauer",
		"So viele Ticks wird nach dem Setzen weiter geschlichen.", 2, 0, 10, 1)).visibleWhen(() -> mode.is("Legit"));
	public final BoolSetting lookDown = add(new BoolSetting("Nur nach unten schauen",
		"Nur aktiv, wenn du deutlich nach unten schaust.", true));
	public final BoolSetting onlyBlocks = add(new BoolSetting("Nur mit Blöcken",
		"Nur aktiv, wenn du Blöcke in der Hand hast.", true));
	public final BoolSetting onlyBackwards = add(new BoolSetting("Nur rückwärts",
		"Nur aktiv, wenn du rückwärts läufst.", true));
	public final BoolSetting autoSwitch = add(new BoolSetting("Blöcke nachnehmen",
		"Ist der Stapel leer, zu Blöcken wechseln: erst aus der Hotbar, dann aus dem Inventar.", true));
	public final BoolSetting counter = add(new BoolSetting("Block-Zähler",
		"Unter dem Fadenkreuz anzeigen, wie viele Blöcke dieser Art du noch hast.", true));

	/** Ab dieser Neigung (Grad) gilt "nach unten schauen". */
	private static final float MIN_PITCH = 55f;

	private int sneakLeft;
	private int cooldown;
	/** Was zuletzt in der Hand war, damit nach einem leeren Stapel dasselbe nachkommt. */
	private Item lastBlock;
	private boolean wasHoldingBlocks;
	private int counterTick = -1;
	private String counterText = "";

	public FastBridge() {
		super("FastBridge", "Schleicht an der Kante kurz und setzt den Block, wie beim schnellen Rückwärts-Bridgen.",
			Category.GHOST);
	}

	@Override
	protected void onDisable() {
		sneakLeft = 0;
		cooldown = 0;
		wasHoldingBlocks = false;
	}

	private boolean holdsBlock(LocalPlayer player) {
		return player.getMainHandItem().getItem() instanceof BlockItem;
	}

	/** Gelten die Bedingungen aus den Einstellungen gerade? */
	private boolean conditions(LocalPlayer player) {
		if (mc.screen != null || player.getAbilities().flying || player.isPassenger()) {
			return false;
		}
		if (lookDown.isOn() && player.getXRot() < MIN_PITCH) {
			return false;
		}
		if (onlyBlocks.isOn() && !holdsBlock(player)) {
			return false;
		}
		return !onlyBackwards.isOn() || mc.options.keyDown.isDown() && !mc.options.keyUp.isDown();
	}

	private double lookAhead() {
		return switch (mode.get()) {
			case "Speed" -> 0.01;
			case "Legit" -> 0.12;
			default -> 0.05;
		};
	}

	/** Für den Mixin: jetzt schleichen? Läuft einmal pro Tick, wenn Minecraft die Tasten liest. */
	public boolean shouldSneak(LocalPlayer player) {
		if (!isEnabled() || !player.onGround() || !conditions(player) || mc.options.keyJump.isDown()
			|| Modules.SCAFFOLD.isEnabled()) {
			sneakLeft = 0;
			return false;
		}
		if (SafeWalk.nearEdge(player, lookAhead())) {
			sneakLeft = Math.max(sneakLeft, mode.is("Speed") ? 1 : mode.is("Legit") ? 1 + sneakTicks.getInt() : 1);
		}
		if (sneakLeft > 0) {
			sneakLeft--;
			return true;
		}
		return false;
	}

	@Override
	public void onInteract() {
		LocalPlayer player = mc.player;
		if (player == null || mode.is("Eagle") || !conditions(player) || !holdsBlock(player)) {
			return;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return;
		}
		Direction face = hit.getDirection();
		if (face.getAxis().isVertical()) {
			return; // Bridgen setzt an die Seite des Blocks, auf dem du stehst
		}
		BlockPos cell = hit.getBlockPos().relative(face);
		int below = (int) Math.floor(player.getY() - 0.01) - 1;
		if (cell.getY() != below || !Blocks.isFree(cell)) {
			return;
		}
		// Legit wartet, bis du wirklich an der Kante stehst; Speed setzt schon vorher.
		if (mode.is("Legit") && !player.isShiftKeyDown() && !SafeWalk.nearEdge(player, lookAhead())) {
			return;
		}
		if (Placement.click(player.getInventory().getSelectedSlot(), hit)) {
			int extra = delayRandom.getInt();
			cooldown = delay.getInt() + (extra > 0 ? ThreadLocalRandom.current().nextInt(extra + 1) : 0);
		}
	}

	@Override
	public void onTick() {
		LocalPlayer player = mc.player;
		if (player == null) {
			wasHoldingBlocks = false;
			return;
		}
		ItemStack hand = player.getMainHandItem();
		if (hand.getItem() instanceof BlockItem) {
			lastBlock = hand.getItem();
			wasHoldingBlocks = true;
			return;
		}
		// Stapel gerade leer geworden: Nachschub holen
		if (wasHoldingBlocks && hand.isEmpty() && autoSwitch.isOn() && mc.screen == null) {
			refill(player);
		}
		wasHoldingBlocks = false;
	}

	private void refill(LocalPlayer player) {
		Inventory inv = player.getInventory();
		Item wanted = lastBlock;
		int slot = -1;
		for (int i = 0; i < 9 && wanted != null; i++) {
			if (inv.getItem(i).is(wanted)) {
				slot = i;
				break;
			}
		}
		if (slot < 0) {
			slot = Placement.findSlot(Blocks::isBuildingBlock);
		}
		if (slot < 0) {
			slot = InventoryMoves.toHotbar(stack -> wanted != null && stack.is(wanted) || Blocks.isBuildingBlock(stack),
				true);
		}
		if (slot >= 0) {
			inv.setSelectedSlot(slot);
			wasHoldingBlocks = true;
		}
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		LocalPlayer player = mc.player;
		if (!counter.isOn() || player == null || mc.options.hideGui || CleanHud.active() || !holdsBlock(player)) {
			return;
		}
		if (player.tickCount != counterTick) {
			counterTick = player.tickCount;
			Item item = player.getMainHandItem().getItem();
			Inventory inv = player.getInventory();
			int count = 0;
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack stack = inv.getItem(i);
				if (stack.is(item)) {
					count += stack.getCount();
				}
			}
			counterText = Integer.toString(count);
			counterColor = count <= 16 ? 0xFFFF5252 : count <= 64 ? 0xFFFFD740 : Theme.TEXT;
		}
		Font font = ClientFont.get();
		g.text(font, counterText, (g.guiWidth() - font.width(counterText)) / 2, g.guiHeight() / 2 + 10, counterColor,
			true);
	}

	private int counterColor = Theme.TEXT;
}
