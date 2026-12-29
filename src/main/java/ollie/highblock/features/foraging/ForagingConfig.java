package ollie.highblock.features.foraging;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.annotations.Accordion;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorText;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import ollie.highblock.core.KeySetting;
import ollie.highblock.core.ToggleKey;
import ollie.highblock.core.panel.PanelPosition;
import ollie.highblock.core.sound.CueSound;
import ollie.highblock.core.sound.SoundCue;
import ollie.highblock.features.foraging.helpers.HelpersConfig;
import ollie.highblock.features.foraging.levels.LevelsConfig;
import ollie.highblock.features.foraging.sessions.SessionsConfig;

/** The settings of the foraging feature. SettingsMenu says on which page of the settings screen each of them is. */
public class ForagingConfig {
	@Expose
	public TrackerPage tracker = new TrackerPage();

	@Expose
	public TreesPage trees = new TreesPage();

	@Expose
	public DonePage done = new DonePage();

	@Expose
	public SweepAreaConfig sweepArea = new SweepAreaConfig();

	@Expose
	public IslandStatsConfig islandStats = new IslandStatsConfig();

	@Expose
	public HelpersConfig helpers = new HelpersConfig();

	@Expose
	public SessionsConfig sessions = new SessionsConfig();

	@Expose
	public LevelsConfig levels = new LevelsConfig();

	@Expose
	public ColorsPage colors = new ColorsPage();

	@Expose
	public ChatPage chat = new ChatPage();

	@Expose
	public DropsConfig drops = new DropsConfig();

	@Expose
	public ImportPage skyHanni = new ImportPage();

	public static class TrackerPage {
		@Expose
		@ConfigOption(name = "Profit panel", desc = "Trees, items and coins")
		@ConfigEditorBoolean
		public boolean show = true;

		@Expose
		@ConfigOption(name = "Level panel", desc = "Choose its lines on the page Levels and contests")
		@ConfigEditorBoolean
		public boolean levelPanel = true;

		@Expose
		@ConfigOption(name = "Buffs panel", desc = "What your perks, the beacon and your axe do now")
		@ConfigEditorBoolean
		public boolean buffsPanel = true;

		@Expose
		@ConfigOption(name = "Only while chopping", desc = "Panels show with an axe in your hand and until half a minute after your last hit, and with your inventory or chat open")
		@ConfigEditorBoolean
		public boolean onlyChopping = true;

		@KeySetting
		@ConfigOption(name = "Profit panel", desc = "Shows or hides it")
		public transient ToggleKey key;

		@Expose
		@ConfigOption(name = "Which wood", desc = "Count all woods, or only one")
		@ConfigEditorDropdown
		public Wood wood = Wood.ALL;

		@Expose
		@ConfigOption(name = "Since when", desc = "Everything you logged, or since you started the game")
		@ConfigEditorDropdown
		public Period period = Period.TOTAL;

		@Expose
		@ConfigOption(name = "Group items", desc = "One line per kind of item")
		@ConfigEditorBoolean
		public boolean grouped = false;

		@Expose
		@ConfigOption(name = "Most items", desc = "The rest goes together in \"Everything else\"")
		@ConfigEditorSlider(minValue = 3, maxValue = 20, minStep = 1)
		public int rows = 10;

		@Expose
		@ConfigOption(name = "Live pace", desc = "Trees and coins per hour over your last 5 minutes, without rare drops. Your best shows with the mouse")
		@ConfigEditorBoolean
		public boolean pace = true;

		@Expose
		@ConfigOption(name = "Mango Dye panel", desc = "Trees since your last one, and your odds by now. An estimate with the odds from the wiki")
		@ConfigEditorBoolean
		public boolean dyeMeter = true;

		@Expose
		@ConfigOption(name = "Presets", desc = "Many switches at once: only profit, money, levels, or everything")
		@Accordion
		public PresetButtons presets = new PresetButtons();

		/** Changed with the layout editor, so it has no line on the settings screen. */
		@Expose
		public PanelPosition position = TrackerPanel.startPosition();

		@Expose
		public PanelPosition levelPosition = PanelPosition.below("foraging_tracker");

		@Expose
		public PanelPosition buffsPosition = PanelPosition.below("foraging_level");

		@Expose
		public PanelPosition dyePosition = PanelPosition.below("foraging_buffs");

		/** Someone may have edited the file. */
		void repair() {
			TrackerPage fresh = new TrackerPage();
			if (presets == null) presets = fresh.presets;
			if (position == null) position = fresh.position;
			if (levelPosition == null) levelPosition = fresh.levelPosition;
			if (buffsPosition == null) buffsPosition = fresh.buffsPosition;
			if (dyePosition == null) dyePosition = fresh.dyePosition;
		}
	}

