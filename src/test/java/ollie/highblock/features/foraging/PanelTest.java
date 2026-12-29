package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ollie.highblock.core.JsonLines;
import ollie.highblock.core.Moment;
import ollie.highblock.core.Price;
import ollie.highblock.core.PriceService;
import ollie.highblock.core.PriceSource;
import ollie.highblock.core.PriceTable;
import ollie.highblock.core.SackParser;
import ollie.highblock.core.SessionClock;
import ollie.highblock.core.SoldPrice;
import ollie.highblock.core.imports.Snapshots;
import ollie.highblock.core.Tally;
import ollie.highblock.core.panel.PanelStyle;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Counting, prices and what the panel shows. */
class PanelTest {
	/** The popups of a real message. The price line is added by another mod. */
	private static final List<String> REAL_POPUPS = List.of("Added items:", "+86 Enchanted Fig Log (Enchanted Foraging Sack)",
			"+13,747 Fig Log (Foraging Sack)", "+1 Stretching Sticks (Foraging Sack)", "+22 Tender Wood (Foraging Sack)",
			"This message can be disabled in the settings.", "NPC Sell Price: 110,080 Coins",
			"Removed items:", "-13,760 Fig Log (Foraging Sack)");

	private static final PanelSettings TOTAL = settings(null, false, false);
	private static final PanelSettings SESSION = settings(null, true, false);
	private static final int ROWS = 10;

	@TempDir
	Path dir;

	@BeforeAll
	static void startMinecraftRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static PanelSettings settings(TreeType wood, boolean session, boolean grouped) {
		return new PanelSettings(wood, session, grouped, PriceSource.INSTANT_SELL, ROWS);
	}

	private static Moment at(long ms) {
		return new Moment(1_000_000 + ms, ms * 1_000_000);
	}

	// --- Sacks ---

	@Test
	void readsARealSacksMessage() {
		Map<String, Long> changes = SackParser.read(REAL_POPUPS);
		assertEquals(Map.of("Enchanted Fig Log", 86L, "Fig Log", -13L, "Stretching Sticks", 1L, "Tender Wood", 22L), changes);
		// Pressing used 13 logs from earlier messages, so those have to come off again.
		assertEquals(Map.of("Enchanted Fig Log", 86L, "Fig Log", -13L), Tracker.gainedLogs(TreeType.FIG, changes));
		assertEquals(Map.of(), Tracker.gainedLogs(TreeType.HELIX, changes));

		assertTrue(SackParser.read(List.of("Added items:", "", "+35 other items", "Bazaar Buy Price: 4,382 (each)")).isEmpty());
	}

	@Test
	void takingLogsOutIsNotALoss() {
		assertEquals(Map.of(), Tracker.gainedLogs(TreeType.FIG, Map.of("Fig Log", -640L)));
		assertEquals(Map.of(), Tracker.gainedLogs(TreeType.FIG, Map.of("Enchanted Fig Log", -5L)));
		// 2 enchanted logs explain 320 of these. I took out the rest.
		assertEquals(Map.of("Enchanted Fig Log", 2L, "Fig Log", -320L),
				Tracker.gainedLogs(TreeType.FIG, Map.of("Enchanted Fig Log", 2L, "Fig Log", -1000L)));
	}

	// --- Counting ---

	private static JsonObject chop(String type, String rewards, String bonus) {
		return JsonParser.parseString("{\"tree_type\":" + type + ",\"rewards\":[" + rewards + "],\"bonus_drops\":[" + bonus + "]}")
				.getAsJsonObject();
	}

	private static final String GIFT = "{\"name\":\"Forest Essence\",\"amount\":10},{\"name\":\"Foraging Experience\",\"amount\":500},"
			+ "{\"name\":\"Tender Wood\",\"amount\":5},{\"name\":\"Forest Whispers\",\"amount\":420}";
	private static final String STICKS = "{\"name\":\"Stretching Sticks\",\"chance_percent\":10.0}";
	/** As 0.0.2 wrote them: drops twice, and mobs as drops. */
	private static final String OLD_BONUS = STICKS + ",{\"name\":\"A Phanpyre fell from the Tree!\"},"
			+ "{\"name\":\"- Stretching Sticks\"},{\"name\":\"- A wild Phanpyre appeared!\"}";

	private static JsonObject withLogs(JsonObject line, double logs) {
		line.addProperty("estimated_logs", logs);
		return line;
	}

	private Tracker tracker() {
		return new Tracker(new JsonLines(dir.resolve("chops.jsonl")), new JsonLines(dir.resolve("logs.jsonl")), dir.resolve("extra.json"),
				new Snapshots(dir.resolve("import.json")), service(),
				() -> 60_000, () -> "Papaya", type -> type == TreeType.HELIX ? 200 : 0);
	}

	private PriceService service() {
		return new PriceService(dir.resolve("prices.json"), "http://127.0.0.1:1", () -> true);
	}

	private static Component sacks(List<String> popups) {
		return Component.literal("[Sacks] +13,856 items").withStyle(style ->
				style.withHoverEvent(new HoverEvent.ShowText(Component.literal(String.join("\n", popups)))));
	}

