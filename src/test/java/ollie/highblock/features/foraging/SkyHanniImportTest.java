package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonParser;

import ollie.highblock.core.JsonLines;
import ollie.highblock.core.Moment;
import ollie.highblock.core.PriceService;
import ollie.highblock.core.ProfileDetector;
import ollie.highblock.core.Tally;
import ollie.highblock.core.imports.SkyHanniFile;
import ollie.highblock.core.imports.Snapshot;
import ollie.highblock.core.imports.Snapshots;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Importing with made-up SkyHanni files. */
class SkyHanniImportTest {
	private static final UUID ME = new UUID(1, 2);
	private static final long SAVED = 1_000_000;

	@TempDir
	Path dir;
	private final ProfileDetector profiles = new ProfileDetector();
	private Snapshots snapshots;
	private Tracker tracker;
	private SkyHanniImport skyHanni;

	@BeforeAll
	static void startMinecraftRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void start() throws Exception {
		// Two from before SkyHanni saved, one of them without a profile, one after it, and one on my other profile.
		Files.writeString(dir.resolve("chops.jsonl"), chop(SAVED - 5, null) + chop(SAVED - 4, "Papaya") + chop(SAVED + 1, "Papaya") + chop(SAVED + 2, "Grapes"));
		Files.writeString(dir.resolve("logs.jsonl"), "{\"at_ms\":" + (SAVED - 1) + ",\"profile\":\"Papaya\",\"logs\":{\"Fig Log\":7}}\n"
				+ "{\"at_ms\":" + (SAVED + 1) + ",\"profile\":\"Papaya\",\"logs\":{\"Fig Log\":3}}\n");
		Files.writeString(dir.resolve("extra.json"), "{\"fig\":{\"trees\":0,\"items\":{\"Mango Dye\":1}}}");
		restart();
	}

	private void restart() {
		snapshots = new Snapshots(dir.resolve("import.json"));
		tracker = new Tracker(new JsonLines(dir.resolve("chops.jsonl")), new JsonLines(dir.resolve("logs.jsonl")), dir.resolve("extra.json"),
				snapshots, new PriceService(dir.resolve("prices.json"), "http://127.0.0.1:1", () -> true), () -> 60_000, profiles::current, type -> 0);
		skyHanni = new SkyHanniImport(profiles, snapshots, new SkyHanniFile(file()), tracker, new ForagingConfig.ImportPage(), () -> { });
	}

	private Path file() {
		return dir.resolve("config.json");
	}

	private static String chop(long at, String profile) {
		return "{\"gift_ms\":" + at + ",\"profile\":" + (profile == null ? null : "\"" + profile + "\"")
				+ ",\"tree_type\":\"fig\",\"rewards\":[{\"name\":\"Tender Wood\",\"amount\":5}],\"bonus_drops\":[]}\n";
	}

	private void skyHanniHas(String papaya, String grapes) throws Exception {
		Files.writeString(file(), "{\"storage\":{\"players\":{\"" + ME + "\":{\"profiles\":{\"papaya\":{\"foraging\":{\"trackerData\":" + papaya
				+ "}},\"grapes\":{\"foraging\":{\"trackerData\":" + grapes + "}}}}}}}");
		Files.setLastModifiedTime(file(), FileTime.fromMillis(SAVED));
	}

	private static String counts(int figs) {
		return "{\"treesCut\":{\"FIG\":" + figs + ",\"HELIX\":20},\"bucketedItems\":{\"FIG\":{\"TENDER_WOOD\":{\"timesGained\":1,\"totalAmount\":900},"
				+ "\"FIG_LOG\":{\"totalAmount\":5000},\"ENCHANTED_BOOK\":{\"totalAmount\":19}}}}";
	}

	private void playOn(String profile) {
		profiles.onMessage("You are playing on profile: " + profile);
		tracker.tick();
	}

	private int figs() {
		return tracker.total().get(TreeType.FIG).trees();
	}

	/** Hypixel says I have more gifts than anyone counted. */
	@Test
	void fillsInWhatNobodyCounted() throws Exception {
		int[] gifts = {0};
		tracker.fillInFrom(type -> type == TreeType.FIG ? gifts[0] : type == TreeType.HELIX ? 5_000 : 0);
		skyHanniHas(counts(100), "{\"treesCut\":{},\"bucketedItems\":{}}");
		playOn("Papaya");
		skyHanni.accept(skyHanni.read(ME, "Papaya"));
		assertEquals(101, figs());

		gifts[0] = 111; // 10 more, so 10 / 101 of what I have.
		tracker.tick();
		tracker.tick();
		assertEquals(111, figs(), "stacked or not added");
		assertEquals(10, tracker.filledIn(TreeType.FIG));
		assertEquals(905 + 89, amount("Tender Wood"));
		assertEquals(5000 / 160 + 3, amount("Enchanted Fig Log"));
		assertEquals(20, tracker.total().get(TreeType.HELIX).trees(), "20 trees are too few for an average");
		assertEquals(131, tracker.dyeMeter().trees());

		gifts[0] = 50; // Fewer than we counted, or switched off.
		tracker.tick();
		assertEquals(101, figs());
		assertEquals(905, amount("Tender Wood"));
	}

	private Long amount(String item) {
		Tally.Count count = tracker.total().get(TreeType.FIG).items().get(item);
		return count == null ? null : count.amount();
	}

