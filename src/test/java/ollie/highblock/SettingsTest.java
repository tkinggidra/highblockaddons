package ollie.highblock;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import ollie.highblock.features.foraging.DoneLook;
import ollie.highblock.features.foraging.ForagingConfig;
import ollie.highblock.core.highlight.HighlightParts;
import ollie.highblock.core.sound.CueSound;
import ollie.highblock.core.sound.SoundCue;
import ollie.highblock.features.foraging.SweepMessages;
import ollie.highblock.core.ConfigFile;
import ollie.highblock.core.PriceSource;
import ollie.highblock.features.foraging.ColorSet;
import ollie.highblock.features.foraging.ColorsPage;
import ollie.highblock.features.foraging.Period;
import ollie.highblock.features.foraging.TreeColor;
import ollie.highblock.features.foraging.Wood;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Loading, saving, and taking over what older versions saved. */
class SettingsTest {
	@TempDir
	Path dir;

	@BeforeAll
	static void startMinecraftRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private ModConfig load() {
		ModConfig config = file().config();
		config.repair();
		return config;
	}

	private ConfigFile<ModConfig> file() {
		return new ConfigFile<>(dir.resolve("config.json"), ModConfig.class, SettingsUpgrade::upgrade, () -> OldSettings.read(dir.resolve("settings.json")));
	}

	@Test
	void survivesAReload() {
		ConfigFile<ModConfig> file = file();
		file.config().foraging.trees.tag.size = 80;
		file.config().foraging.tracker.wood = Wood.HELIX;
		file.config().general.prices = PriceSource.NPC_SELL;
		file.save();
		assertEquals(80, load().foraging.trees.tag.size);
		assertEquals(Wood.HELIX, load().foraging.tracker.wood);
		assertEquals(PriceSource.NPC_SELL, load().general.prices);
	}

	@Test
	void takesOverTheOldSettingsOnce() throws Exception {
		String old = "{\"show_highlight\":false,\"hide_sweep_messages\":true,\"panel\":{\"visible\":true,\"x\":40,\"y\":50,"
				+ "\"wood\":\"FIG\",\"session\":true,\"grouped\":true,\"prices\":\"INSTANT_BUY\"}}";
		Files.writeString(dir.resolve("settings.json"), old);
		ModConfig config = load();
		assertFalse(config.foraging.trees.highlight);
		assertEquals(SweepMessages.HIDDEN, config.foraging.chat.sweep);
		assertEquals(Wood.FIG, config.foraging.tracker.wood);
		assertEquals(Period.SESSION, config.foraging.tracker.period);
		assertTrue(config.foraging.tracker.grouped);
		assertEquals(PriceSource.INSTANT_BUY, config.general.prices);
		file().save();
		String saved = Files.readString(dir.resolve("config.json"));
		assertTrue(saved.contains("\"x\": 40") && saved.contains("\"y\": 50"), saved);
		assertEquals(old, Files.readString(dir.resolve("settings.json")));
	}

	@Test
	void damagedFilesGiveTheDefaults() throws Exception {
		for (String text : List.of("", "{ broken", "[]", "{}", "{\"foraging\":null,\"general\":{\"prices\":\"NO\"}}", "{\"foraging\":{\"tracker\":{\"wood\":\"OAK\",\"rows\":0}}}")) {
			Files.writeString(dir.resolve("config.json"), text);
			ModConfig config = load();
			assertEquals(Wood.ALL, config.foraging.tracker.wood, text);
			assertEquals(PriceSource.INSTANT_SELL, config.general.prices, text);
			assertTrue(config.foraging.tracker.rows >= 3, text);
		}
	}

	@Test
	void copiesTheOldFolderAndLeavesItAlone() throws Exception {
		Path old = dir.resolve("foraging");
		Path folder = dir.resolve("highblock");
		OldFolder.copy(old, folder);
		assertFalse(Files.exists(folder));

		Files.createDirectories(old);
		for (String name : List.of("chops.jsonl", "trees.json", "prices.json", "settings.json")) Files.writeString(old.resolve(name), name);
		Map<String, String> before = read(old);
		OldFolder.copy(old, folder);
		assertEquals(before, read(old));
		assertEquals(Map.of("foraging/chops.jsonl", "chops.jsonl", "foraging/trees.json", "trees.json", "prices.json", "prices.json",
				"foraging/settings.json", "settings.json"), read(folder));

		// Only once: what I logged since then must never be overwritten.
		Files.writeString(folder.resolve("foraging/chops.jsonl"), "new");
		OldFolder.copy(old, folder);
		assertEquals("new", Files.readString(folder.resolve("foraging/chops.jsonl")));
	}