	@Test
	void countsOldAndNewLines() throws Exception {
		Files.writeString(dir.resolve("chops.jsonl"), chop("\"fig\"", GIFT, OLD_BONUS) + "\n{ broken\n"
				+ chop("\"fig\"", GIFT + ",{\"name\":\"Vinesap\",\"amount\":\"0-2\"}", STICKS) + "\n"
				+ chop("\"mangrove\"", GIFT, "") + "\n" + chop("null", GIFT, "") + "\n{}\n");
		Tracker tracker = tracker();

		Tally fig = tracker.total().get(TreeType.FIG);
		assertEquals(2, fig.trees());
		assertEquals(Set.of("Forest Essence", "Tender Wood", "Stretching Sticks"), fig.items().keySet());
		assertEquals(20, fig.items().get("Forest Essence").amount());
		assertEquals(2, fig.items().get("Stretching Sticks").amount());
		assertEquals(1, tracker.total().get(TreeType.MANGROVE).trees());
		assertEquals(0, tracker.session().get(TreeType.FIG).trees());
	}

	/** A felled tree with its size, as it is in chops.jsonl. */
	private static JsonObject felled(String type, Integer size, double cut, long hit, long gift) {
		JsonObject line = chop("\"" + type + "\"", "", "");
		line.addProperty("tree_size", size);
		line.addProperty("cut_percent", cut);
		line.addProperty("first_hit_ms", at(hit).epochMs());
		line.addProperty("gift_ms", at(gift).epochMs());
		line.addProperty("profile", "Papaya");
		return line;
	}

	/** Fells a tree the way GiftTracker does it. */
	private JsonObject fell(Tracker tracker, String type, Integer size, double cut, long hit, String... tabList) {
		JsonObject line = felled(type, size, cut, hit, hit + 5000);
		tracker.onHit(at(hit));
		tracker.addLogs(line, List.of(tabList));
		new JsonLines(dir.resolve("chops.jsonl")).append(line);
		tracker.onChopSaved(line, at(hit + 5500));
		return line;
	}

	private static Component sacks(int seconds, String... popups) {
		return Component.literal("[Sacks] +1 items. (Last " + seconds + "s.)").withStyle(style ->
				style.withHoverEvent(new HoverEvent.ShowText(Component.literal(String.join("\n", popups)))));
	}

	private static long logs(Map<TreeType, Tally> tallies, TreeType type) {
		Tally.Count count = tallies.get(type).items().get(type.enchantedLogName());
		return count == null ? 0 : count.amount();
	}

	@Test
	void logsComeFromTreesAndNeverFromSacksToo() {
		Tracker tracker = tracker();
		JsonObject first = fell(tracker, "fig", 100, 100, 0);
		assertTrue(first.get("estimated_logs").isJsonNull(), "made up a number");
		assertEquals(0, logs(tracker.session(), TreeType.FIG));
		assertTrue(tracker.isWaitingForLogs(TreeType.FIG));
		assertNull(row(PanelData.of(tracker, prices(190), SESSION, at(6000)), "Enchanted Fig Log").amount());

		// 1,600 logs from 100 blocks. From now on we know it, and the first tree counts too.
		tracker.onMessage(sacks(10, "+10 Enchanted Fig Log (Enchanted Foraging Sack)", "+1,600 Fig Log (Foraging Sack)", "-1,600 Fig Log (Foraging Sack)"), at(9000));
		assertEquals(16, tracker.logsPerBlock(TreeType.FIG));
		assertFalse(tracker.isWaitingForLogs(TreeType.FIG));
		assertNull(tracker.logsPerBlock(TreeType.MANGROVE), "used the number of another wood");

		assertEquals(3200, fell(tracker, "fig", 200, 100, 60_000).get("estimated_logs").getAsDouble());
		assertEquals(800, fell(tracker, "fig", 100, 50, 70_000).get("estimated_logs").getAsDouble());
		// More sacks add nothing, also not after a restart.
		tracker.onMessage(sacks(30, "+3,900 Fig Log (Foraging Sack)"), at(80_000));
		for (Tracker each : List.of(tracker, tracker())) {
			assertEquals(10 + 20 + 5, logs(each.total(), TreeType.FIG));
			assertNull(each.total().get(TreeType.FIG).items().get("Fig Log"), "two rows of logs");
		}
		assertEquals(35, logs(tracker.session(), TreeType.FIG));
	}

	@Test
	void anUnknownSizeUsesTheAverageAndAnUnknownCutNothing() {
		LogRates rates = new LogRates(type -> 200);
		assertEquals(150, rates.blocks(TreeType.HELIX, felled("helix", null, 75, 0, 1)));
		assertEquals(75, rates.blocks(TreeType.HELIX, felled("helix", 100, 75, 0, 1)));
		assertNull(rates.blocks(TreeType.HELIX, chop("\"helix\"", "", "")));
		assertNull(new LogRates(type -> 0).blocks(TreeType.HELIX, felled("helix", null, 75, 0, 1)));
	}

