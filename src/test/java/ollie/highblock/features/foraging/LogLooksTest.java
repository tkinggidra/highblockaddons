package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ollie.highblock.core.Island;
import ollie.highblock.core.highlight.Surface;
import ollie.highblock.core.pictures.Pictures;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which names work for the look of a log, and which logs get it. The drawing itself is in the game test. */
class LogLooksTest {
	@BeforeAll
	static void startMinecraftRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void findsBlocksTheWayPeopleTypeThem() {
		for (String name : Arrays.asList("cherry_log", "Cherry Log", " minecraft:cherry_log ")) assertEquals(Blocks.CHERRY_LOG, LogLooks.find(name));
		assertEquals(Blocks.GOLD_BLOCK, LogLooks.find("gold_block"));

		assertEquals(Surface.Moving.VOID, Surface.Moving.find(" Void"));
		assertEquals(Surface.Moving.GALAXY, Surface.Moving.find("galaxy"));
		assertNull(Surface.Moving.find("cherry_log"));
		assertNull(Surface.Moving.find(null));
	}

	@Test
	void onlyFullBlocks() {
		for (String name : Arrays.asList(null, "", "  ", "cherry", "a:b:c", "ünknown", "air", "glass", "oak_fence", "water", "oak_leaves", "chest", "torch")) {
			assertNull(LogLooks.find(name), name);
		}
	}

	/** A trunk that is just big enough to be a tree, starting here. */
	private static Map<BlockPos, String> logs(BlockPos low) {
		Map<BlockPos, String> logs = new HashMap<>();
		for (int y = 0; y < TreeType.FIG.leastBlocks(); y++) logs.put(low.above(y), "stripped_spruce_wood");
		return logs;
	}

	@Test
	void onlyLogsOfSavedTreesChange(@TempDir Path dir) {
		BlockState fig = Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState();
		BlockPos saved = new BlockPos(10, 70, 10);
		BlockPos unsaved = new BlockPos(30, 70, 10);
		TreeStore store = TreeStore.load(dir.resolve("trees.json"), List.of());
		store.add(TreeType.FIG, logs(saved));
		ForagingConfig.LooksPage settings = new ForagingConfig.LooksPage();
		LogLooks looks = new LogLooks(settings, new Pictures(dir.resolve("textures")));

		looks.tick(null, Island.MOONGLADE_MARSH, store.trees());
		assertNull(looks.lookOf(saved, fig), "changed without a setting");

		settings.fig = "gold_block";
		looks.tick(null, Island.MOONGLADE_MARSH, store.trees());
		assertEquals(Blocks.GOLD_BLOCK, looks.lookOf(saved, fig).getBlock());
		assertEquals(Blocks.GOLD_BLOCK, looks.lookOf(saved.above(), fig).getBlock());
		for (Direction side : Direction.values()) {
			if (side != Direction.UP) assertNull(looks.lookOf(saved.relative(side), fig), "the same wood right next to the tree, " + side);
		}
		assertNull(looks.lookOf(new BlockPos(500, 70, 500), fig), "the same wood far away");
		assertNull(looks.lookOf(saved, Blocks.DIRT.defaultBlockState()), "another block where the tree stood");
		assertNull(looks.lookOf(saved, Blocks.MANGROVE_WOOD.defaultBlockState()), "another wood where the tree stood");

		// A new tree changes once it is saved, and the first one stays changed.
		assertNull(looks.lookOf(unsaved, fig), "a tree that isn't saved");
		store.add(TreeType.FIG, logs(unsaved));
		looks.tick(null, Island.MOONGLADE_MARSH, store.trees());
		assertEquals(Blocks.GOLD_BLOCK, looks.lookOf(unsaved, fig).getBlock());
		assertEquals(Blocks.GOLD_BLOCK, looks.lookOf(saved, fig).getBlock());

		looks.tick(null, Island.TORRHUS_CANYON, store.trees());
		assertNull(looks.lookOf(saved, fig), "the same place on another island");
		looks.tick(null, null, store.trees());
		assertNull(looks.lookOf(saved, fig), "outside SkyBlock");
		settings.show = false;
		looks.tick(null, Island.MOONGLADE_MARSH, store.trees());
		assertNull(looks.lookOf(saved, fig), "switched off");
	}

	@Test
	void helixHasTwoWoods(@TempDir Path dir) {
		BlockPos beige = new BlockPos(10, 70, 10), red = beige.above();
		TreeStore store = TreeStore.load(dir.resolve("trees.json"), List.of());
		Map<BlockPos, String> logs = new HashMap<>();
		for (int y = 0; y < TreeType.HELIX.leastBlocks(); y++) logs.put(beige.above(y), y % 2 == 0 ? "stripped_birch_wood" : "stripped_mangrove_wood");
		store.add(TreeType.HELIX, logs);
		ForagingConfig.LooksPage settings = new ForagingConfig.LooksPage();
		settings.helix = "gold_block";
		settings.repair();
		assertEquals("gold_block", settings.helixRed, "the look from before 0.0.25");
		settings.helixRed = "cherry_log";
		LogLooks looks = new LogLooks(settings, new Pictures(dir.resolve("textures")));
		looks.tick(null, Island.TORRHUS_CANYON, store.trees());
		assertEquals(Blocks.GOLD_BLOCK, looks.lookOf(beige, Blocks.STRIPPED_BIRCH_WOOD.defaultBlockState()).getBlock());
		assertEquals(Blocks.CHERRY_LOG, looks.lookOf(red, Blocks.STRIPPED_MANGROVE_WOOD.defaultBlockState()).getBlock());
		settings.helixRed = "";
		looks.tick(null, Island.TORRHUS_CANYON, store.trees());
		assertNull(looks.lookOf(red, Blocks.STRIPPED_MANGROVE_WOOD.defaultBlockState()));
	}

}