	public static class PresetButtons {
		@ConfigOption(name = "Simple", desc = "Only the profit")
		@ConfigEditorButton(buttonText = "Use")
		public transient Runnable simple = () -> { };

		@ConfigOption(name = "Money", desc = "Profit, pace, buffs, dye and prices in menus")
		@ConfigEditorButton(buttonText = "Use")
		public transient Runnable money = () -> { };

		@ConfigOption(name = "Levels", desc = "Level, weight and buffs, without the profit")
		@ConfigEditorButton(buttonText = "Use")
		public transient Runnable levels = () -> { };

		@ConfigOption(name = "Everything", desc = "All of it")
		@ConfigEditorButton(buttonText = "Use")
		public transient Runnable everything = () -> { };

		@ConfigOption(name = "Undo", desc = "Back to before your last preset")
		@ConfigEditorButton(buttonText = "Use")
		public transient Runnable undo = () -> { };
	}

	public static class TreesPage {
		@Expose
		@ConfigOption(name = "Tree colours", desc = "Every tree the mod knows gets a colour")
		@ConfigEditorBoolean
		public boolean highlight = true;

		@KeySetting
		@ConfigOption(name = "Tree colours", desc = "Turns them on or off")
		public transient ToggleKey key;

		@Expose
		@ConfigOption(name = "Colour by size", desc = "Big, medium and small figs each their own")
		@ConfigEditorBoolean
		public boolean colourBySize = true;

		@Expose
		@ConfigOption(name = "Regrow tags", desc = "When the closest trees are back, or what they give")
		@ConfigEditorBoolean
		public boolean tags = true;

		@Expose
		@ConfigOption(name = "How many trees", desc = "The closest ones")
		@ConfigEditorSlider(minValue = 1, maxValue = 10, minStep = 1)
		public int tagCount = 5;

		@Expose
		@ConfigOption(name = "Regrow tags", desc = "When a tree is back")
		@Accordion
		public TagStyle tag = TagStyle.ofSize(100);

		/** Before 0.0.27 a tag only had a size. Null once it is taken over. */
		@Expose
		public Integer tagSize;

		@Expose
		@ConfigOption(name = "Best next tree", desc = "Outlines the tree that gives you the most per second")
		@ConfigEditorBoolean
		public boolean next = true;

		@Expose
		@ConfigOption(name = "Tree stats", desc = "At the tree you look at: how often you chopped it, its coins, your time and its rare drops. Only what this mod saw")
		@ConfigEditorBoolean
		public boolean stats = false;

		@Expose
		@ConfigOption(name = "Tree stats", desc = "At the tree you look at")
		@Accordion
		public TagStyle statsTag = TagStyle.ofSize(100);

		@Expose
		@ConfigOption(name = "Mango Dye trees", desc = "A tree that gave you one glows forever")
		@ConfigEditorBoolean
		public boolean dyeGlow = true;
	}

	/** Each sound works with its own switch, also when the highlight that goes with it is off. */
	public static class DonePage {
		@Expose
		@ConfigOption(name = "Done signal", desc = "Tells you when a tree will fall by itself. Needs Sweep Details (/treegifts), and helps from about 200 Sweep")
		@ConfigEditorBoolean
		public boolean show = true;

		@Expose
		@ConfigOption(name = "How it shows", desc = "A tree that did not fall after all always gets its colour")
		@ConfigEditorDropdown
		public DoneLook look = DoneLook.TICK;

		@Expose
		@ConfigOption(name = "Done and Not done", desc = "The words at the tree")
		@Accordion
		public TagStyle tag = TagStyle.ofSize(130);

		@Expose
		@ConfigOption(name = "Also for mangroves", desc = "Newer than for figs, so a little less sure")
		@ConfigEditorBoolean
		public boolean mangroves = true;

		@Expose
		@ConfigOption(name = "Tree is done", desc = "Once per tree, when you can leave it")
		@Accordion
		public SoundCue sound = new SoundCue(true, CueSound.BELL, 40, 100);

		@Expose
		@ConfigOption(name = "Tree is not done", desc = "It was done but did not fall")
		@Accordion
		public SoundCue notDoneSound = new SoundCue(true, CueSound.BASS, 60, 70);

		@Expose
		@ConfigOption(name = "Next tree is back", desc = "Needs Best next tree")
		@Accordion
		public SoundCue nextSound = new SoundCue(false, CueSound.TICK, 15, 100);

		@Expose
		@ConfigOption(name = "Advanced", desc = "You don't need these to use the mod")
		@Accordion
		public Advanced advanced = new Advanced();