	private static JsonObject sackLine(long at, Integer seconds, long figs) {
		JsonObject line = new JsonObject();
		line.addProperty("at_ms", at(at).epochMs());
		line.addProperty("window_s", seconds);
		JsonObject logs = new JsonObject();
		logs.addProperty("Fig Log", figs);
		line.add("logs", logs);
		return line;
	}

	@Test
	void onlyMeasuresTreesThatAreCompletelyInTheMessages() {
		LogRates rates = new LogRates(type -> 0);
		rates.addChop(felled("fig", 100, 100, 10_000, 15_000));
		rates.addChop(felled("fig", 200, 100, 25_000, 38_000)); // Goes on into the second message.
		rates.addSacks(sackLine(32_000, 30, 2700));
		rates.addSacks(sackLine(45_000, 13, 2400));
		assertEquals(17, rates.measured(TreeType.FIG));

		// Far too many logs: we must have missed trees.
		rates.addChop(felled("fig", 5, 100, 60_000, 62_000));
		rates.addSacks(sackLine(66_000, 8, 13_747));
		assertEquals(17, rates.measured(TreeType.FIG));

		// Half of this one came before the message, and I helped with only a part of the next.
		rates.addChop(felled("fig", 100, 100, 80_000, 100_000));
		rates.addSacks(sackLine(105_000, 10, 900));
		rates.addChop(felled("fig", 100, 40, 200_000, 205_000));
		rates.addSacks(sackLine(210_000, 12, 1700));
		assertEquals(17, rates.measured(TreeType.FIG));
	}

	@Test
	void sellingLogsIsNotAnError() {
		Tracker tracker = tracker();
		fell(tracker, "fig", 100, 100, 0);
		tracker.onMessage(sacks(10, "+1,700 Fig Log (Foraging Sack)", "-900 Fig Log (Foraging Sack)"), at(9000));
		assertNull(tracker.logsPerBlock(TreeType.FIG));
		assertTrue(Tracker.tookOut(TreeType.FIG, List.of("-5 Enchanted Fig Log (Enchanted Foraging Sack)"), Map.of()));
		assertFalse(Tracker.tookOut(TreeType.FIG, REAL_POPUPS, SackParser.read(REAL_POPUPS)));
	}

	@Test
	void fortuneOnlyCountsIfItFitsWithTheSacks() {
		List<String> tab = List.of("Stats:", " Foraging Fortune: ☘1,494", " Fig Fortune: ☘116");
		assertEquals(1610, Fortune.of(tab, TreeType.FIG));
		assertNull(Fortune.of(tab, TreeType.HELIX), "half of the fortune is a wrong number");

		LogRates rates = new LogRates(type -> 0);
		assertEquals(17.1, rates.logsPerBlock(TreeType.FIG, 1610.0), 1e-9);
		assertNull(rates.logsPerBlock(TreeType.FIG, null));
		rates.addChop(felled("fig", 100, 100, 0, 5000));
		rates.addSacks(sackLine(10_000, 12, 1700));
		assertEquals(17.1, rates.logsPerBlock(TreeType.FIG, 1610.0), 1e-9);
		assertEquals(17, rates.logsPerBlock(TreeType.FIG, 1823.0), 1e-9);
	}

	@Test
	void theCheckComparesTreesWithSacks() {
		Tracker tracker = tracker();
		fell(tracker, "fig", 100, 100, 0);
		tracker.onMessage(sacks(10, "+1,700 Fig Log (Foraging Sack)"), at(9000));
		assertNull(tracker.check(TreeType.FIG), "that tree had no estimate");
		fell(tracker, "fig", 100, 100, 100_000);
		tracker.onMessage(sacks(10, "+1,600 Fig Log (Foraging Sack)"), at(109_000));
		assertEquals(new LogRates.Check(1700, 1600, 1), tracker.check(TreeType.FIG));
		assertEquals(6.25, tracker.check(TreeType.FIG).differencePercent(), 1e-9);
	}

	@Test
	void usualWorthComesFromTreesOfTheSameSize() {
		PriceService.save(dir.resolve("prices.json"), prices(100));
		Tracker tracker = tracker();
		assertNull(tracker.usualWorth(TreeType.FIG, 100, PriceSource.INSTANT_SELL));
		double[] logs = {1600, 1600, 3200, 1600, 48_000};
		int[] sizes = {100, 104, 300, 95, 100};
		for (int i = 0; i < logs.length; i++) tracker.onChopSaved(withLogs(felled("fig", sizes[i], 100, 0, i), logs[i]), at(i));
		tracker.onChopSaved(withLogs(felled("fig", 100, 40, 0, 9), 10), at(9)); // Someone else did most of it.
		double small = tracker.usualWorth(TreeType.FIG, 100, PriceSource.INSTANT_SELL);
		assertEquals(tracker.worthOf(withLogs(felled("fig", 100, 100, 0, 1), 1600), PriceSource.INSTANT_SELL).coins(), small, 1e-6);
		assertEquals(2 * small, tracker.usualWorth(TreeType.FIG, 300, PriceSource.INSTANT_SELL), small * 0.5);
		assertNull(tracker.usualWorth(TreeType.FIG, 200, PriceSource.INSTANT_SELL));
		assertNull(tracker.usualWorth(TreeType.HELIX, 100, PriceSource.INSTANT_SELL));
	}

