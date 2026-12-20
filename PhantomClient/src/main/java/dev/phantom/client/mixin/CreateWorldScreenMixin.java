package dev.phantom.client.mixin;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.datafixers.util.Pair;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.WorldDataConfiguration;

import dev.phantom.client.packs.AutoDataPacks;

/** Schaltet beim Erstellen einer Welt die Data Packs ein, die im Launcher für neue Welten ausgewählt sind. */
@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldScreenMixin {
	@Shadow
	@Final
	private WorldCreationUiState uiState;

	@Shadow
	private Path getOrCreateTempDataPackDir() {
		throw new AssertionError();
	}

	@Shadow
	private Pair<Path, PackRepository> getDataPackSelectionSettings(WorldDataConfiguration config) {
		throw new AssertionError();
	}

	@Shadow
	private void tryApplyNewDataPacks(PackRepository repository, boolean isDataPackScreen,
		Consumer<WorldDataConfiguration> onAbort) {
		throw new AssertionError();
	}

	/** Nur bei ganz neuen Welten. "Neu erstellen" übernimmt schon die Packs der alten Welt. */
	@Inject(method = "openCreateWorldScreen", at = @At("TAIL"))
	private static void phantom$addDataPacks(CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen instanceof CreateWorldScreen && !AutoDataPacks.names().isEmpty()) {
			((CreateWorldScreenMixin) (Object) mc.screen).phantom$apply(mc);
		}
	}

	/** Derselbe Weg wie über den Knopf "Datenpakete", samt Prüfung und Fehlermeldung von Minecraft. */
	@Unique
	private void phantom$apply(Minecraft mc) {
		Path folder = getOrCreateTempDataPackDir();
		if (folder == null) {
			return;
		}
		List<String> added = AutoDataPacks.copyTo(folder);
		Pair<Path, PackRepository> settings = getDataPackSelectionSettings(uiState.getSettings().dataConfiguration());
		if (settings == null || added.isEmpty()) {
			return;
		}
		PackRepository repository = settings.getSecond();
		List<String> selected = new ArrayList<>(repository.getSelectedIds());
		selected.addAll(added);
		repository.setSelected(selected);
		CreateWorldScreen screen = (CreateWorldScreen) (Object) this;
		tryApplyNewDataPacks(repository, false, config -> mc.setScreen(screen));
	}
}