	@Test
	void anOldFolderThatCannotBeCopiedDoesNotStopTheGame() throws Exception {
		Path old = Files.createDirectories(dir.resolve("foraging"));
		Files.writeString(old.resolve("chops.jsonl"), "mine");
		Files.writeString(dir.resolve("highblock.tmp"), "a file where the folder should come");
		OldFolder.copy(old, dir.resolve("highblock"));
		assertEquals("mine", Files.readString(old.resolve("chops.jsonl")));
	}

	@Test
	void damagedSettingsAreKeptAside() throws Exception {
		Files.writeString(dir.resolve("config.json"), "{ mine");
		file().save();
		assertEquals("{ mine", Files.readString(dir.resolve("broken-config.json")));
		assertEquals(PriceSource.INSTANT_SELL, load().general.prices);
	}

	private static Map<String, String> read(Path folder) throws Exception {
		Map<String, String> files = new TreeMap<>();
		try (Stream<Path> all = Files.walk(folder)) {
			for (Path file : all.filter(Files::isRegularFile).toList()) {
				files.put(folder.relativize(file).toString().replace('\\', '/'), Files.readString(file));
			}
		}
		return files;
	}

	@Test
	void theOldSweepSwitchIsTakenOver() {
		for (Boolean hidden : new Boolean[] {true, false}) {
			ModConfig config = new ModConfig();
			config.foraging.chat.hideSweep = hidden;
			config.foraging.repair();
			assertEquals(hidden ? SweepMessages.HIDDEN : SweepMessages.COMPACT, config.foraging.chat.sweep);
			config.foraging.chat.sweep = SweepMessages.FULL;
			config.foraging.repair();
			assertEquals(SweepMessages.FULL, config.foraging.chat.sweep, "took it over twice");
		}
	}

	@Test
	void coloursSurviveAReload() {
		ConfigFile<ModConfig> file = file();
		file.config().foraging.colors.next.fill = "0:80:1:2:3";
		file.config().foraging.colors.helix.ownOutline = true;
		file.config().foraging.colors.helix.outline = "0:90:4:5:6";
		file.config().foraging.colors.set = ColorSet.NEON;
		file.config().highlights.glow = 12;
		file.config().highlights.width = 4.5f;
		file.save();
		ModConfig config = load();
		assertEquals(0x50010203, config.foraging.colors.next.fillColor());
		assertEquals(0x5A040506, config.foraging.colors.helix.outlineColor());
		assertEquals(ColorSet.NEON, config.foraging.colors.set);
		assertEquals(12, config.highlights.glow);
		assertEquals(4.5f, config.highlights.width);
		config.foraging.colors.next.reset.run();
		assertEquals(0x18000000 | ColorSet.NEON.next(), config.foraging.colors.next.fillColor(), "back to the chosen set");
	}

	@Test
	void anOlderFileKeepsItsHighlightAndGetsTheUsualColours() throws Exception {
		Files.writeString(dir.resolve("config.json"), "{\"foraging\":{\"highlight\":{\"show\":false,\"strength\":80,\"colourBySize\":false}}}");
		ModConfig config = load();
		assertFalse(config.foraging.trees.highlight);
		assertFalse(config.foraging.trees.colourBySize);
		assertEquals(0xCC55FF55, config.foraging.colors.bigFig.fillColor());
		assertEquals(100, config.highlights.fill);
	}

	/** Made like a file from 0.0.16, with everything changed. */
	private static final String OLD = """
			{"general": {"prices": "NPC_SELL", "pauseAfterSeconds": 90}, "highlights": {"fill": 150, "width": 5.0, "glow": 7},
			"foraging": {"tracker": {"show": false, "wood": "FIG", "rows": 7, "position": {"on": "TOP_LEFT", "own": "TOP_LEFT", "x": 9, "y": 54, "scale": 100, "autoAnchor": true}},
			"highlight": {"show": false, "strength": 10, "colourBySize": false},
			"regrow": {"show": false, "count": 7, "size": 150, "next": false, "record": false},
			"done": {"show": false, "fallsAt": 91},
			"sounds": {"done": {"on": false, "sound": "TICK", "volume": 11, "pitch": 111}, "notDone": {"on": false, "sound": "BELL", "volume": 22, "pitch": 122},
				"next": {"on": true, "sound": "BASS", "volume": 33, "pitch": 133}},
			"bestHit": {"on": true},
			"colors": {"set": "NEON", "bestHit": {"fill": "0:61:1:2:3"}, "done": {"fill": "0:150:57:255:20", "ownOutline": false, "outline": "0:242:57:255:20"},
				"notDone": {"fill": "0:77:4:5:6"}, "helix": {"fill": "0:200:7:8:9", "ownOutline": true, "outline": "0:90:4:5:6"}},
			"looks": {"show": false, "fig": "cherry_log", "mangrove": "me", "helix": "gold_block"},
			"chat": {"gifts": "FULL", "look": "CUSTOM", "dye": "SHORT", "customFormat": "{coins}", "recap": false, "sweep": "HIDDEN"},
			"skyHanni": {"ask": false}}}""";