	@Test
	void theDyeMeterStartsOverAtADye() throws Exception {
		String dye = "{\"name\":\"Mango Dye\",\"chance_percent\":0.0001}";
		Files.writeString(dir.resolve("chops.jsonl"), chop("\"fig\"", GIFT, "") + "\n" + chop("\"fig\"", GIFT, dye) + "\n"
				+ chop("\"fig\"", GIFT, "") + "\n" + chop("\"helix\"", GIFT, "") + "\n" + chop("null", GIFT, "") + "\n{}\n");
		Tracker tracker = tracker();
		assertEquals(2, tracker.dyeMeter().trees());
		tracker.onChopSaved(chop("\"fig\"", GIFT, ""), at(0));
		assertEquals(3, tracker.dyeMeter().trees());
		tracker.onChopSaved(chop("\"fig\"", GIFT, dye), at(0));
		assertEquals(0, tracker.dyeMeter().trees());
	}

	/** With my real numbers: what SkyHanni counted, and what I logged on this profile after that. */
	@Test
	void theDyeMeterCountsTheImportToo() throws Exception {
		Files.writeString(dir.resolve("import.json"), "{\"papaya\":{\"profile\":\"Papaya\",\"source\":\"SkyHanni\",\"importedMs\":1000,\"countedUntilMs\":1000,\"groups\":{"
				+ "\"fig\":{\"count\":23544,\"items\":{},\"other\":{}},\"helix\":{\"count\":1916,\"items\":{},\"other\":{}},\"mangrove\":{\"count\":1789,\"items\":{},\"other\":{}}}}}");
		List<String> lines = new ArrayList<>();
		for (String more : List.of("Papaya 500", "Papaya 2000", "Papaya 3000", "Mango 4000")) {
			JsonObject line = chop("\"fig\"", GIFT, "");
			line.addProperty("profile", more.split(" ")[0]);
			line.addProperty("gift_ms", Integer.parseInt(more.split(" ")[1]));
			lines.add(line.toString());
		}
		Files.writeString(dir.resolve("chops.jsonl"), String.join("\n", lines) + "\n");
		Tracker tracker = tracker();
		assertEquals(23_544 + 1_916 + 1_789 + 2, tracker.dyeMeter().trees());
		assertEquals("~4.5%", DyeMeter.text(tracker.dyeMeter().chanceSoFar()));
		tracker.resetSession();
		assertEquals(27_251, tracker.dyeMeter().trees(), "a new session changes nothing");

		String withDye = Files.readString(dir.resolve("import.json")).replaceFirst("\"items\":\\{}", "\"items\":{\"Mango Dye\":1}");
		Files.writeString(dir.resolve("import.json"), withDye);
		assertEquals(2, tracker().dyeMeter().trees(), "only what came after the import");
	}

	@Test
	void steadyWorthLeavesOutLuck() {
		PriceService.save(dir.resolve("prices.json"), prices(100));
		Tracker tracker = tracker();
		JsonObject line = withLogs(felled("fig", 100, 100, 0, 0), 1600);
		double normal = tracker.steadyWorth(line, PriceSource.INSTANT_SELL);
		assertEquals(tracker.worthOf(line, PriceSource.INSTANT_SELL).coins(), normal);
		line.add("bonus_drops", JsonParser.parseString("[" + STICKS + ",{\"name\":\"Signal Enhancer\",\"chance_percent\":0.4}]"));
		assertEquals(List.of("Signal Enhancer"), Tracker.rareDrops(line));
		JsonObject sticks = withLogs(felled("fig", 100, 100, 0, 0), 1600);
		sticks.add("bonus_drops", JsonParser.parseString("[" + STICKS + "]"));
		assertEquals(tracker.worthOf(sticks, PriceSource.INSTANT_SELL).coins(), tracker.steadyWorth(line, PriceSource.INSTANT_SELL));
	}

	/** Only with a copy of my own data: what the tags would say, and how long that takes to find out. */
	@Test
	void usualWorthOfMyOwnTrees() throws Exception {
		String mine = System.getenv("HIGHBLOCK_REAL_DATA");
		org.junit.jupiter.api.Assumptions.assumeTrue(mine != null);
		for (String file : List.of("chops.jsonl", "logs.jsonl", "prices.json")) Files.copy(java.nio.file.Path.of(mine, file), dir.resolve(file));
		Tracker tracker = tracker();
		for (int size : new int[] {104, 192, 300}) {
			long start = System.nanoTime();
			Double worth = tracker.usualWorth(TreeType.FIG, size, PriceSource.INSTANT_SELL);
			System.out.println("USUAL " + size + " " + worth + " in " + (System.nanoTime() - start) / 1e6 + " ms");
		}
	}

