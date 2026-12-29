package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import ollie.highblock.features.foraging.insights.Swoop;

import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

class TreeStatsTest {
	private static final Tree MINE = tree(10), OTHER = tree(50);

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static Tree tree(int x) {
		Map<BlockPos, String> logs = new HashMap<>();
		for (int y = 0; y < 30; y++) logs.put(new BlockPos(x, 70 + y, 10), "stripped_birch_wood");
		return new Tree(TreeType.HELIX, logs);
	}

	private static JsonObject chop(int x, boolean certain, long at, String drops) {
		return JsonParser.parseString("{\"tree_type\":\"helix\",\"first_hit_block\":[" + x + ",75,10],\"match_certain\":" + certain + ",\"chop_ms\":7000,\"gift_ms\":" + at
				+ ",\"rewards\":[],\"bonus_drops\":[" + drops + "],\"raw_gift\":[\"long\"]}").getAsJsonObject();
	}

	private static String drop(String name) {
		return "{\"name\":\"" + name + "\",\"chance_percent\":0.001}";
	}

	@Test
	void readsTheIslandPlaces() {
		IslandStatsConfig config = new IslandStatsConfig();
		assertEquals(new Vec3(-650.5, 90, -2.5), config.place(TreeType.FIG));
		assertEquals(new Vec3(-652.5, 99, 218.5), config.place(TreeType.HELIX));
		config.fig = "1 2.5, -3";
		assertEquals(new Vec3(1, 2.5, -3), config.place(TreeType.FIG));
		for (String bad : List.of("", "here", "1 / 2", "1 / 2 / x")) {
			config.fig = bad;
			assertNull(config.place(TreeType.FIG), bad);
		}
	}

	@Test
	void aHitStaysOnOneHelixWood() {
		assertTrue(TreeType.HELIX.sweepsTogether(Blocks.STRIPPED_BIRCH_LOG, Blocks.STRIPPED_BIRCH_WOOD));
		assertFalse(TreeType.HELIX.sweepsTogether(Blocks.STRIPPED_BIRCH_LOG, Blocks.STRIPPED_MANGROVE_WOOD));
		assertFalse(TreeType.HELIX.sweepsTogether("stripped_mangrove_log", "stripped_birch_wood"));
		assertTrue(TreeType.FIG.sweepsTogether(Blocks.STRIPPED_SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_WOOD));
		assertFalse(TreeType.FIG.sweepsTogether(Blocks.STRIPPED_SPRUCE_LOG, Blocks.STONE));
	}

	@Test
	void addsUpOneTree() {
		long noon = 1_798_459_200_000L; // 28 December 2026, 12:00 in London.
		TreeStats stats = new TreeStats(List.of(chop(10, true, noon, ""), chop(10, true, noon + 60_000, drop("Mango Dye")), chop(50, true, noon, ""), chop(10, false, noon, ""), new JsonObject()));
		stats.add(chop(10, true, noon + 120_000, drop("Chameleon Shard")));
		TreeStats.Stats mine = stats.of(MINE, line -> 1_000.0);
		assertEquals(new TreeStats.Stats(3, 3_000.0, 21_000, List.of("Mango Dye", "Chameleon Shard")), mine);
		assertEquals(List.of("Helix, chopped 3 times", "3.0k coins", "00:21 of your life", "Chameleon Shard", "Mango Dye"),
				TreeStatsTag.lines(MINE, mine).stream().map(TreeStatsTag.Line::text).toList());
		assertEquals(Set.of(MINE), stats.withDye(List.of(MINE, OTHER)));
		// A wood also counts the chop without a sure tree.
		TreeStats.Wood wood = stats.of(TreeType.HELIX, line -> line.get("bonus_drops").getAsJsonArray().isEmpty() ? 1_000.0 : 5_000.0, "today");
		assertEquals(new TreeStats.Wood(5, 13_000.0, 35_000, 5_000.0, 1), wood);
		assertEquals(List.of("Helix Trees", "1,200 / 2,500 gifts", "5 logged", "13.0k coins", "00:35 chopping", "best tree 5.0k", "1 dye"),
				IslandStats.lines(TreeType.HELIX, wood, new Swoop.Gifts(1_200, List.of(1_000, 2_500)), null).stream().map(IslandStats.Line::text).toList());
		assertEquals(List.of("Fig Trees", "none logged yet"), IslandStats.lines(TreeType.FIG, stats.of(TreeType.FIG, line -> 1.0, "today"), null, null).stream().map(IslandStats.Line::text).toList());
		// Trees from before this mod: its own time per tree, and everything rounded down.
		var logged = new TreeStats.Wood(100, 9.0, 499_999, 703_700.0, 0);
		assertEquals(List.of("Fig Trees", "25,343 trees", "~1.23B coins", "~35h chopping", "best tree 703.7k"),
				IslandStats.lines(TreeType.FIG, logged, null, new IslandStats.AllTime(25_343, 1_239_999_999.0)).stream().map(IslandStats.Line::text).toList());
		// Too few trees for an average time.
		assertEquals(List.of("Helix Trees", "1,200 / 2,500 gifts", "~4.0k coins", "best tree 5.0k", "1 dye"),
				IslandStats.lines(TreeType.HELIX, wood, new Swoop.Gifts(1_200, List.of(1_000, 2_500)), new IslandStats.AllTime(1_200, 4_099.0)).stream().map(IslandStats.Line::text).toList());
		assertNull(stats.of(OTHER, line -> null).coins());
		assertNull(stats.of(tree(90), line -> 1.0));
		assertEquals("Helix, not chopped yet", TreeStatsTag.lines(OTHER, null).getFirst().text());
	}
}
