package ollie.highblock.features.foraging;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;

import ollie.highblock.core.PriceTable;
import ollie.highblock.core.Tally;
import ollie.highblock.core.ChatText;
import ollie.highblock.core.Core;
import ollie.highblock.core.Guard;
import ollie.highblock.core.ItemIcons;
import ollie.highblock.core.Island;
import ollie.highblock.core.JsonLines;
import ollie.highblock.core.ModChat;
import ollie.highblock.core.Moment;
import ollie.highblock.core.Price;
import ollie.highblock.core.PriceSource;
import ollie.highblock.core.ToggleKey;
import ollie.highblock.core.imports.SkyHanniFile;
import ollie.highblock.core.imports.Snapshots;
import ollie.highblock.core.panel.PanelStyle;
import ollie.highblock.core.panel.TextPanel;
import ollie.highblock.core.pictures.Pictures;
import ollie.highblock.features.foraging.helpers.IslandHelpers;
import ollie.highblock.features.foraging.insights.Milestones;
import ollie.highblock.features.foraging.insights.Swoop;
import ollie.highblock.features.foraging.insights.TimeLost;
import ollie.highblock.features.foraging.insights.WoodRates;
import ollie.highblock.features.foraging.levels.Levels;
import ollie.highblock.features.foraging.sessions.Sessions;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Starts everything about foraging and connects it to Fabric's events. The logic lives in the other classes. */
public class ForagingFeature {
	private static final Map<String, Item> ICON_STAND_INS = Map.of(
			"Tender Wood", Items.STRIPPED_OAK_WOOD, "Vinesap", Items.VINE, "Deep Root", Items.HANGING_ROOTS,
			"Stretching Sticks", Items.STICK, "Common Sweep Booster", Items.EXPERIENCE_BOTTLE,
			"Common Foraging Wisdom Booster", Items.EXPERIENCE_BOTTLE, "Signal Enhancer", Items.REPEATER,
			"Tree the Fish", Items.TROPICAL_FISH);

	private static final int MANGO = 0xFDBE02;

	private final Tracker tracker;
	private final JsonLines chopLog;
	private final JsonLines doneLog;
	private final Supplier<PriceSource> prices;
	private final Supplier<PriceTable> pricesNow;
	private final Runnable saveSettings;
	private final LiveTrees liveTrees;
	private final LogLooks looks;
	private final MovingLogs movingLogs;
	private final SweepArea sweepArea;
	private final TreeStatsTag treeStats;
	private final IslandStats islandStats;
	private final Swoop swoop;
	private final IslandHelpers helpers;
	private final Levels levels;
	private final Sessions sessions;
	private final TreeStore store;
	private final ForagingConfig config;
	private final TrackerPanel panel;
	private final List<TextPanel> textPanels;
	private final SkyHanniImport skyHanni;
	private final Consumer<String> openPage;
	private final ForagingConfig.ChatPage chat;