	@Test
	void starsCompareWithMyUsualGiftOfTheWood() {
		PriceService.save(dir.resolve("prices.json"), prices(100));
		Tracker tracker = tracker();
		GiftText.Worth worth = null;
		for (int i = 0; i < 5; i++) {
			JsonObject line = withLogs(felled("fig", 100, 100, 0, i), 1600);
			tracker.onChopSaved(line, at(i));
			worth = tracker.worthOf(line, PriceSource.INSTANT_SELL);
		}
		assertEquals(new GiftText.Worth(30_000.0, false, 1600.0, 2, 5), worth);
		JsonObject unseen = withLogs(felled("fig", 100, 100, 0, 6), 1600);
		unseen.remove("tree_size");
		assertTrue(tracker.worthOf(unseen, PriceSource.INSTANT_SELL).guess(), "we never saw this tree");
		JsonObject big = withLogs(felled("fig", 100, 100, 0, 10), 3200);
		tracker.onChopSaved(big, at(10));
		assertEquals(3, tracker.worthOf(big, PriceSource.INSTANT_SELL).stars());
		JsonObject small = withLogs(felled("fig", 100, 30, 0, 11), 480);
		tracker.onChopSaved(small, at(11));
		assertEquals(1, tracker.worthOf(small, PriceSource.INSTANT_SELL).stars());
		small.add("bonus_drops", JsonParser.parseString("[{\"name\":\"Signal Enhancer\",\"chance_percent\":0.4}]"));
		assertEquals(3, tracker.worthOf(small, PriceSource.INSTANT_SELL).stars(), "a rare drop");
		small.add("bonus_drops", JsonParser.parseString("[{\"name\":\"Mango Dye\",\"chance_percent\":0.0001}]"));
		assertEquals(3, tracker.worthOf(small, PriceSource.INSTANT_SELL).stars());
		assertEquals(2, tracker.worthOf(withLogs(felled("helix", 100, 100, 0, 12), 1), PriceSource.INSTANT_SELL).stars(), "nothing to compare with");
	}

	@Test
	void treesOfThreeSizesGetThreeKindsOfStars() {
		List<Double> usual = List.of(100.0, 100.0, 101.0, 200.0, 200.0, 201.0, 300.0, 301.0);
		assertEquals(1, Tracker.stars(60, usual));
		assertEquals(2, Tracker.stars(100, usual), "half of them are this small");
		assertEquals(2, Tracker.stars(200, usual));
		assertEquals(3, Tracker.stars(310, usual));
	}

	// --- Session ---

	@Test
	void theClockStopsWhenIDo() {
		SessionClock clock = new SessionClock(() -> 60_000);
		assertEquals(0, clock.elapsedMs(at(5000)));
		clock.hit(at(10_000));
		assertEquals(5000, clock.elapsedMs(at(15_000)));
		clock.hit(at(20_000));
		assertFalse(clock.isPaused(at(79_000)));
		assertTrue(clock.isPaused(at(80_000)));
		assertEquals(70_000, clock.elapsedMs(at(1_000_000)));
		clock.hit(at(1_000_000));
		assertEquals(75_000, clock.elapsedMs(at(1_005_000)));
	}

	@Test
	void treesPerMinuteLooksAtTheLastFiveMinutes() {
		SessionClock clock = new SessionClock(() -> 60_000);
		assertEquals(0, clock.treesPerMinute(at(0)));
		clock.hit(at(0));
		for (int tree = 1; tree <= 120; tree++) { // 10 minutes, 12 a minute
			clock.hit(at(tree * 5000));
			clock.treeFelled(at(tree * 5000));
			if (tree == 12) assertEquals(12, clock.treesPerMinute(at(60_000)), 0.01);
		}
		assertEquals(12, clock.treesPerMinute(at(600_000)), 0.3);
	}

	@Test
	void resetClearsOnlyTheSession() {
		Tracker tracker = tracker();
		tracker.onHit(at(0));
		tracker.onChopSaved(chop("\"fig\"", GIFT, STICKS), at(3000));
		assertEquals(1, tracker.session().get(TreeType.FIG).trees());
		tracker.resetSession();
		assertEquals(0, tracker.session().get(TreeType.FIG).trees());
		assertEquals(0, tracker.clock().elapsedMs(at(4000)));
		assertEquals(1, tracker.total().get(TreeType.FIG).trees());
	}

	// --- Prices ---

	/** Shaped like Hypixel's answers. */
	private static PriceTable prices(double essence) {
		return PriceTable.parse(JsonParser.parseString("""
				{"lastUpdated": 1000000, "products": {
				"ESSENCE_FOREST": {"sell_summary": [{"pricePerUnit": %s}, {"pricePerUnit": 1}], "buy_summary": [{"pricePerUnit": 231}]},
				"FIG_LOG": {"sell_summary": [{"pricePerUnit": 7}], "buy_summary": []},
				"ENCHANTED_FIG_LOG": {"sell_summary": [{"pricePerUnit": 3000}], "buy_summary": [{"pricePerUnit": 4000}]}}}
				""".formatted(essence)).getAsJsonObject(), JsonParser.parseString("""
				{"items": [{"id": "FIG_LOG", "name": "Fig Log", "npc_sell_price": 8}, {"id": "OLD_FIG", "name": "Fig Log"},
				{"id": "TENDER_WOOD", "name": "Tender Wood", "npc_sell_price": 200}]}
				""").getAsJsonObject()).withIds(GameItem.ids());
	}

