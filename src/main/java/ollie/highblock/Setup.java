package ollie.highblock;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.google.gson.JsonObject;

import ollie.highblock.core.ModChat;
import ollie.highblock.core.SettingsJson;
import ollie.highblock.core.UndoFile;
import ollie.highblock.core.menu.MenuLine;

import net.minecraft.network.chat.Component;

/** Turns everything off, or takes the recommended setup. How it was before goes into a file first, so Undo also works after a restart. */
final class Setup {
	private static final String COMMAND = "/" + HighBlock.COMMAND + " setup";

	private final ModConfig config;
	private final Runnable save;
	private final Consumer<Component> chat;
	private final UndoFile undos;

	Setup(ModConfig config, Path undoFile, Runnable save, Consumer<Component> chat) {
		this.config = config;
		this.save = save;
		this.chat = chat;
		undos = new UndoFile(undoFile);
	}

	private List<MenuLine> features() {
		return SettingsMenu.create(config, this, "").features();
	}

	/** Colours, sizes, keys and what I logged stay. Trees are still counted, so no totals get lost. */
	void turnAllOff() {
		change("Turn off all features", "I turned every feature off. Turn on what you like with /" + HighBlock.COMMAND + ", or get your old settings back:", () -> {
			features().forEach(MenuLine::turnOff);
			config.newFeaturesOff = true;
		});
	}

	void useRecommended() {
		change("Use the recommended setup", "I changed your settings to the recommended setup. To get your own back:", () -> {
			SettingsJson.write(Defaults.read(), config);
			config.newFeaturesOff = false;
		});
	}

	private void change(String what, String done, Runnable how) {
		JsonObject before = new JsonObject();
		before.addProperty("before", what);
		before.add("settings", SettingsJson.read(config));
		if (!undos.add(before)) {
			chat.accept(ModChat.line("I could not save how it is now, so I changed nothing."));
			return;
		}
		how.run();
		config.repair();
		save.run();
		chat.accept(ModChat.line(done + " ").copy().append(ModChat.button("Undo", COMMAND + " undo", "Puts all settings back")));
	}

	void undo() {
		JsonObject last = undos.last();
		if (last == null) {
			chat.accept(ModChat.line("There is nothing to undo."));
			return;
		}
		SettingsJson.write(last.getAsJsonObject("settings"), config);
		config.repair();
		save.run();
		undos.removeLast();
		chat.accept(ModChat.line("Your settings are back to before \"" + last.get("before").getAsString() + "\"."));
	}

	/** All settings, and what I can undo, to put back later. */
	JsonObject aside() {
		JsonObject aside = new JsonObject();
		aside.add("settings", SettingsJson.read(config));
		aside.add("undos", undos.copy());
		return aside;
	}

	void putBack(JsonObject aside) {
		SettingsJson.write(aside.getAsJsonObject("settings"), config);
		config.repair();
		save.run();
		undos.replace(aside.getAsJsonArray("undos"));
	}

	/** For the line on the settings screen, which asks every frame. */
	String undoText() {
		JsonObject last = undos.last();
		return last == null ? "Nothing to undo" : "Back to before \"" + last.get("before").getAsString() + "\"";
	}

	/** Who turned everything off doesn't want surprises from a new version either. */
	void turnOffWhatIsNew(JsonObject asLoaded) {
		if (!config.newFeaturesOff || asLoaded == null) return;
		Map<Object, List<String>> paths = SettingsJson.paths(config);
		for (MenuLine feature : features()) {
			if (SettingsJson.find(asLoaded, paths.get(feature.owner()), feature.getField().getName()) == null) feature.turnOff();
		}
	}

	/** The question for new players, also with /highblock setup. */
	static List<Component> question() {
		return List.of(ModChat.line("Welcome! I count your trees and profit, show what your next hit takes, and tell you when a tree will fall by itself. How do you want to start?"),
				Component.literal("  ").append(ModChat.button("Use the recommended setup", COMMAND + " recommended", "What HighTierNon, who made this mod, uses"))
						.append("  ").append(ModChat.button("Start with everything off", COMMAND + " off", "Then turn on only what you want")),
				ModChat.command("/" + HighBlock.COMMAND, "opens the settings, for everything else"));
	}
}
