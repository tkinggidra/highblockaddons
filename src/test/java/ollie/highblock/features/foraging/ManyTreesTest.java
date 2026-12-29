package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.*;

import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import ollie.highblock.core.JsonLines;
import ollie.highblock.core.PriceService;
import ollie.highblock.core.PriceSource;
import ollie.highblock.core.PriceTable;
import ollie.highblock.core.imports.Snapshots;

import com.google.gson.JsonObject;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** After a year of chopping the log is long. That must not make the game slow. */
class ManyTreesTest {
	private static final int TREES = 25_000;
	/** Far more than it takes, so that a slow computer doesn't fail. It is here to notice when work grows with the square. */
	private static final long PATIENCE_MS = 20_000;

	@TempDir
	Path dir;

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private Tracker tracker;
	private JsonLines log;

	private static String line(int i) {
		String filler = "\"  +10 Forest Essence and some more text as Hypixel writes it\",".repeat(25);
		return "{\"tree_type\":\"" + (i % 3 == 0 ? "mangrove" : "fig") + "\",\"profile\":\"Papaya\",\"first_hit_ms\":" + i * 10_000L + ",\"gift_ms\":" + (i * 10_000L + 5_000) + ",\"chop_ms\":5000,\"travel_ms\":3000,"
				+ "\"tree_size\":196,\"cut_percent\":100,\"match_certain\":true,\"first_hit_block\":[" + i % 60 + ",80,0],\"rewards\":[{\"name\":\"Forest Essence\",\"amount\":10},{\"name\":\"Tender Wood\",\"amount\":5}],"
				+ "\"bonus_drops\":[" + (i % 100 == 0 ? "{\"name\":\"Chameleon Shard\",\"chance_percent\":0.5}" : "") + "],\"raw_gift\":[" + filler + "\"\"]}";
	}

	private void start() throws Exception {
		Path file = dir.resolve("chops.jsonl");
		try (BufferedWriter out = Files.newBufferedWriter(file)) {
			for (int i = 0; i < TREES; i++) out.write(line(i) + "\n");
		}
		Path prices = dir.resolve("prices.json");
		PriceService.save(prices, new PriceTable(1, Map.of("ESSENCE_FOREST", 200.0, "TENDER_WOOD", 90.0), Map.of(), Map.of(), Map.of("Forest Essence", "ESSENCE_FOREST"), Map.of(), Map.of()));
		log = new JsonLines(file);
		tracker = new Tracker(log, new JsonLines(dir.resolve("logs.jsonl")), dir.resolve("extra.json"), new Snapshots(dir.resolve("import.json")),
				new PriceService(prices, "http://127.0.0.1:1", () -> true), () -> 60_000, () -> "Papaya", type -> 200);
	}

	@Test
	void aLongLogIsReadOnceAndThenOnlyAddedTo() throws Exception {
		long began = System.nanoTime();
		start();
		long counted = System.nanoTime();
		TreeStats stats = new TreeStats(log.readAll());
		long read = System.nanoTime();
		AtomicInteger asked = new AtomicInteger();
		java.util.function.Function<JsonObject, Double> worth = one -> {
			asked.incrementAndGet();
			return tracker.coinsOf(one, PriceSource.INSTANT_SELL);
		};
		TreeStats.Wood figs = stats.of(TreeType.FIG, worth, 1);
		long added = System.nanoTime();
		assertEquals(TREES, figs.trees() + stats.of(TreeType.MANGROVE, worth, 1).trees());
		assertEquals(figs.trees() * 2_450.0, figs.coins(), 1);
		assertEquals(TREES, asked.get());

		// The same prices: nothing to do. One more tree: only that one. New prices: all of them again.
		assertEquals(figs, stats.of(TreeType.FIG, worth, 1));
		assertEquals(TREES, asked.get());
		stats.add(com.google.gson.JsonParser.parseString(line(1)).getAsJsonObject());
		assertEquals(figs.trees() + 1, stats.of(TreeType.FIG, worth, 1).trees());
		assertEquals(TREES + 1, asked.get());
		assertEquals(figs.trees() + 1, stats.of(TreeType.FIG, one -> 1.0, 2).coins());

		long ms = (System.nanoTime() - began) / 1_000_000;
		System.out.printf("%,d trees: written and counted in %d ms, read again in %d ms, worth of all figs in %d ms%n", TREES, (counted - began) / 1_000_000, (read - counted) / 1_000_000, (added - read) / 1_000_000);
		assertTrue(ms < PATIENCE_MS, "took " + ms + " ms");
	}

	@Test
	void theQuickWorthIsTheSameAsTheFullOne() throws Exception {
		start();
		for (JsonObject one : List.of(log.readAll().getFirst(), log.readAll().getLast())) {
			for (PriceSource source : PriceSource.values()) assertEquals(tracker.worthOf(one, source).coins(), tracker.coinsOf(one, source));
		}
		JsonObject unknown = com.google.gson.JsonParser.parseString("{\"tree_type\":null}").getAsJsonObject();
		assertNull(tracker.coinsOf(unknown, PriceSource.INSTANT_SELL));
	}
}