	@Test
	void picksTheChosenPrice() {
		PriceTable table = prices(190);
		assertEquals(new Price(190, false), table.price("Forest Essence", PriceSource.INSTANT_SELL));
		assertEquals(new Price(231, false), table.price("Forest Essence", PriceSource.INSTANT_BUY));
		assertNull(table.price("Forest Essence", PriceSource.NPC_SELL));
		assertEquals(new Price(8, false), table.price("Fig Log", PriceSource.NPC_SELL));
		assertEquals(new Price(7, false), table.price("Fig Log", PriceSource.INSTANT_SELL));
		assertEquals(new Price(3000, false), table.price("Enchanted Fig Log", PriceSource.INSTANT_SELL));
		assertEquals(new Price(8, false), table.price("Fig Log", PriceSource.INSTANT_BUY)); // Nobody sells it, so what an NPC pays.
	}

	@Test
	void sessionKeepsItsPriceAndTheTotalFollowsToday() {
		PriceService.save(dir.resolve("prices.json"), prices(100));
		Tracker tracker = tracker();
		tracker.onHit(at(0));
		tracker.onChopSaved(chop("\"fig\"", GIFT, ""), at(3000));

		PriceTable later = prices(300);
		assertEquals(10 * 100, row(PanelData.of(tracker, later, SESSION, at(20_000)), "Forest Essence").coins());
		assertEquals(10 * 300, row(PanelData.of(tracker, later, TOTAL, at(20_000)), "Forest Essence").coins());
		// Tender Wood only has an NPC price here.
		assertEquals(5 * 200, row(PanelData.of(tracker, later, TOTAL, at(20_000)), "Tender Wood").coins());
		assertEquals(5, row(PanelData.of(tracker, later, TOTAL, at(20_000)), "Tender Wood").amount());
		assertEquals(4000, PanelData.of(tracker, later, TOTAL, at(20_000)).profit());
	}

	@Test
	void lastPricesAreKeptAndMarkedOld() throws Exception {
		Path file = dir.resolve("prices.json");
		assertNull(service().latest());
		PriceService.save(file, prices(190));
		PriceTable kept = service().latest();
		assertEquals(new Price(190, false), kept.price("Forest Essence", PriceSource.INSTANT_SELL));

		assertFalse(PanelData.of(tracker(), kept, TOTAL, at(60_000)).pricesAreOld());
		assertTrue(PanelData.of(tracker(), kept, TOTAL, at(PanelData.OLD_PRICES_MS + 1)).pricesAreOld());
		for (String broken : List.of("", "{}", "[]", "{ no")) {
			Files.writeString(file, broken);
			assertNull(service().latest(), broken);
		}
	}

	@Test
	void hypixelBeingDownChangesNothing() throws Exception {
		PriceService.save(dir.resolve("prices.json"), prices(190));
		PriceService service = service(); // Nothing listens on that address.
		service.tick();
		Thread.sleep(1500);
		assertEquals(new Price(190, false), service.latest().price("Forest Essence", PriceSource.INSTANT_SELL));
	}

	@Test
	void auctionsComeAfterTheBazaarAndBeforeAnNpc() {
		PriceTable table = prices(190).withAuctions(Map.of("ESSENCE_FOREST", 5.0, "DYE_MANGO", 32_000_000.0, "TENDER_WOOD", 100.0,
				"AXE_FADING_WHITE_RUNE;1", 70_000.0, "AXE_FADING_BLUE_RUNE;2", 775_000.0, "VINESAP", 0.0));
		for (PriceSource bazaar : List.of(PriceSource.INSTANT_SELL, PriceSource.INSTANT_BUY)) {
			assertFalse(table.price("Forest Essence", bazaar).asking());
			assertEquals(new Price(32_000_000, true), table.price("Mango Dye", bazaar));
			assertEquals(new Price(70_000, true), table.price("Fading White Rune I", bazaar));
			assertNull(table.price("Fading Blue Rune I", bazaar), "took the price of another level");
			assertNull(table.price("Vinesap", bazaar), "0 is not a price");
			// An NPC pays more than the cheapest seller asks.
			assertEquals(new Price(200, false), table.price("Tender Wood", bazaar));
		}
		assertNull(table.price("Mango Dye", PriceSource.NPC_SELL));
		assertNull(prices(0).price("Forest Essence", PriceSource.INSTANT_SELL), "0 is not a price");
	}

