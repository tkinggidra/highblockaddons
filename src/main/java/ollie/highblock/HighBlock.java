package ollie.highblock;

import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import ollie.highblock.core.ChatText;
import ollie.highblock.core.ConfigFile;
import ollie.highblock.core.Core;
import ollie.highblock.core.GeneralConfig;
import ollie.highblock.core.Guard;
import ollie.highblock.core.IslandDetector;
import ollie.highblock.core.ModChat;
import ollie.highblock.core.UndoFile;
import ollie.highblock.core.Updates;
import ollie.highblock.core.mods.KnownMods;
import ollie.highblock.core.PriceService;
import ollie.highblock.core.ProfileDetector;
import ollie.highblock.core.ToggleKey;
import ollie.highblock.core.highlight.Highlights;
import ollie.highblock.core.panel.ItemPicture;
import ollie.highblock.core.panel.LayoutEditor;
import ollie.highblock.core.panel.PanelHost;
import ollie.highblock.core.panel.Panels;
import ollie.highblock.features.foraging.ForagingFeature;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Entry point. Makes the core and hands it to each feature. */
public class HighBlock implements ClientModInitializer {
	/** Opens the settings. With "edit" behind it the layout editor, and with "help" a list in chat. */
	static final String COMMAND = "highblock";

	private static ForagingFeature foraging;
	private static ConfigFile<ModConfig> config;
	private static Setup setup;
	private static Panels panels;
	private static Highlights highlights;
	private static GeneralConfig general;

