package ollie.highblock;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import ollie.highblock.core.IslandDetector;
import ollie.highblock.core.ModChat;
import ollie.highblock.core.ToggleKey;

import net.minecraft.network.chat.Component;

/** What the mod says about itself: a question the very first time, help, and why nothing shows when it can't see the island. */
class Welcome {
	/** @param name with the slash */
	record Command(String name, String what) {
	}

	private static final String COMMAND = "/" + HighBlock.COMMAND;
	static final List<Command> COMMANDS = List.of(new Command(COMMAND, "settings"),
			new Command(COMMAND + " edit", "move and scale the panels"),
			new Command(COMMAND + " history", "your last sessions and your best"),
			new Command(COMMAND + " drops", "your last rare drops"),
			new Command(COMMAND + " woods", "coins per hour of each wood"),
			new Command(COMMAND + " time", "where your time goes"),
			new Command(COMMAND + " milestones", "your next tree gift milestones"),
			new Command(COMMAND + " weight", "the parts of your foraging weight"),
			new Command(COMMAND + " mods", "what you can turn off in other mods"),
			new Command(COMMAND + " demo", "try the sounds and alerts"),
			new Command(COMMAND + " setup", "the recommended setup, or everything off"),
			new Command(COMMAND + " help", "this list"));

	private final ModConfig config;
	private final Runnable save;
	private final IslandDetector islands;
	private final Consumer<Component> chat;
	private boolean saidWhy;

	Welcome(ModConfig config, Runnable save, IslandDetector islands, Consumer<Component> chat) {
		this.config = config;
		this.save = save;
		this.islands = islands;
		this.chat = chat;
	}

	/** Call every tick while I'm in a world. */
	void tick() {
		if (config.askSetup && islands.onSkyblock()) {
			config.askSetup = false; // Once. Until they choose, they have the recommended setup.
			save.run();
			Setup.question().forEach(chat);
		}
		if (islands.isAreaMissing() && !saidWhy) {
			saidWhy = true; // Once per launch.
			chat.accept(ModChat.line("I can't see which island you're on, so foraging stays off. Turn on the \"Area\" line in Hypixel's tab list settings."));
		}
	}

	static List<Component> help() {
		List<Component> lines = new ArrayList<>();
		lines.add(ModChat.line("Commands and keys"));
		COMMANDS.forEach(command -> lines.add(ModChat.command(command.name(), command.what())));
		lines.add(ModChat.line("Keys: " + ToggleKey.overview() + ". You can change them in the ").copy().append(ModChat.settings("data/Keys")));
		return lines;
	}
}