	@Test
	void realSalesComeBeforeWhatSellersAsk() {
		PriceTable table = prices(190).withAuctions(Map.of("DYE_MANGO", 40e6, "PET_ITEM_FORAGING_SKILL_BOOST_EPIC", 9e5))
				.withSold(Map.of("DYE_MANGO", new SoldPrice(0, 32e6, 17), "ESSENCE_FOREST", new SoldPrice(0, 1e6, 9),
						"PET_ITEM_FORAGING_SKILL_BOOST_EPIC", new SoldPrice(0, null, 2), "TENDER_WOOD", new SoldPrice(0, 50.0, 9)));
		assertEquals(new Price(32e6, false), table.price("Mango Dye", PriceSource.INSTANT_BUY));
		assertEquals(new Price(9e5, true), table.price("Epic Foraging Growth Boost", PriceSource.INSTANT_BUY), "too few sales");
		assertEquals(new Price(190, false), table.price("Forest Essence", PriceSource.INSTANT_SELL));
		assertEquals(new Price(200, false), table.price("Tender Wood", PriceSource.INSTANT_SELL), "an NPC pays more");
		assertNull(table.price("Mango Dye", PriceSource.NPC_SELL));
	}

	@Test
	void auctionPricesAreMarkedAndFollowToday() {
		Tracker tracker = tracker();
		tracker.onHit(at(0));
		tracker.onChopSaved(chop("\"fig\"", GIFT, "{\"name\":\"Mango Dye\"}"), at(1000));
		PanelData.Row dye = row(PanelData.of(tracker, prices(190).withAuctions(Map.of("DYE_MANGO", 30e6)), SESSION, at(1000)), "Mango Dye");
		assertTrue(dye.asking());
		assertEquals(30e6, dye.coins());
		assertNull(row(PanelData.of(tracker, prices(190), SESSION, at(1000)), "Mango Dye").coins(), "with auction prices off");
		assertFalse(row(PanelData.of(tracker, prices(190), TOTAL, at(1000)), "Forest Essence").asking());
	}

	@Test
	void theAuctionSettingWorksAndPricesFromBeforeItStillLoad() throws Exception {
		Path file = dir.resolve("prices.json");
		PriceService.save(file, prices(190).withAuctions(Map.of("DYE_MANGO", 30e6)));
		assertEquals(new Price(30e6, true), service().latest().price("Mango Dye", PriceSource.INSTANT_SELL));
		assertNull(new PriceService(file, "http://127.0.0.1:1", () -> false).latest().price("Mango Dye", PriceSource.INSTANT_SELL));

		JsonObject old = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
		old.remove("auctions");
		Files.writeString(file, old.toString());
		assertEquals(Map.of(), service().latest().auctions());
	}

	// --- What the panel shows ---

	private static PanelData.Row row(PanelData data, String label) {
		return data.rows().stream().filter(row -> row.label().equals(label)).findFirst().orElseThrow();
	}

	@Test
	void sortsByCoins() {
		Tracker tracker = tracker();
		tracker.onHit(at(0));
		tracker.onChopSaved(withLogs(chop("\"fig\"", GIFT, STICKS), 13_747), at(2000));
		tracker.onChopSaved(chop("\"mangrove\"", GIFT, ""), at(3000));

		PanelData all = PanelData.of(tracker, prices(190), TOTAL, at(3000));
		assertEquals(List.of("Enchanted Fig Log", "Forest Essence", "Tender Wood", "Stretching Sticks"),
				all.rows().stream().map(PanelData.Row::label).toList());
		assertEquals(20, row(all, "Forest Essence").amount()); // From both woods.
		assertEquals(13_747 / 160.0 * 3000 + 20 * 190 + 10 * 200, all.profit(), 0.01);
		assertEquals(2, all.trees());
		assertEquals(all.profit() / 2, all.rate());

		PanelData mangrove = PanelData.of(tracker, prices(190), settings(TreeType.MANGROVE, false, false), at(3000));
		assertEquals(1, mangrove.trees());
		assertEquals(1900 + 1000, mangrove.profit());
	}

	@Test
	void groupsLogsAndGifts() {
		Tracker tracker = tracker();
		tracker.onHit(at(0));
		tracker.onChopSaved(withLogs(chop("\"fig\"", GIFT, STICKS + ",{\"name\":\"Something New\"}"), 13_747), at(2000));

		PanelData data = PanelData.of(tracker, prices(190), settings(null, false, true), at(3000));
		assertEquals(List.of("Enchanted Fig Log", "Gift Items", "Rare Drops"), data.rows().stream().map(PanelData.Row::label).toList());
		assertEquals(85, row(data, "Enchanted Fig Log").amount());
		assertEquals(1900 + 1000, row(data, "Gift Items").coins());
	}

	@Test
	void theRestGoesTogether() {
		StringBuilder rewards = new StringBuilder(GIFT);
		for (int i = 0; i < 15; i++) rewards.append(",{\"name\":\"Thing ").append((char) ('A' + i)).append("\",\"amount\":1}");
		Tracker tracker = tracker();
		tracker.onChopSaved(chop("\"fig\"", rewards.toString(), ""), at(0));

		List<PanelData.Row> rows = PanelData.of(tracker, prices(190), TOTAL, at(0)).rows();
		assertEquals(ROWS + 1, rows.size());
		assertEquals("Forest Essence", rows.getFirst().label());
		assertEquals("Everything else", rows.getLast().label());

		assertEquals(17, PanelData.of(tracker, prices(190), TOTAL, at(0)).allRows().size());
	}