	@Test
	void everySettingMovesToItsNewPlace() throws Exception {
		Files.writeString(dir.resolve("config.json"), OLD);
		for (int start = 1; start <= 2; start++) { // The second start reads what the first one saved.
			ConfigFile<ModConfig> file = file();
			ModConfig config = file.config();
			config.repair();
			ForagingConfig foraging = config.foraging;
			assertEquals(List.of(PriceSource.NPC_SELL, 90, 150, 5f, 7), List.of(config.general.prices, config.general.pauseAfterSeconds,
					config.highlights.fill, config.highlights.width, config.highlights.glow));
			assertEquals(List.of(false, Wood.FIG, 7), List.of(foraging.tracker.show, foraging.tracker.wood, foraging.tracker.rows));
			assertEquals(List.of(false, false, false, 7, 150, false), List.of(foraging.trees.highlight, foraging.trees.colourBySize, foraging.trees.tags,
					foraging.trees.tagCount, foraging.trees.tag.size, foraging.trees.next));
			assertEquals(List.of(false, 91, false), List.of(foraging.done.show, foraging.done.advanced.fallsAt, foraging.done.advanced.record));
			assertEquals(List.of(false, CueSound.TICK, 11, 111), sound(foraging.done.sound));
			assertEquals(List.of(false, CueSound.BELL, 22, 122), sound(foraging.done.notDoneSound));
			assertEquals(List.of(true, CueSound.BASS, 33, 133), sound(foraging.done.nextSound));
			assertEquals(ColorSet.NEON, foraging.colors.set);
			assertEquals(ColorSet.NEON.done(), foraging.colors.done.textColor(), "the old Done colour of this set stays");
			assertEquals(0x4D040506, foraging.colors.notDone.fillColor());
			assertEquals(0x14070809, foraging.colors.helix.fillColor(), "10 % of 200 is 20");
			assertEquals(0x5A040506, foraging.colors.helix.outlineColor());
			assertEquals(0x1A55FF55, foraging.colors.bigFig.fillColor(), "10 % of 255 is 26");
			assertEquals(List.of(false, "cherry_log", "me", "gold_block"), List.of(foraging.colors.looks.show, foraging.colors.looks.fig,
					foraging.colors.looks.mangrove, foraging.colors.looks.helix));
			assertEquals("{coins}", foraging.chat.giftFormat());
			assertEquals(List.of("FULL", "CUSTOM", false, "HIDDEN", false), List.of(foraging.chat.gifts.name(), foraging.chat.look.name(),
					foraging.chat.recap, foraging.chat.sweep.name(), foraging.skyHanni.ask));
			assertFalse(foraging.chat.savedLine);
			assertEquals(List.of("Hummingbird Shard", "Common Foraging Wisdom Booster"), foraging.drops.hidden);
			assertTrue(config.general.checkVersion);
			file.save();
			String saved = Files.readString(dir.resolve("config.json"));
			assertTrue(saved.contains("\"x\": 9") && saved.contains("\"y\": 54"), "the panel moved: " + saved);
			assertEquals(OLD, Files.readString(dir.resolve("old-config.json")), "no copy of the older settings");
		}
	}

	private static List<Object> sound(SoundCue cue) {
		return List.of(cue.on, cue.sound, cue.volume, cue.pitch);
	}

	@Test
	void aDoneColourOfMyOwnStays() throws Exception {
		for (String done : List.of("{\"fill\":\"0:150:61:255:62\"}", "{\"fill\":\"0:140:61:255:61\"}", "{\"fill\":\"0:150:61:255:61\",\"ownOutline\":true,\"outline\":\"0:9:1:2:3\"}")) {
			Files.writeString(dir.resolve("config.json"), "{\"foraging\":{\"colors\":{\"done\":" + done + "}}}");
			assertEquals(0x3DFF, load().foraging.colors.done.textColor() >> 8, done);
		}
	}