		void repair() {
			DonePage start = new DonePage();
			if (look == null) look = start.look;
			if (tag == null) tag = start.tag;
			tag.repair();
			if (sound == null) sound = start.sound;
			if (notDoneSound == null) notDoneSound = start.notDoneSound;
			if (nextSound == null) nextSound = start.nextSound;
			sound.repair(start.sound.sound);
			notDoneSound.repair(start.notDoneSound.sound);
			nextSound.repair(start.nextSound.sound);
			if (advanced == null) advanced = start.advanced;
			advanced.fallsAt = Math.clamp(advanced.fallsAt, 75, 100);
		}
	}

	public static class Advanced {
		/** The percentage of logs that has to be gone. 85 fits all figs measured so far, so it is not on the settings screen. */
		@Expose
		public int fallsAt = 85;

		@Expose
		@ConfigOption(name = "Record my chopping", desc = "Which logs each hit takes, to work out Sweep. Stays on your computer, 20 MB at most")
		@ConfigEditorBoolean
		public boolean record = false;
	}

	public static class LooksPage {
		@Expose
		@ConfigOption(name = "Log looks", desc = "Your trees look like another block or your own picture. Only on your screen")
		@ConfigEditorBoolean
		public boolean show = true;

		@Expose
		@ConfigOption(name = "Fig", desc = "void, galaxy, a full block such as cherry_log, or the name of your own picture. Empty for the normal look")
		@ConfigEditorText
		public String fig = "";

		@Expose
		@ConfigOption(name = "Mangrove", desc = "void, galaxy, a full block, your own picture, or empty")
		@ConfigEditorText
		public String mangrove = "";

		@Expose
		@ConfigOption(name = "Helix, beige logs", desc = "void, galaxy, a full block, your own picture, or empty")
		@ConfigEditorText
		public String helix = "";

		@Expose
		@ConfigOption(name = "Helix, red logs", desc = "void, galaxy, a full block, your own picture, or empty")
		@ConfigEditorText
		public String helixRed;

		@ConfigOption(name = "Your pictures", desc = "Put .png files in this folder. name_top.png is for the cut ends. Then click Load below")
		@ConfigEditorButton(buttonText = "Folder")
		public transient Runnable openFolder = () -> { };

		@ConfigOption(name = "Load pictures", desc = "After you changed the folder. Loads all resource packs again, so it takes a moment")
		@ConfigEditorButton(buttonText = "Load")
		public transient Runnable load = () -> { };

		/** Someone may have edited the file. */
		void repair() {
			if (fig == null) fig = "";
			if (mangrove == null) mangrove = "";
			if (helix == null) helix = "";
			if (helixRed == null) helixRed = helix; // Before 0.0.25 both woods had the same look.
		}

		/** @param second for the red logs of a helix tree */
		String name(TreeType type, boolean second) {
			if (second) return helixRed;
			return switch (type) {
				case FIG -> fig;
				case MANGROVE -> mangrove;
				case HELIX -> helix;
				default -> ""; // The Park keeps its own looks.
			};
		}
	}

	public static class ChatPage {
		@Expose
		@ConfigOption(name = "How gifts show", desc = "Compact is one line. Hidden still shows drops and phantoms")
		@ConfigEditorDropdown
		public GiftMessages gifts = GiftMessages.COMPACT;

		@Expose
		@ConfigOption(name = "Look of a compact gift", desc = "Custom uses your own format")
		@ConfigEditorDropdown
		public GiftLook look = GiftLook.STARS_FIRST;

		@ConfigOption(name = "Show me", desc = "Prints sample gifts in your own chat")
		@ConfigEditorButton(buttonText = "Preview")
		public transient Runnable preview = () -> { };

		@Expose
		@ConfigOption(name = "Recap", desc = "Your trees, coins and rare drops when you leave the foraging islands")
		@ConfigEditorBoolean
		public boolean recap = true;

		@Expose
		@ConfigOption(name = "Sweep details", desc = "Compact is one line per hit. Hover it for the rest")
		@ConfigEditorDropdown
		public SweepMessages sweep = SweepMessages.COMPACT;

		@Expose
		@ConfigOption(name = "Sweep Details are off", desc = "Says so once, as Done needs them. Then this goes off")
		@ConfigEditorBoolean
		public boolean sweepHint = true;

		@Expose
		@ConfigOption(name = "Say what was saved", desc = "Above your hotbar after each tree")
		@ConfigEditorBoolean
		public boolean savedLine = false;

		@Expose
		@ConfigOption(name = "Your own gift look", desc = "Used when the look is Custom")
		@Accordion
		public CustomLook custom = new CustomLook();