	public ForagingFeature(Core core, ForagingConfig config, ForagingConfig.TrackerPage start) {
		Path folder = core.data().resolve("foraging");
		chat = config.chat;
		core.prices().addIds(GameItem.ids());
		core.prices().addIds(TreeType.LOG_IDS);
		this.config = config;
		store = TreeStore.load(folder.resolve("trees.json"), BuiltInTrees.load());
		ChopTracker chops = new ChopTracker(core.islands(), store);
		chopLog = new JsonLines(folder.resolve("chops.jsonl"));
		doneLog = new JsonLines(folder.resolve("done.jsonl")); // Written by LiveTrees; we only read it.
		prices = () -> core.general().prices;
		pricesNow = core.prices()::latest;
		saveSettings = core.config()::save;
		Snapshots snapshots = new Snapshots(folder.resolve("import.json"));
		tracker = new Tracker(chopLog, new JsonLines(folder.resolve("logs.jsonl")), folder.resolve("extra.json"),
				snapshots, core.prices(), () -> core.general().pauseAfterSeconds * 1000L, core.profiles()::current, store::averageSize);
		LongSupplier pauseAfterMs = () -> core.general().pauseAfterSeconds * 1000L;
		LivePace pace = new LivePace(folder.resolve("pace.json"), pauseAfterMs);
		// SkyHanni is only read, never changed.
		SkyHanniFile skyHanniFile = new SkyHanniFile(FabricLoader.getInstance().getConfigDir().resolve("skyhanni/config.json"));
		levels = new Levels(config.levels, folder.resolve("levels.json"), core.profiles()::current, skyHanniFile, this::milestonesDone, pauseAfterMs);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Guard.run("saving the level", levels::save));
		swoop = new Swoop(folder.resolve("swoop.json"), core.profiles()::current);
		tracker.fillInFrom(type -> {
			Swoop.Gifts gifts = config.skyHanni.fillIn ? swoop.gifts(type) : null;
			return gifts == null ? 0 : gifts.count();
		});
		ItemIcons icons = new ItemIcons("/assets/highblock/icons.json", ICON_STAND_INS);
		helpers = new IslandHelpers(core, folder, config.helpers, swoop::style, name -> icons.get(Minecraft.getInstance(), name), this::regrowing, (type, pos) -> store.find(type, pos) != null);
		sessions = new Sessions(config.sessions, new JsonLines(folder.resolve("sessions.jsonl")), chopLog, core.profiles()::current);
		WhileChopping chopping = new WhileChopping(core.islands(), () -> config.tracker.onlyChopping);
		panel = new TrackerPanel(core, config.tracker, start.position, tracker, pace, chopping::shows, icons);
		core.panels().add(panel);
		ForagingConfig.TrackerPage panels = config.tracker;
		textPanels = List.of(
				new TextPanel("foraging_level", "Level", panels.levelPosition, start.levelPosition, () -> panels.levelPanel && chopping.shows(),
						() -> lines(PanelStyle.TITLE, levels.lines(), config.levels.milestones ? Milestones.near(swoop::gifts) : List.of(), sessions.lines()), () -> core.general().boldText, () -> core.config().openScreen("levels")),
				new TextPanel("foraging_buffs", "Buffs", panels.buffsPosition, start.buffsPosition, () -> panels.buffsPanel && chopping.shows(),
						() -> lines(PanelStyle.TITLE, helpers.lines()), () -> core.general().boldText, () -> core.config().openScreen("panels/buffsPanel")),
				new TextPanel("foraging_dye", "Mango Dye", panels.dyePosition, start.dyePosition, () -> panels.dyeMeter && chopping.shows(),
						() -> lines(MANGO, dyeLines(tracker.dyeMeter())), () -> core.general().boldText, () -> core.config().openScreen("panels/dyeMeter")));
		textPanels.forEach(core.panels()::add);
		skyHanni = new SkyHanniImport(core.profiles(), snapshots, skyHanniFile, tracker, config.skyHanni, core.config()::save);
		openPage = core.config()::openScreen;
		config.colors.style = core.highlights().config();
		config.skyHanni.start = skyHanni::askNow;
		config.skyHanni.undo = skyHanni::undoNow;
		Consumer<Component> show = ModChat::show;
		GiftChat giftChat = new GiftChat(show, config.chat::giftFormat, (name, amount) -> config.drops.mentions(name, amount, this::worthOfOne));
		SweepChat sweepChat = new SweepChat(show);
		TreeHighlighter treeHighlight = new TreeHighlighter(core.islands(), store, config, core.highlights().config(), this::isMarked);
		core.highlights().add(treeHighlight::addTo); // First, so the others are on top.
		liveTrees = new LiveTrees(core.islands(), store, folder, config, core.highlights(),
				tree -> tracker.usualWorth(tree.type(), tree.blocks().size(), core.general().prices),
				tree -> tracker.usualChopMs(tree.type(), tree.blocks().size()), saveSettings);
		Pictures pictures = new Pictures(core.folder().resolve("textures"));
		pictures.register();
		config.colors.looks.openFolder = pictures::openFolder;
		config.colors.looks.load = () -> pictures.reload(lines -> lines.forEach(line -> show.accept(ModChat.line(line))));
		looks = new LogLooks(config.colors.looks, pictures);
		movingLogs = new MovingLogs(config.colors.looks);
		core.highlights().setPictures(pictures);
		sweepArea = new SweepArea(config.sweepArea, core.highlights().config(), store::find, liveTrees::nextLogs, liveTrees::going);
		core.highlights().add((layers, camera, screenHeight) -> sweepArea.addTo(layers, screenHeight));
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> Guard.run("moving logs", () -> movingLogs.draw(context)));
		TreeStats stats = new TreeStats(chopLog.readAll());
		Function<JsonObject, Double> coins = line -> tracker.coinsOf(line, core.general().prices);
		treeStats = new TreeStatsTag(config.trees, stats, coins);
		islandStats = new IslandStats(config.islandStats, stats, coins, () -> pricesNow(core), swoop::gifts, (type, logged) -> allTime(core.prices().latest(), type, logged));
		core.highlights().addText(islandStats::drawText);
		core.highlights().add(treeStats::addTo);
		core.highlights().addText(treeStats::drawText);
		SessionRecap recap = new SessionRecap(show, sessions::save, pauseAfterMs);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Guard.run("saving the session", recap::finish));
		GiftTracker gifts = new GiftTracker(core.islands(), core.profiles(), store, chopLog, tracker, () -> config.chat.savedLine,
				(gift, line) -> {
					if (gift.rewardCount() != null) giftChat.saved(gift, tracker.worthOf(line, core.general().prices), Moment.now());
					liveTrees.onGift(gift);
					levels.onTree(line);
					swoop.onTree(line);
					treeStats.onTree(line);
					islandStats.onTree();
					helpers.onGift(Tracker.rareDrops(line, (name, amount) -> config.drops.mentions(name, amount, this::worthOfOne)), gift.rawLines());
					// Many small trees with no gift: next to the ones of Galatea their pace says nothing.
					if (!TreeType.fromLine(line).map(TreeType::givesGifts).orElse(true)) return;
					double steady = tracker.steadyWorth(line, core.general().prices);
					pace.onTree(steady, Moment.now());
					Double worth = tracker.worthOf(line, core.general().prices).coins();
					sessions.onTree();
					recap.onTree(worth == null ? 0 : worth, Sessions.wayMs(line), Tracker.rareDrops(line), Moment.now());
				});
		connectButtons(config.chat, core, show);
		connectPresets(core, config);

		config.trees.key = new ToggleKey("key.foraging.highlight", InputConstants.KEY_H, () -> {
			config.trees.highlight = !config.trees.highlight;
			core.config().save();
			return "Tree colours " + (config.trees.highlight ? "on" : "off");
		});
		config.chat.key = new ToggleKey("key.foraging.sweep_messages", InputConstants.KEY_J, () -> {
			config.chat.sweep = config.chat.sweep.next();
			core.config().save();
			return "Sweep details: " + config.chat.sweep;
		});
		config.tracker.key = new ToggleKey("key.foraging.panel", InputConstants.KEY_U, () -> {
			config.tracker.show = !config.tracker.show;
			core.config().save();
			return "Tracker panel " + (config.tracker.show ? "on" : "off");
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			Island island = core.islands().current();
			// Each on its own, so that a problem in one doesn't stop the others.
			Guard.run("chopped trees", () -> chops.tick(client));
			Guard.run("gifts in chat", giftChat::tick);
			Guard.run("sweeps in chat", () -> sweepChat.tick(Moment.now()));
			Guard.run("gifts", () -> gifts.tick(client)); // After chops, so a tree that just broke is already stored.
			Guard.run("live trees", () -> liveTrees.tick(client));
			Guard.run("island helpers", () -> helpers.tick(client));
			Guard.run("Swoop's menu", () -> swoop.tick(client));
			Guard.run("the level", () -> levels.tick(client));
			Guard.run("sessions", sessions::tick);
			Guard.run("colours", config.colors::tick);
			Guard.run("tree colours", () -> treeHighlight.tick(client.level));
			Guard.run("log looks", () -> looks.tick(client.level, island, store.trees()));
			Guard.run("moving logs", () -> movingLogs.tick(client.level, island, store.trees(), client.player == null ? Vec3.ZERO : client.player.position()));
			Guard.run("the sweep area", () -> sweepArea.tick(client, island));
			Guard.run("tree stats", () -> treeStats.tick(client, island, store));
			Guard.run("island stats", () -> islandStats.tick(client, island));
			Guard.run("the recap", () -> recap.tick(client.level != null, island != null, config.chat.recap, config.sessions.wasted, Moment.now()));
			if (island != null) Guard.run("prices", core.prices()::tick);
			Guard.run("the import", () -> skyHanni.tick(client));
			Guard.run("the tracker", tracker::tick);
			Guard.run("while chopping", () -> chopping.tick(client, Moment.now()));
			textPanels.forEach(one -> Guard.run("the panel " + one.id(), one::tick)); // First, as the tracker leaves room for them.
			Guard.run("the tracker panel", panel::tick);
		});

		// Fires when I start hitting a block. In singleplayer the server side fires it too, hence the check.
		// PASS means "carry on as normal": the mod only watches the hit.
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
			if (level.isClientSide()) Guard.run("a hit", () -> {
				chops.onHit(level, pos);
				gifts.onHit(level, pos);
				liveTrees.onHit(level, pos);
				TreeType type = TreeType.of(core.islands().current(), level.getBlockState(pos).getBlock());
				if (type != null) {
					helpers.onHit(type, pos);
					if (type.givesGifts()) {
						pace.onHit(Moment.now());
						recap.onHit(Moment.now());
					}
					levels.onHit();
					chopping.onHit(Moment.now());
				}
			});
			return InteractionResult.PASS;
		});

		// ALLOW_GAME asks every mod whether to show a message. We say no to the lines that we show
		// shorter. We also read messages here, because the later events are skipped for hidden messages, and other mods
		// (SkyHanni) hide the gift.
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			// "Overlay" is the text above the hotbar. Gifts are never sent there.
			if (overlay) {
				Guard.run("the text above the hotbar", () -> levels.onBar(ChatText.plain(message)));
				return true;
			}
			// If one of these goes wrong, the message shows as it came.
			Guard.run("contest bests", () -> levels.onChat(ChatText.plain(message)));
			Guard.run("messages for live trees", () -> liveTrees.onMessage(message));
			if (Guard.ask("messages for the helpers", false, () -> helpers.onMessage(message))) return false;
			boolean isSweep = Guard.ask("messages of gifts", false, () -> gifts.onMessage(Minecraft.getInstance().level, message));
			if (isSweep) return Guard.ask("sweeps in chat", true, () -> sweepChat.accept(ChatText.plain(message), config.chat.sweep, Moment.now()));
			return core.islands().current() == null || Guard.ask("gifts in chat", true, () -> giftChat.accept(message, config.chat.gifts, Moment.now()));
		});
	}

	/** Changes when the prices do. */
	private static Object pricesNow(Core core) {
		PriceTable latest = core.prices().latest();
		return List.of(latest == null ? 0L : latest.updatedMs(), core.general().prices, core.general().auctionPrices);
	}

	@SafeVarargs
	private static List<TextPanel.Line> lines(int color, List<PanelLine>... parts) {
		return Stream.of(parts).flatMap(List::stream).map(line -> new TextPanel.Line(line.left(), line.right(), line.color() == PanelLine.USUAL ? color : line.color())).toList();
	}

	private static List<PanelLine> dyeLines(DyeMeter meter) {
		return meter.trees() == 0 ? List.of() : List.of(new PanelLine(DyeMeter.DYE + String.format(Locale.ROOT, meter.trees() == 1 ? " (%,d tree)" : " (%,d trees)", meter.trees()), DyeMeter.text(meter.chanceSoFar())));
	}

	private static void connectPresets(Core core, ForagingConfig config) {
		ForagingConfig.PresetButtons buttons = config.tracker.presets;
		AtomicReference<List<Boolean>> before = new AtomicReference<>(List.of());
		Function<Preset, Runnable> use = preset -> () -> {
			before.set(preset.apply(config));
			core.config().save();
		};
		buttons.simple = use.apply(Preset.SIMPLE);
		buttons.money = use.apply(Preset.MONEY);
		buttons.levels = use.apply(Preset.LEVELS);
		buttons.everything = use.apply(Preset.EVERYTHING);
		buttons.undo = () -> {
			Preset.undo(config, before.getAndSet(List.of()));
			core.config().save();
		};
	}

	private static void connectButtons(ForagingConfig.ChatPage chat, Core core, Consumer<Component> show) {
		chat.preview = () -> GiftText.sample(chat.giftFormat()).forEach(show);
		chat.custom.copy = () -> {
			chat.custom.format = chat.giftFormat();
			chat.look = GiftLook.CUSTOM;
			Minecraft.getInstance().keyboardHandler.setClipboard(chat.custom.format);
			core.config().save();
		};
		chat.custom.paste = () -> {
			String copied = Minecraft.getInstance().keyboardHandler.getClipboard().strip();
			if (copied.isEmpty()) return;
			chat.custom.format = copied.replaceAll("\\R", "\\\\n"); // A real new line means the same.
			chat.look = GiftLook.CUSTOM;
			core.config().save();
		};
		chat.custom.reset = () -> {
			chat.custom.format = GiftLook.STARS_FIRST.format();
			core.config().save();
		};
	}

	/** What one of a drop is worth, or null if there is no price. */
	private Double worthOfOne(String name) {
		PriceTable latest = pricesNow.get();
		Price price = latest == null ? null : latest.price(name, prices.get());
		return price == null ? null : price.coins();
	}

	/** After a click on a drop in chat. */
	public void mention(String drop, boolean on) {
		if (GiftText.isDye(drop)) {
			ModChat.show(ModChat.line("A dye always shows."));
			return;
		}
		config.drops.turn(drop, on);
		saveSettings.run();
		ModChat.show(on ? ModChat.line("I will mention " + drop + " again.")
				: ModChat.line("I won't mention " + drop + " any more. It still counts. ").copy().append(ModChat.button("Undo", "/highblock mention " + drop, "Mention it again"))
						.append(" ").append(ModChat.settings("chat/Drops to mention")));
	}

	/** For the game test. */
	public void openPage(String name) {
		openPage.accept(name);
	}

	/** For the game test. */
	public ForagingConfig.ChatPage chatSettings() {
		return chat;
	}

	/** For the game test. */
	public SkyHanniImport skyHanni() {
		return skyHanni;
	}

	/** For the game test. */
	public TreeStore trees() {
		return store;
	}

	/** For the game test. */
	public BlockPos nextTree() {
		return liveTrees.nextTree();
	}

	/** Shows every signal once, to try them without waiting for the real thing. */
	public void demo() {
		helpers.demo(levels::demo);
	}

	/** /highblock woods */
	public void showWoods() {
		say("Coins per hour, with the way between trees", WoodRates.lines(WoodRates.of(chopLog.readAll(), line -> tracker.coinsOf(line, prices.get()))));
	}

	/** /highblock time */
	public void showTime() {
		say("Where your time goes, per tree", TimeLost.lines(chopLog.readAll(), doneLog.readAll()));
	}

	/** /highblock milestones */
	public void showMilestones() {
		say("Tree gift milestones", "levels/milestones", Milestones.lines(swoop::gifts));
	}

	/** /highblock weight */
	public void showWeight() {
		say("Foraging weight", "levels/weight", levels.weightLines());
	}

	/** Null if I never opened that menu. */
	private Boolean milestonesDone(TreeType type) {
		Swoop.Gifts mine = swoop.gifts(type);
		return mine == null ? null : mine.next() == 0;
	}

	private static void say(String title, List<String> lines) {
		say(title, null, lines);
	}

	/** @param settings the line on the settings screen that goes with it, or null */
	private static void say(String title, String settings, List<String> lines) {
		ModChat.show(settings == null ? ModChat.line(title) : ModChat.line(title + "  ").copy().append(ModChat.settings(settings)));
		lines.forEach(line -> ModChat.show(ModChat.line(line)));
	}

	/** What I did before. */
	public Sessions sessions() {
		return sessions;
	}

	/** For the game test. */
	public IslandHelpers helpers() {
		return helpers;
	}

	/** When the tree I hit is back, or null if we don't know. */
	private String regrowing() {
		return liveTrees.hitIsBackIn();
	}

	private boolean isMarked(Tree tree) {
		return liveTrees.isMarked(tree);
	}

	/** For the game test. */
	public List<Tree> doneTrees() {
		return liveTrees.done();
	}

	/** For the game test. */
	public List<Tree> notDoneTrees() {
		return liveTrees.notDone();
	}

	/** For the game test. */
	public ForagingConfig settings() {
		return config;
	}

	/** For the game test: what looking at all trees costs, in milliseconds. */
	public double watchTime(Minecraft client, int times) {
		long start = System.nanoTime();
		for (int i = 0; i < times; i++) liveTrees.tick(client);
		return (System.nanoTime() - start) / 1e6 / times;
	}

	/** For the game test: the name of the picture that is drawn on this log, or null. */
	public String pictureOf(BlockPos pos, BlockState state) {
		return looks.pictureOf(pos, state);
	}

	/** For the game test: how many trees have a moving look now. */
	public int movingTrees() {
		return movingLogs.trees();
	}

	/** For the game test. */
	public List<BlockPos> sweepArea() {
		return sweepArea.area();
	}

	/** For the game test: as if I got this from a tree. */
	public void addToStats(JsonObject line) {
		treeStats.onTree(line);
	}

	/** For the game test. */
	public List<String> statLines() {
		return treeStats.lines().stream().map(TreeStatsTag.Line::text).toList();
	}

	/** For the game test. */
	public List<String> islandLines(TreeType type) {
		return islandStats.shown().getOrDefault(type, List.of()).stream().map(IslandStats.Line::text).toList();
	}

	/** For the game test. */
	public int dyeTrees() {
		return treeStats.golden().size();
	}

	/** For the game test: the block a log is drawn as. */
	public BlockState lookOf(BlockPos pos, BlockState state) {
		return looks.lookOf(pos, state);
	}

	/** For the game test. */
	public Tracker tracker() {
		return tracker;
	}

	/** For the game test. */
	public TrackerPanel panel() {
		return panel;
	}

	/** The total of one wood, with what I imported. Null if my own log has it all. */
	private IslandStats.AllTime allTime(PriceTable latest, TreeType type, int logged) {
		Tally tally = tracker.total().get(type);
		if (tally.trees() <= logged) return null;
		return new IslandStats.AllTime(tally.trees(), latest == null ? null : Tracker.coins(tally, latest, prices.get()));
	}
}