	@Test
	void looksFromBefore0027Stay() throws Exception {
		Files.writeString(dir.resolve("config.json"), "{\"version\":2,\"foraging\":{\"trees\":{\"tagSize\":140},\"done\":{\"show\":true},"
				+ "\"sweepArea\":{\"show\":true,\"color\":{\"fill\":\"0:0:1:2:3\"},\"width\":6.0,\"glow\":9,\"picture\":\"galaxy\",\"pictureOpacity\":80}}}");
		ForagingConfig foraging = load().foraging;
		assertEquals(140, foraging.trees.tag.size);
		var sweep = foraging.sweepArea.color;
		assertEquals(List.of(true, 6f, 9, "galaxy", 80, 0x010203), List.of(sweep.ownSize, sweep.width, sweep.glow, sweep.picture, sweep.pictureOpacity, sweep.textColor()));
		assertEquals(HighlightParts.BOTH, foraging.colors.bigFig.parts);
		assertEquals(DoneLook.TICK, foraging.done.look);
	}

	@Test
	void damagedSoundsGetTheUsualOnes() throws Exception {
		for (String text : List.of("{\"foraging\":{\"sounds\":{\"done\":SOUND,\"notDone\":null}}}", "{\"version\":2,\"foraging\":{\"done\":{\"sound\":SOUND,\"notDoneSound\":null,\"advanced\":null}}}")) {
			Files.writeString(dir.resolve("config.json"), text.replace("SOUND", "{\"on\":false,\"sound\":\"MOO\",\"volume\":900,\"pitch\":1}"));
			ForagingConfig.DonePage done = load().foraging.done;
			assertEquals(List.of(false, CueSound.BELL, 100, 50), sound(done.sound));
			assertEquals(CueSound.BASS, done.notDoneSound.sound);
			assertFalse(done.nextSound.on);
			assertEquals(85, done.advanced.fallsAt);
		}
	}

	@Test
	void damagedColoursGetTheUsualOnes() throws Exception {
		for (String colors : List.of("null", "{}", "{\"set\":\"NO\",\"next\":null,\"mangrove\":{}}", "{\"next\":{\"fill\":\"red\"},\"mangrove\":{\"fill\":\"0:0:0:0:999\"}}")) {
			Files.writeString(dir.resolve("config.json"), "{\"version\":2,\"foraging\":{\"colors\":" + colors + "}}");
			ColorsPage page = load().foraging.colors;
			assertEquals(ColorSet.CLASSIC, page.set, colors);
			assertEquals(new ColorsPage().next.fillColor(), page.next.fillColor(), colors);
			assertEquals(0x80FF5555, page.mangrove.fillColor(), colors);
		}
	}

	@Test
	void choosingAColourSetChangesEveryHighlight() {
		ColorsPage page = new ModConfig().foraging.colors;
		for (ColorSet set : List.of(ColorSet.ICE, ColorSet.PASTEL, ColorSet.NEON, ColorSet.COLOUR_BLIND, ColorSet.CLASSIC)) {
			page.set = set;
			page.tick();
			assertEquals(set.done(), page.done.textColor());
			assertEquals(set.notDone(), page.notDone.textColor());
			assertEquals(set.next(), page.next.textColor());
			for (TreeColor color : TreeColor.values()) assertEquals(set.tree(color), page.of(color).textColor(), set + " " + color);
			// One I changed stays that way, until I choose another set.
			page.helix.fill = "0:1:2:3:4";
			page.tick();
			assertEquals(0x01020304, page.helix.fillColor());
		}
	}

	@Test
	void doneLooksLikeNothingElse() {
		for (ColorSet set : ColorSet.values()) {
			List<Integer> others = new ArrayList<>(List.of(set.next(), set.notDone()));
			for (TreeColor color : TreeColor.values()) others.add(set.tree(color));
			for (int other : others) assertTrue(difference(set.done(), other) > 45, set + ": " + Integer.toHexString(other));
		}
	}

	/** How different two colours look (CIE 1976). Around 2 is hard to see, and red and green are 170 apart. */
	private static double difference(int a, int b) {
		double[] first = lab(a), second = lab(b);
		return Math.sqrt(Math.pow(first[0] - second[0], 2) + Math.pow(first[1] - second[1], 2) + Math.pow(first[2] - second[2], 2));
	}

	private static double[] lab(int rgb) {
		double r = linear(rgb >> 16 & 255), g = linear(rgb >> 8 & 255), b = linear(rgb & 255);
		double x = curve((0.4125 * r + 0.3576 * g + 0.1804 * b) / 0.9505), y = curve(0.2127 * r + 0.7152 * g + 0.0722 * b);
		double z = curve((0.0193 * r + 0.1192 * g + 0.9503 * b) / 1.0888);
		return new double[] {116 * y - 16, 500 * (x - y), 200 * (y - z)};
	}

	private static double linear(int part) {
		double c = part / 255.0;
		return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
	}

	private static double curve(double t) {
		return t > 0.008856 ? Math.cbrt(t) : 7.787 * t + 16 / 116.0;
	}
}