		/** Before 0.0.10 this was a switch. Null once it is taken over. */
		@Expose
		public Boolean hideSweep;

		@KeySetting
		@ConfigOption(name = "Sweep details", desc = "Full, Compact or Hidden")
		public transient ToggleKey key;

		/** What the chosen look is made of. An empty one would show nothing, so then we use the first look. */
		public String giftFormat() {
			if (look != GiftLook.CUSTOM) return look.format();
			return custom.format == null || custom.format.isBlank() ? GiftLook.STARS_FIRST.format() : custom.format;
		}
	}

	public static class CustomLook {
		@Expose
		@ConfigOption(name = "Custom format", desc = "Can use {tree} {percent} {coins} {stars} {logs} {rewards} {essence} \\n <bold> <color:gray> <gradient:#5fd35f:#c8f07a>")
		@ConfigEditorText
		public String format = GiftLook.STARS_FIRST.format();

		@ConfigOption(name = "Start from this look", desc = "Puts the chosen look in your custom format and on your clipboard, to change it")
		@ConfigEditorButton(buttonText = "Copy")
		public transient Runnable copy = () -> { };

		@ConfigOption(name = "Paste a format", desc = "Uses what is on your clipboard as your custom format")
		@ConfigEditorButton(buttonText = "Paste")
		public transient Runnable paste = () -> { };

		@ConfigOption(name = "Reset", desc = "Back to the look it came with")
		@ConfigEditorButton(buttonText = "Reset")
		public transient Runnable reset = () -> { };
	}

	public static class ImportPage {
		@ConfigOption(name = "Import from SkyHanni", desc = "What its foraging tracker counted on this profile. Again replaces the last import")
		@ConfigEditorButton(buttonText = "Import")
		public transient Runnable start = () -> { };

		@ConfigOption(name = "Undo the import", desc = "Total goes back to what this mod logged")
		@ConfigEditorButton(buttonText = "Undo")
		public transient Runnable undo = () -> { };

		@Expose
		@ConfigOption(name = "Ask about SkyHanni", desc = "When you join and it has something to import")
		@ConfigEditorBoolean
		public boolean ask = true;

		@Expose
		@ConfigOption(name = "Fill in missing trees", desc = "Trees that Hypixel counted and no mod did, at your own average, rounded down. Open the milestones at Swoop once. Nothing of it is saved")
		@ConfigEditorBoolean
		public boolean fillIn = true;
	}

	/** Someone may have edited the file, and Gson turns what it doesn't know into null. */
	public void repair() {
		if (tracker == null) tracker = new TrackerPage();
		tracker.repair();
		if (trees == null) trees = new TreesPage();
		trees.tagCount = Math.clamp(trees.tagCount, 1, 10);
		if (trees.tag == null) trees.tag = new TreesPage().tag;
		if (trees.tagSize != null) trees.tag.size = trees.tagSize;
		trees.tagSize = null;
		trees.tag.repair();
		if (trees.statsTag == null) trees.statsTag = new TreesPage().statsTag;
		trees.statsTag.repair();
		if (islandStats == null) islandStats = new IslandStatsConfig();
		islandStats.repair();
		if (done == null) done = new DonePage();
		done.repair();
		if (sweepArea == null) sweepArea = new SweepAreaConfig();
		sweepArea.repair();
		if (helpers == null) helpers = new HelpersConfig();
		helpers.repair();
		if (sessions == null) sessions = new SessionsConfig();
		if (levels == null) levels = new LevelsConfig();
		levels.repair();
		if (colors == null) colors = new ColorsPage();
		colors.repair();
		if (chat == null) chat = new ChatPage();
		if (chat.gifts == null) chat.gifts = GiftMessages.COMPACT;
		if (chat.look == null) chat.look = GiftLook.STARS_FIRST;
		if (chat.custom == null) chat.custom = new CustomLook();
		if (chat.custom.format == null || chat.custom.format.isBlank()) chat.custom.format = GiftLook.STARS_FIRST.format();
		if (chat.sweep == null) chat.sweep = SweepMessages.COMPACT;
		if (chat.hideSweep != null) {
			chat.sweep = chat.hideSweep ? SweepMessages.HIDDEN : SweepMessages.COMPACT;
			chat.hideSweep = null;
		}
		if (drops == null) drops = new DropsConfig();
		drops.repair();
		if (skyHanni == null) skyHanni = new ImportPage();
		if (tracker.wood == null) tracker.wood = Wood.ALL;
		if (tracker.period == null) tracker.period = Period.TOTAL;
		tracker.rows = Math.clamp(tracker.rows, 3, 20);
	}
}
