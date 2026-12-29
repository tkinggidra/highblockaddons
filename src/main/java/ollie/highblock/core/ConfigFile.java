package ollie.highblock.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import io.github.notenoughupdates.moulconfig.Config;
import io.github.notenoughupdates.moulconfig.gui.GuiContext;
import io.github.notenoughupdates.moulconfig.gui.GuiElementComponent;
import io.github.notenoughupdates.moulconfig.platform.MoulConfigScreenComponent;

import ollie.highblock.core.menu.Menu;
import ollie.highblock.core.menu.MenuScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Loads and saves the settings, and shows them on MoulConfig's screen. */
public class ConfigFile<T extends Config> {
	private static final Gson GSON = new GsonBuilder().excludeFieldsWithoutExposeAnnotation().setPrettyPrinting().create();

	private final Path file;
	private final T config;
	private JsonObject asLoaded;
	private Supplier<Menu> menu;

	/**
	 * @param upgrade   changes settings from an older version, and returns whether they were that old
	 * @param ifMissing makes the settings when there is no file yet
	 */
	public ConfigFile(Path file, Class<T> type, Predicate<JsonObject> upgrade, Supplier<T> ifMissing) {
		this.file = file;
		this.config = load(file, type, upgrade, ifMissing);
		config.saveRunnables.add(this::save); // MoulConfig runs this when its screen closes.
	}

	private T load(Path file, Class<T> type, Predicate<JsonObject> upgrade, Supplier<T> ifMissing) {
		if (!Files.exists(file)) return ifMissing.get();
		try {
			JsonObject settings = GSON.fromJson(Files.readString(file), JsonObject.class);
			if (settings != null && upgrade.test(settings)) {
				// In case I want to go back to the older version.
				Files.copy(file, file.resolveSibling("old-" + file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			}
			T loaded = GSON.fromJson(settings, type);
			if (loaded != null) {
				asLoaded = settings;
				return loaded;
			}
		} catch (IOException | RuntimeException e) {
			BrokenFile.keep(file, e);
		}
		return ifMissing.get();
	}

	public T config() {
		return config;
	}

	public void save() {
		try {
			Files.createDirectories(file.getParent());
			// Written next to it first, so quitting halfway can't leave half a file.
			Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(temporary, GSON.toJson(config) + "\n");
			Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			ModLog.LOGGER.error("Could not save {}", file, e);
		}
	}

	/** The settings as they were in the file when the game started, or null if there was none that we could read. */
	public JsonObject asLoaded() {
		return asLoaded;
	}

	/** @param pages makes the pages of the settings screen, each time it opens */
	public void showWith(Supplier<Menu> pages) {
		menu = pages;
	}

	/** @param place a page or a line, as in Menu.find, or null for the first page */
	public void openScreen(String place) {
		Minecraft.getInstance().gui.setScreen(screen(place, null));
	}

	/** @param parent the screen to go back to, or null for the game */
	public Screen screen(String place, Screen parent) {
		return new MoulConfigScreenComponent(Component.empty(), new GuiContext(new GuiElementComponent(MenuScreen.of(menu.get(), config, place))), parent);
	}
}