	@Test
	void extraCountsOnlyGoIntoTheTotal() throws Exception {
		Files.writeString(dir.resolve("extra.json"), "{\"note\":\"x\",\"helix\":{\"trees\":3,\"items\":{\"Helix Log\":1120}}}");
		Tracker tracker = tracker();
		assertEquals(3, tracker.total().get(TreeType.HELIX).trees());
		assertEquals(7, tracker.total().get(TreeType.HELIX).items().get("Enchanted Helix Log").amount());
		assertEquals(0, tracker.session().get(TreeType.HELIX).trees());

		Files.writeString(dir.resolve("extra.json"), "{ broken");
		assertEquals(0, tracker().total().get(TreeType.HELIX).trees());
	}

	@Test
	void logLinesHaveMyProfile() {
		Tracker tracker = tracker();
		tracker.onHit(at(0));
		tracker.onMessage(sacks(REAL_POPUPS), at(1000));
		assertEquals("Papaya", new JsonLines(dir.resolve("logs.jsonl")).readAll().getLast().get("profile").getAsString());
	}

	@Test
	void helixGiftsHaveTheirOwnWhispersAndRunesASymbol() {
		Tracker tracker = tracker();
		tracker.onChopSaved(chop("\"helix\"", "{\"name\":\"Desert Whispers\",\"amount\":350},{\"name\":\"HotF EXP\",\"amount\":30}",
				"{\"name\":\"◆ Fading Blue Rune I\"}"), at(0));
		assertEquals(Set.of("Fading Blue Rune I"), tracker.total().get(TreeType.HELIX).items().keySet());
	}

	@Test
	void everyItemHasALook() throws Exception {
		JsonObject looks = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/highblock/icons.json"))).getAsJsonObject();
		for (GameItem item : GameItem.values()) assertTrue(looks.has(item.displayName()), item.displayName());
		for (TreeType type : TreeType.values()) assertTrue(looks.has(type.logName()) && looks.has(type.enchantedLogName()), type.logName());
	}

	@Test
	void worksWithoutAnything() {
		for (PanelSettings settings : List.of(TOTAL, SESSION, settings(null, false, true))) {
			PanelData data = PanelData.of(tracker(), null, settings, at(0));
			assertTrue(data.rows().isEmpty());
			assertNull(data.rate());
			assertEquals(0, data.profit());
		}
	}

	@Test
	void coinsPerHourUsesTheSessionClock() {
		PriceService.save(dir.resolve("prices.json"), prices(100));
		Tracker tracker = tracker();
		tracker.onHit(at(0));
		tracker.onChopSaved(chop("\"fig\"", GIFT, ""), at(3000));
		tracker.onHit(at(36_000));
		assertNull(PanelData.of(tracker, null, SESSION, at(5000)).rate());
		assertEquals(200_000, PanelData.of(tracker, null, SESSION, at(36_000)).rate(), 0.01);
	}

	@Test
	void writesNumbersShort() {
		assertEquals("-", TrackerPanel.coins(null));
		assertEquals("0.1", TrackerPanel.coins(0.1));
		assertEquals("0", TrackerPanel.coins(0.0));
		assertEquals("950", TrackerPanel.coins(949.6));
		assertEquals("12.4k", TrackerPanel.coins(12_400.0));
		assertEquals("1.0M", TrackerPanel.coins(999_960.0));
		assertEquals("1.28B", TrackerPanel.coins(1_276_526_554.0));
		assertEquals("-13", TrackerPanel.coins(-13.0));
		assertEquals("12:40", TrackerPanel.time(760_000));
		assertEquals("1:02:40", TrackerPanel.time(3_760_000));

		assertEquals("x315,628", TrackerPanel.amount(new PanelData.Row("Fig Log", null, GameItem.Rarity.COMMON, 315_628L, null, false)));
		assertEquals("x12.0M", TrackerPanel.amount(new PanelData.Row("Fig Log", null, GameItem.Rarity.COMMON, 12_000_000L, null, false)));
		assertEquals("", TrackerPanel.amount(new PanelData.Row("Gift Items", null, GameItem.Rarity.COMMON, null, null, false)));
	}

	@Test
	void repeatedColoursDifferAndShadowsAreDark() {
		Set<Integer> greens = new HashSet<>();
		for (int i = 0; i < 5; i++) greens.add(PanelStyle.UNCOMMON.at(i));
		assertEquals(5, greens.size());
		assertEquals(PanelStyle.UNCOMMON.first(), PanelStyle.UNCOMMON.at(0));
		assertEquals(PanelStyle.UNCOMMON.at(3), PanelStyle.UNCOMMON.at(5));

		assertEquals(0xFF2B2B2B, PanelStyle.shadowOf(0xFFFFFF)); // 17% of white.
		int shadow = PanelStyle.shadowOf(0x55FF55); // Green, so turned a bit towards yellow.
		assertTrue((shadow >> 16 & 255) > (shadow & 255) && (shadow >> 8 & 255) < 100, Integer.toHexString(shadow));
	}

}
