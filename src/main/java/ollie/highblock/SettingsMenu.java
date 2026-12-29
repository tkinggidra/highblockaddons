package ollie.highblock;

import static ollie.highblock.core.menu.MenuLine.banner;
import static ollie.highblock.core.menu.MenuLine.button;
import static ollie.highblock.core.menu.MenuLine.feature;
import static ollie.highblock.core.menu.MenuLine.featureWithAll;
import static ollie.highblock.core.menu.MenuLine.fold;
import static ollie.highblock.core.menu.MenuLine.foldAll;
import static ollie.highblock.core.menu.MenuLine.group;
import static ollie.highblock.core.menu.MenuLine.of;
import static ollie.highblock.core.menu.MenuLine.text;
import static ollie.highblock.core.menu.MenuLine.toggle;

import java.util.List;
import java.util.Map;

import ollie.highblock.core.GeneralConfig;
import ollie.highblock.core.Updates;
import ollie.highblock.core.highlight.HighlightConfig;
import ollie.highblock.core.menu.Menu;
import ollie.highblock.core.menu.MenuLine;
import ollie.highblock.core.menu.MenuPage;
import ollie.highblock.features.foraging.ColorsPage;
import ollie.highblock.features.foraging.DropsConfig;
import ollie.highblock.features.foraging.ForagingConfig;
import ollie.highblock.features.foraging.GameItem;
import ollie.highblock.features.foraging.GiftMessages;
import ollie.highblock.features.foraging.IslandStatsConfig;
import ollie.highblock.features.foraging.SweepMessages;
import ollie.highblock.features.foraging.helpers.HelpersConfig;
import ollie.highblock.features.foraging.helpers.MobAlert;
import ollie.highblock.features.foraging.insights.Overlap;
import ollie.highblock.features.foraging.levels.LevelsConfig;

/**
 * What is where on the settings screen. Only that: the settings themselves, with their names and texts, are in the config
 * classes, and moving a line here changes nothing in anyone's saved settings.
 *
 * "feature" is something the mod does, "of" is a choice about how. "Turn off all features" turns off every feature here.
 */
final class SettingsMenu {
	private static final String OUTLINE = "color purple outline glow border highlight";

	/** Where to look for what was on a page before 1.0.0-rc5. */
	private static final Map<String, List<String>> MOVED = Map.of("about", List.of("home", "foraging"), "data", List.of("general", "foraging"),
			"home", List.of("foraging", "general"), "panels", List.of("general"));

	private SettingsMenu() {
	}

	/** Without what other mods do, and without looking for a newer version. */
	static Menu create(ModConfig config, Setup setup, String version) {
		return create(config, setup, new OtherMods(Map.of(), config.foraging, null, line -> { }), new Updates(version, null, config.general, () -> { }));
	}

	/** Each skill has a page of its own, with more pages below it. */
	static Menu create(ModConfig config, Setup setup, OtherMods others, Updates updates) {
		ForagingConfig foraging = config.foraging;
		Menu menu = new Menu(List.of(home(config.general, setup, updates), foraging(config, others), trees(foraging).under("foraging"), islands(foraging).under("foraging"),
				panels(foraging).under("foraging"), levels(foraging).under("foraging"), chat(foraging).under("foraging"), looks(config).under("foraging"), general(config)), MOVED);
		for (Overlap.Same same : others.twice()) {
			MenuLine ours = menu.find(same.place());
			String text = ours.description();
			ours.describedBy(() -> others.isTwice(same) ? "Also in " + others.modName(same) + ". " + text : text);
		}
		return menu;
	}