	@Test
	void theTotalIsTheImportPlusWhatCameLater() throws Exception {
		assertEquals(4, figs());
		assertTrue(tracker.hasExtra());
		skyHanniHas(counts(100), "{\"treesCut\":{},\"bucketedItems\":{}}");
		byte[] before = Files.readAllBytes(file());
		playOn("Papaya");
		assertEquals(4, figs(), "changed without an import");

		Snapshot found = skyHanni.read(ME, "Papaya");
		skyHanni.accept(found);
		assertEquals(101, figs());
		assertEquals(905, amount("Tender Wood"));
		assertNull(amount("Fig Log"), "a second row of logs");
		assertEquals(5000 / 160, amount("Enchanted Fig Log"));
		assertEquals(5000L, snapshots.get("papaya").groups().get("fig").items().get("Fig Log"), "the import itself was changed");
		assertNull(amount("Mango Dye"), "extra.json still counts");
		assertFalse(tracker.hasExtra());
		assertEquals(20, tracker.total().get(TreeType.HELIX).trees());
		assertEquals(Map.of("ENCHANTED_BOOK", 19L), snapshots.get("papaya").groups().get("fig").other());

		// A new tree is added once, also after a restart.
		String line = chop(SAVED + 50, "Papaya");
		new JsonLines(dir.resolve("chops.jsonl")).append(JsonParser.parseString(line).getAsJsonObject());
		tracker.onChopSaved(JsonParser.parseString(line).getAsJsonObject(), Moment.now());
		assertEquals(102, figs());
		restart();
		assertEquals(102, figs());
		assertArrayEquals(before, Files.readAllBytes(file()), "SkyHanni's file was changed");
	}

	@Test
	void importingAgainReplacesAndUndoBringsEverythingBack() throws Exception {
		playOn("Papaya");
		skyHanniHas(counts(100), "{}");
		skyHanni.accept(skyHanni.read(ME, "Papaya"));
		skyHanniHas(counts(300), "{}");
		skyHanni.accept(skyHanni.read(ME, "Papaya"));
		assertEquals(301, figs());

		assertEquals("Import undone for Papaya", skyHanni.undo());
		assertEquals(4, figs());
		assertEquals(20, amount("Tender Wood"));
		assertEquals(1, amount("Mango Dye"));
		assertEquals("There is no import for Papaya", skyHanni.undo());
		restart();
		assertEquals(4, figs());
	}

	@Test
	void profilesAreNeverMixed() throws Exception {
		skyHanniHas(counts(100), counts(5000));
		playOn("Papaya");
		skyHanni.accept(skyHanni.read(ME, "Papaya"));
		playOn("Grapes");
		assertEquals(1, figs()); // Nothing imported here, so only the one I logged on it.
		skyHanni.accept(skyHanni.read(ME, "Grapes"));
		assertEquals(5001, figs());
		playOn("Papaya");
		assertEquals(101, figs());
		assertNull(skyHanni.read(new UUID(3, 4), "Papaya"), "took the data of another account");
	}

	@Test
	void anythingUnexpectedImportsNothing() throws Exception {
		assertNull(skyHanni.read(ME, "Papaya"), "no file");
		skyHanniHas("{\"treesCut\":{},\"bucketedItems\":{}}", "{}");
		assertNull(skyHanni.read(ME, "Papaya"), "an empty tracker");
		for (String tracker : List.of("{}", "[]", "null", "{\"treesCut\":{\"FIG\":1}}", "{\"treesCut\":{\"FIG\":1,\"OAK\":2},\"bucketedItems\":{}}",
				"{\"treesCut\":{\"FIG\":\"many\"},\"bucketedItems\":{}}", "{\"treesCut\":{\"FIG\":1},\"bucketedItems\":{\"FIG\":{\"FIG_LOG\":{\"amount\":3}}}}")) {
			skyHanniHas(tracker, "{}");
			assertNull(skyHanni.read(ME, "Papaya"), tracker);
		}
		for (String text : List.of("", "{ broken", "{}", "{\"storage\":{}}", "{\"storage\":{\"players\":{}}}")) {
			Files.writeString(file(), text);
			assertNull(skyHanni.read(ME, "Papaya"), text);
		}
	}

	@Test
	void aDamagedImportFileDoesNotStopTheGame() throws Exception {
		Files.writeString(dir.resolve("import.json"), "{ broken");
		restart();
		assertEquals(4, figs());
	}

	@Test
	void knowsSkyHannisNames() {
		assertEquals("Enchanted Book (Karma I)", SkyHanniImport.nameOf("KARMA;1", TreeType.HELIX));
		assertEquals("Enchanted Book (First Impression I)", SkyHanniImport.nameOf("ULTIMATE_FIRST_IMPRESSION;1", TreeType.FIG));
		assertEquals("Fading White Rune I", SkyHanniImport.nameOf("AXE_FADING_WHITE_RUNE;1", TreeType.FIG));
		assertEquals("Hummingbird Shard", SkyHanniImport.nameOf("ATTRIBUTE_SHARD_CHOP;1", TreeType.FIG));
		assertEquals("Enchanted Helix Log", SkyHanniImport.nameOf("ENCHANTED_HELIX_LOG", TreeType.HELIX));
		assertNull(SkyHanniImport.nameOf("AXE_FADING_WHITE_RUNE;2", TreeType.FIG));
	}
}
