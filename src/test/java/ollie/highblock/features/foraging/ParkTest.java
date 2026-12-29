package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ollie.highblock.core.Island;
import ollie.highblock.core.PriceSource;
import ollie.highblock.core.PriceTable;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;

class ParkTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void knowsItsWoods() {
		assertEquals(Island.THE_PARK, Island.fromTabList(List.of("Area: The Park")));
		assertEquals(TreeType.DARK_OAK, TreeType.of(Island.THE_PARK, Blocks.DARK_OAK_LOG));
		assertNull(TreeType.of(Island.MOONGLADE_MARSH, Blocks.DARK_OAK_LOG));
		assertNull(TreeType.of(Island.THE_PARK, Blocks.STRIPPED_SPRUCE_LOG));
		assertEquals(TreeType.DARK_OAK, TreeType.fromName("Dark Oak"));
		assertEquals("dark oak", TreeType.DARK_OAK.key());
		assertEquals("Enchanted Dark Oak Log", TreeType.DARK_OAK.enchantedLogName());
	}

	/** The names in my files may never change. */
	@Test
	void oldNamesStay() {
		assertEquals(List.of("fig", "mangrove", "helix"), List.of(TreeType.FIG.key(), TreeType.MANGROVE.key(), TreeType.HELIX.key()));
	}

	@Test
	void smallTreesCountHere(@TempDir Path folder) throws Exception {
		TreeStore store = TreeStore.load(folder.resolve("trees.json"), List.of());
		Map<BlockPos, String> birch = new HashMap<>();
		for (int y = 70; y < 76; y++) birch.put(new BlockPos(-300, y, -20), "birch_log");
		assertEquals(TreeStore.Result.NEW, store.add(TreeType.BIRCH, birch));
		assertEquals(TreeStore.Result.TOO_SMALL, store.add(TreeType.FIG, birch));
		assertEquals(birch, TreeStore.load(folder.resolve("trees.json"), List.of()).find(TreeType.BIRCH, new BlockPos(-300, 72, -20)).blocks());
		assertTrue(JsonParser.parseString(Files.readString(folder.resolve("trees.json"))).getAsJsonObject().getAsJsonObject("the park").has("dark oak"));
	}

	@Test
	void knowsThePriceOfOldLogs() {
		PriceTable prices = new PriceTable(0, Map.of("LOG:2", 6.6, "FIG_LOG", 9.0), Map.of(), Map.of(), Map.of(), Map.of(), Map.of()).withIds(TreeType.LOG_IDS);
		assertEquals(6.6, prices.price("Birch Log", PriceSource.INSTANT_SELL).coins());
		assertEquals(9.0, prices.price("Fig Log", PriceSource.INSTANT_SELL).coins());
	}

	@Test
	void onlyGiftsGiveDyes() {
		for (TreeType type : TreeType.values()) assertEquals(type.island() != Island.THE_PARK, type.givesGifts());
		assertFalse(TreeType.fromLine(JsonParser.parseString("{\"tree_type\":\"birch\"}").getAsJsonObject()).orElseThrow().givesGifts());
		assertTrue(TreeType.fromLine(JsonParser.parseString("{\"tree_type\":null}").getAsJsonObject()).isEmpty());
	}
}