	private static MenuPage home(GeneralConfig general, Setup setup, Updates updates) {
		updates.ask();
		MenuLine commands = fold("Commands", "Type them in chat");
		for (Welcome.Command command : Welcome.COMMANDS) commands.with(text(command.name(), command.what()));
		return new MenuPage("home", "Home", "Welcome to HighBlock",
				banner("Version", updates::title, updates::text).also("Changelog", () -> GeneralConfig.openLink(updates.changelog()), updates::knowsReleases)
						.also("Download page", () -> GeneralConfig.openLink(updates.downloadPage()), updates::isOld).words("version update about"),
				feature(general, "checkVersion").words("update github"),
				button("Turn off all features", "Then turn on what you like. Colours, keys and stats stay", "All off", setup::turnAllOff).words("disable everything reset"),
				button("Use the recommended setup", "Changes all settings except your keys", "Use", setup::useRecommended).words("default reset"),
				button("Undo", "", "Undo", setup::undo).describedBy(setup::undoText),
				commands,
				fold("What it sends", "Nothing about you, your profile or other players",
						text("Hypixel and SkyCofl", "It asks them for the prices of items"),
						text("GitHub", "It asks once per start if there is a newer version")).words("privacy network internet"),
				fold("Credits", "Who made what",
						text("Made by ollie", "Free and open: LGPL-3.0"),
						text("Settings screen by MoulConfig", "By Moulberry, nea89 and the NotEnoughUpdates contributors, LGPL-3.0"),
						text("LibNinePatch", "By Juuz, MPL-2.0. Part of MoulConfig"),
						of(general, "openSkyCofl"),
						text("Not by Hypixel", "Not affiliated with or endorsed by Hypixel")).words("about license used software"),
				button("Something wrong?", "Tell me on GitHub, or look at the code", "Open GitHub", () -> GeneralConfig.openLink(Updates.PAGE)).words("bug issue report source"));
	}

	/** The same settings as on the pages below it, not copies. A click on a name goes there. */
	private static MenuPage foraging(ModConfig config, OtherMods others) {
		ForagingConfig foraging = config.foraging;
		HelpersConfig helpers = foraging.helpers;
		return new MenuPage("foraging", "Foraging", "The big features. Click a name for its details",
				of(foraging.tracker, "show").leadsTo("panels/show"),
				of(foraging.tracker, "levelPanel").called("Level and weight", "A panel with your level and weight").leadsTo("panels/levelPanel"),
				of(foraging.tracker, "buffsPanel").called("Contest and buffs", "A panel with your contest, perks, beacon and axe").leadsTo("panels/buffsPanel"),
				of(foraging.trees, "highlight").leadsTo("trees/highlight"),
				of(foraging.trees, "tags").leadsTo("trees/tags"),
				of(foraging.trees, "next").leadsTo("trees/next"),
				of(foraging.done, "show").called("Done signal", "Says when a tree falls. Needs Sweep Details (/treegifts)").leadsTo("trees/show"),
				of(foraging.sweepArea, "show").leadsTo("trees/Sweep border"),
				group("Honeyhives", "Queen Bee, and when all hives are back", of(helpers, "queenBee"), of(helpers.hiveSound, "on")).leadsTo("islands/queenBee"),
				group("Plants", "Marks veilshrooms, sea lumies and lushlilac", of(helpers, "veilshrooms"), of(helpers, "seaLumies"), of(helpers, "lushlilac")).leadsTo("islands/veilshrooms"),
				foldAll(foraging.tracker, "presets").words("simple money everything"),
				otherMods(others),
				fold("Numbers and data", "Import from SkyHanni, and what is saved", of(foraging.skyHanni, "start").words("skyhanni"), feature(foraging.skyHanni, "ask").words("import"),
						of(foraging.skyHanni, "undo").words("skyhanni"), of(foraging.skyHanni, "fillIn").words("missing total"),
						feature(foraging.done.advanced, "record").words("data sweep research")));
	}

	private static MenuLine otherMods(OtherMods others) {
		List<Overlap.Same> twice = others.twice();
		MenuLine line = fold("Other mods", "").describedBy(() -> {
			long now = twice.stream().filter(others::isTwice).count();
			return now == 0 ? "None of them does what we do" : "What they do and we do too: " + now;
		});
		if (!twice.isEmpty()) line.with(text("Turn off all of these", "First shows in chat what changes").also("Show list", others::askAllFromMenu, () -> twice.stream().anyMatch(others::isTwice)));
		for (Overlap.Same same : twice) {
			line.with(text(others.name(same), "").describedBy(() -> others.state(same)).also("Turn off", () -> others.turnOff(same), () -> others.canTurnOff(same) && others.isTwice(same))
					.also("Show me", () -> others.show(same)));
		}
		return line.with(button("Undo in other mods", "", "Undo", others::undo).describedBy(others::undoText)).words("skyhanni skyblocker skyocean duplicate twice");
	}