	@Override
	public void onInitializeClient() {
		Path configs = FabricLoader.getInstance().getConfigDir();
		Path folder = configs.resolve("highblock");
		OldFolder.copy(configs.resolve("foraging"), folder);
		Path oldSettings = folder.resolve("foraging/settings.json");
		boolean firstTime = !Files.exists(folder.resolve("config.json")) && !Files.exists(oldSettings);
		config = new ConfigFile<>(folder.resolve("config.json"), ModConfig.class, SettingsUpgrade::upgrade,
				() -> OldSettings.read(oldSettings));
		ModConfig settings = config.config();
		general = settings.general;
		settings.repair();
		if (firstTime) settings.askSetup = true;
		setup = new Setup(settings, folder.resolve("undo-setup.json"), config::save, ModChat::show);
		setup.turnOffWhatIsNew(config.asLoaded());
		OtherMods others = new OtherMods(KnownMods.installed(), settings.foraging, new UndoFile(folder.resolve("undo-mods.json")), ModChat::show);
		Updates updates = new Updates(version(), System.getProperty("highblock.prices"), settings.general, config::save);
		config.showWith(() -> SettingsMenu.create(settings, setup, others, updates));

		IslandDetector islands = new IslandDetector();
		ClientTickEvents.END_CLIENT_TICK.register(client -> Guard.run("finding the island", () -> islands.tick(client)));
		// The tests set this property to a small server of their own, so they never need the internet.
		PriceService prices = new PriceService(folder.resolve("prices.json"), System.getProperty("highblock.prices"),
				() -> settings.general.auctionPrices);
		ProfileDetector profiles = new ProfileDetector();
		ClientTickEvents.END_CLIENT_TICK.register(client -> Guard.run("finding the profile", () -> profiles.tick(client)));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> profiles.forget());
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (!overlay) Guard.run("messages about the profile", () -> profiles.onMessage(ChatText.plain(message)));
			return true; // We only read it.
		});
		ItemPicture.register();
		panels = new Panels();
		new PanelHost(panels, config::save);
		highlights = new Highlights(settings.highlights);
		// The test kit sets this, so that made-up trees never end up between my real ones.
		Path data = Path.of(System.getProperty("highblock.data", folder.toString()));
		Core core = new Core(folder, data, settings.general, config, islands, profiles, prices, panels, highlights);

		// The features. A new one needs a line here and a field in ModConfig.
		foraging = new ForagingFeature(core, settings.foraging, Defaults.fresh().foraging.tracker);

		Runnable openSettings = () -> config.openScreen(null);
		Runnable editLayout = () -> Minecraft.getInstance().gui.setScreen(new LayoutEditor(panels, config::save));
		settings.general.editLayout = editLayout;
		settings.general.settingsKey = opens("key.highblock.settings", openSettings);
		settings.general.layoutKey = opens("key.highblock.layout", editLayout);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> dispatcher.register(ClientCommands.literal(COMMAND)
				.executes(context -> afterChat(openSettings))
				.then(ClientCommands.literal("settings").then(ClientCommands.argument("place", StringArgumentType.greedyString())
						.executes(context -> afterChat(() -> config.openScreen(StringArgumentType.getString(context, "place"))))))
				.then(ClientCommands.literal("setup").executes(context -> {
					Setup.question().forEach(ModChat::show);
					return 1;
				}).then(run("off", setup::turnAllOff)).then(run("recommended", setup::useRecommended)).then(run("undo", setup::undo)))
				.then(ClientCommands.literal("edit").executes(context -> afterChat(editLayout)))
				.then(ClientCommands.literal("demo").executes(context -> {
					foraging.demo();
					return 1;
				}))
				.then(ClientCommands.literal("history").executes(context -> {
					foraging.sessions().showHistory();
					return 1;
				}))
				.then(ClientCommands.literal("drops").executes(context -> {
					foraging.sessions().showDrops();
					return 1;
				}))
				.then(ClientCommands.literal("woods").executes(context -> {
					foraging.showWoods();
					return 1;
				}))
				.then(ClientCommands.literal("time").executes(context -> {
					foraging.showTime();
					return 1;
				}))
				.then(ClientCommands.literal("milestones").executes(context -> {
					foraging.showMilestones();
					return 1;
				}))
				.then(ClientCommands.literal("weight").executes(context -> {
					foraging.showWeight();
					return 1;
				}))
				.then(drop("hide", false)).then(drop("mention", true))
				.then(ClientCommands.literal("mods").executes(context -> {
					others.askAll();
					return 1;
				}).then(run("off", others::turnOffListed)).then(run("undo", others::undo)))
				.then(ClientCommands.literal("help").executes(context -> {
					Welcome.help().forEach(ModChat::show);
					return 1;
				}))));

		Welcome welcome = new Welcome(settings, config::save, islands, ModChat::show);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.player == null) return;
			Guard.run("the welcome", welcome::tick);
			if (islands.onSkyblock()) Guard.run("looking for a newer version", () -> updates.tick(ModChat::show));
		});
	}

	private static ToggleKey opens(String name, Runnable open) {
		return new ToggleKey(name, ToggleKey.NONE, () -> {
			open.run();
			return null;
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> run(String name, Runnable what) {
		return ClientCommands.literal(name).executes(context -> {
			what.run();
			return 1;
		});
	}

	/** For the clicks on a drop in chat. */
	private static LiteralArgumentBuilder<FabricClientCommandSource> drop(String name, boolean on) {
		return ClientCommands.literal(name).then(ClientCommands.argument("drop", StringArgumentType.greedyString()).executes(context -> {
			foraging.mention(StringArgumentType.getString(context, "drop"), on);
			return 1;
		}));
	}

	static String version() {
		return FabricLoader.getInstance().getModContainer("highblock").orElseThrow().getMetadata().getVersion().getFriendlyString();
	}

	/** Sending a command closes the chat, which would also close a screen that we open right now. */
	private static int afterChat(Runnable open) {
		Minecraft client = Minecraft.getInstance();
		client.schedule(open);
		return 1;
	}

	/** For the test kit, which shows me the setups without changing my settings for good. */
	public static JsonObject settingsAside() {
		return setup.aside();
	}

	public static void putSettingsBack(JsonObject aside) {
		setup.putBack(aside);
	}

	/** For Mod Menu. */
	static Screen settingsScreen(Screen parent) {
		return config.screen(null, parent);
	}

	/** For the game test. */
	public static ForagingFeature foraging() {
		return foraging;
	}

	/** For the game test. */
	public static Panels panels() {
		return panels;
	}

	/** For the game test. */
	public static Highlights highlights() {
		return highlights;
	}

	/** For the game test. */
	public static GeneralConfig general() {
		return general;
	}
}