	private static MenuPage trees(ForagingConfig foraging) {
		HelpersConfig helpers = foraging.helpers;
		return new MenuPage("trees", "Trees", "What you see on and about trees",
				feature(foraging.trees, "highlight").words("highlight glow outline paint").with(of(foraging.trees, "colourBySize")),
				feature(foraging.trees, "tags").words("timer respawn name tag").with(of(foraging.trees, "tagCount").words("regrow")),
				feature(foraging.trees, "next").words("route closest target"),
				feature(foraging.done, "show").words("finish tick leave").with(of(foraging.done, "look").words("done"), of(foraging.done, "mangroves").words("done")),
				feature(foraging.sweepArea, "show").words("area outline logs"),
				feature(helpers, "styleTip").words("swoop bottom top"),
				feature(helpers, "treeProgress").words("percent"),
				feature(helpers, "regrowTip").words("timer respawn regrow"),
				feature(foraging.trees, "stats").words("history hologram"),
				feature(foraging.trees, "dyeGlow").words("golden outline"));
	}

	private static MenuPage islands(ForagingConfig foraging) {
		HelpersConfig helpers = foraging.helpers;
		IslandStatsConfig stats = foraging.islandStats;
		return new MenuPage("islands", "Islands", "Moonglade Marsh and Torrhus Canyon",
				feature(helpers, "queenBee").words("honey hive"),
				of(helpers, "hiveLine").words("honeyhive bee tracer path guide"),
				feature(helpers, "veilshrooms").words("plant mushroom highlight"),
				feature(helpers, "seaLumies").words("plant highlight").with(of(helpers, "seaLumiesCount")),
				feature(helpers, "lushlilac").words("plant flower highlight"),
				feature(helpers, "beaconAlert").words("moonglade timer"),
				feature(helpers, "beaconTuning").words("moonglade solver"),
				fold("Heart of the Forest", "What you see in its menu", feature(helpers, "heartLevels"), feature(helpers, "heartMenu")).words("hotf perks"),
				feature(helpers, "couponPrices").words("shop money"),
				feature(stats, "show").words("hologram text agatha").with(of(stats, "fig"), of(stats, "figHere"), of(stats, "mangrove"), of(stats, "mangroveHere"),
						of(stats, "helix"), of(stats, "helixHere"), of(stats, "reset")),
				fold("Alerts", "Big text for TIMBER, rare drops and tree mobs", feature(helpers, "timberAlert").words("title"), feature(helpers, "dropAlert").words("title dye"),
						of(helpers, "mobAlert").offIs(MobAlert.OFF).words("title phantom")));
	}

	private static MenuPage panels(ForagingConfig foraging) {
		ForagingConfig.TrackerPage panels = foraging.tracker;
		HelpersConfig helpers = foraging.helpers;
		return new MenuPage("panels", "Panels", "The boxes on your screen",
				feature(panels, "show").words("tracker money hud gui").with(of(panels, "wood"), of(panels, "period").words("session total"), of(panels, "grouped"), of(panels, "rows"), of(panels, "pace").words("tpm")),
				feature(panels, "levelPanel").words("hud gui weight"),
				feature(panels, "buffsPanel").words("hud gui").with(of(helpers, "buff").words("lottery beekeeper"), of(helpers, "beaconBoost"), of(helpers, "axe").words("cooldown timer")),
				feature(panels, "dyeMeter").words("hud gui rng odds"),
				of(panels, "onlyChopping").words("hide"));
	}

	private static MenuPage levels(ForagingConfig foraging) {
		LevelsConfig levels = foraging.levels;
		return new MenuPage("levels", "Levels and contests", "Choose what the level panel shows",
				of(levels, "level").words("xp overflow"),
				of(levels, "weight").words("collection"),
				of(levels, "milestones").words("swoop"),
				feature(levels, "levelUp").words("overflow chat"),
				of(foraging.helpers, "contestTimer").words("agatha miria starlyn bracket"),
				of(foraging.sessions, "dailyTrees").words("daily"),
				of(foraging.sessions, "wasted").words("history wasted"));
	}

	private static MenuPage chat(ForagingConfig foraging) {
		ForagingConfig.ChatPage chat = foraging.chat;
		HelpersConfig helpers = foraging.helpers;
		return new MenuPage("chat", "Chat and sounds", "Every message and every sound",
				fold("Tree gifts", "How they look in chat", of(chat, "gifts").offIs(GiftMessages.FULL).words("compact hide"), of(chat, "look"), of(chat, "preview"),
						foldAll(chat, "custom")),
				drops(foraging.drops),
				feature(chat, "recap").words("summary session"),
				of(chat, "sweep").offIs(SweepMessages.FULL).words("compact hide"),
				feature(chat, "sweepHint").words("done"),
				feature(chat, "savedLine"),
				feature(helpers, "sisters").words("agatha miria"),
				fold("Hide messages", "What you don't need to read", feature(helpers, "hideTooTough"), feature(helpers, "hideRegrowing"), feature(helpers, "hideBuffsElsewhere")).words("mute spam"),
				feature(helpers, "mute").words("sound quiet silence"),
				feature(helpers, "hideFallingLogs").words("animation clean view"),
				fold("Sounds", "All of them, each with its own volume",
						featureWithAll(foraging.done, "sound"), featureWithAll(foraging.done, "notDoneSound"), featureWithAll(foraging.done, "nextSound"),
						featureWithAll(helpers, "timberSound"), featureWithAll(helpers, "rareSound"), featureWithAll(helpers, "hiveSound"),
						featureWithAll(helpers, "beaconSound"), featureWithAll(foraging.levels, "sound")).words("beep ping noise volume"));
	}

	private static MenuPage looks(ModConfig config) {
		ForagingConfig foraging = config.foraging;
		ColorsPage colors = foraging.colors;
		HelpersConfig helpers = foraging.helpers;
		HighlightConfig all = config.highlights;
		return new MenuPage("looks", "Looks", "Colours, outlines and text",
				fold("All outlines", "Strength, width and glow of every highlight at once", of(all, "fill"), of(all, "width"), of(all, "glow"), of(all, "reset")).words(OUTLINE),
				of(colors, "set").words("theme palette purple color blind"),
				fold("Tree colours", "Of each kind of tree", foldAll(colors, "bigFig"), foldAll(colors, "mediumFig"), foldAll(colors, "smallFig"), foldAll(colors, "mangrove"), foldAll(colors, "helix"),
						foldAll(colors, "park")).words(OUTLINE),
				fold("Done and Next colours", "The trees that the mod points out", foldAll(colors, "done"), foldAll(colors, "notDone"), foldAll(colors, "next")).words(OUTLINE),
				foldAll(foraging.sweepArea, "color").words(OUTLINE),
				fold("Hives and plants", "Their colours and outlines", foldAll(helpers, "hiveLook"), foldAll(helpers, "veilshroomLook"), foldAll(helpers, "lumiesLook"),
						foldAll(helpers, "lilacLook")).words(OUTLINE + " bee honeyhive"),
				fold("Text at trees and hives", "Size, background and distance", foldAll(foraging.trees, "tag"), foldAll(foraging.trees, "statsTag"), foldAll(foraging.done, "tag"),
						foldAll(helpers, "hiveTag"), foldAll(foraging.islandStats, "tag")).words("tag font hologram"),
				feature(colors.looks, "show").words("texture block picture galaxy void").with(of(colors.looks, "fig"), of(colors.looks, "mangrove"), of(colors.looks, "helix"),
						of(colors.looks, "helixRed"), of(colors.looks, "openFolder"), of(colors.looks, "load")));
	}

	/** What isn't about one skill. */
	private static MenuPage general(ModConfig config) {
		GeneralConfig general = config.general;
		ForagingConfig foraging = config.foraging;
		return new MenuPage("general", "General", "Panels, prices and keys",
				of(general, "editLayout").words("layout editor position scale drag"),
				of(general, "boldText").words("font thick"),
				of(general, "pauseAfterSeconds").words("afk timer session"),
				fold("Prices", "Which ones, and where they come from", of(general, "prices"), of(general, "auctionPrices")).words("bazaar money coins"),
				fold("Keys", "All keys of this mod", of(general, "settingsKey"), of(general, "layoutKey"), of(foraging.tracker, "key"), of(foraging.trees, "key"), of(foraging.chat, "key"),
						of(foraging.helpers, "hiveKey").words("bee")).words("keybind hotkey button controls"));
	}

	private static MenuLine drops(DropsConfig drops) {
		MenuLine line = fold("Drops to mention", "In the gift message and as big text. All of them still count", of(drops, "above").words("price worth coins minimum"));
		for (String name : drops.choices()) {
			GameItem item = GameItem.fromName(name);
			line.with(toggle(name.replaceFirst("^Enchanted Book \\((.+)\\)$", "$1 book"), item == null ? "" : item.rarity().toString(), () -> drops.isOn(name), on -> drops.turn(name, on)));
		}
		return line.with(text("Mango Dye", "Always")).words("rare hide filter loot shard booster");
	}
}
