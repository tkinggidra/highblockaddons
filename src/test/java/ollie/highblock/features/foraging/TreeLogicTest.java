package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonParser;

import ollie.highblock.core.Island;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TreeLogicTest {
	private static final BlockPos A = new BlockPos(-700, 70, 10);
	private static final String WOOD = "stripped_spruce_wood";

	@TempDir
	Path dir;

	@BeforeAll
	static void startMinecraftRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void scanFollowsDiagonalsAndStopsAtGaps() {
		BlockPos diagonal = A.offset(1, 1, 1);
		BlockPos otherTree = A.offset(4, 0, 0);
		Map<BlockPos, String> world = Map.of(A, WOOD, diagonal, WOOD, otherTree, WOOD);
		assertEquals(Map.of(A, WOOD, diagonal, WOOD), TreeScanner.scan(A, world::get));
	}

	@Test
	void scanGivesUpOnEndlessWood() {
		assertTrue(TreeScanner.scan(A, pos -> WOOD).isEmpty());
	}

	/** Logs on top of each other, from one height up to but not including another. */
	private static Map<BlockPos, String> trunk(int from, int to) {
		Map<BlockPos, String> logs = new HashMap<>();
		for (int y = from; y < to; y++) logs.put(A.above(y), WOOD);
		return logs;
	}

	@Test
	void sameTreeIsNeverStoredTwiceOrShrunk() {
		TreeStore store = TreeStore.load(dir.resolve("trees.json"), List.of());
		Map<BlockPos, String> whole = trunk(0, 100);
		assertEquals(TreeStore.Result.NEW, store.add(TreeType.FIG, whole));
		assertEquals(TreeStore.Result.ALREADY_KNOWN, store.add(TreeType.FIG, whole));
		assertEquals(TreeStore.Result.ALREADY_KNOWN, store.add(TreeType.FIG, trunk(40, 80)));
		// The last few logs of a tree I know are no loose piece.
		assertFalse(store.isLoosePiece(TreeType.FIG, trunk(97, 100).keySet()));
		assertEquals(TreeStore.Result.ALREADY_KNOWN, store.add(TreeType.FIG, trunk(97, 100)));
		assertEquals(1, store.trees().size());
		assertEquals(whole, store.trees().getFirst().blocks());
	}

	@Test
	void piecesJoinOnceTheWholeTreeIsSeen() {
		TreeStore store = TreeStore.load(dir.resolve("trees.json"), List.of());
		store.add(TreeType.FIG, trunk(0, 30));
		store.add(TreeType.FIG, trunk(60, 90));
		assertEquals(2, store.trees().size());
		assertEquals(TreeStore.Result.UPDATED, store.add(TreeType.FIG, trunk(0, 100)));
		assertEquals(1, store.trees().size());
	}

	@Test
	void looseBranchIsNoTree() {
		Path file = dir.resolve("trees.json");
		TreeStore store = TreeStore.load(file, List.of());
		store.add(TreeType.FIG, trunk(0, 100));
		// Like the real one: near a tree, but not touching it.
		assertEquals(TreeStore.Result.TOO_SMALL, store.add(TreeType.FIG, trunk(102, 107)));
		assertEquals(TreeStore.Result.TOO_SMALL, store.add(TreeType.FIG, trunk(102, 102 + TreeType.FIG.leastBlocks() - 1)));
		assertEquals(1, store.trees().size());
		assertEquals(100, store.averageSize(TreeType.FIG));
		// The smallest real tree is a helix of 45.
		assertEquals(TreeStore.Result.NEW, store.add(TreeType.HELIX, trunk(0, 45)));
	}

	@Test
	void almostFelledNewTreeIsSavedWholeTheNextTime() {
		TreeStore store = TreeStore.load(dir.resolve("trees.json"), List.of());
		assertEquals(TreeStore.Result.TOO_SMALL, store.add(TreeType.FIG, trunk(90, 100)));
		assertEquals(TreeStore.Result.NEW, store.add(TreeType.FIG, trunk(0, 100)));
		assertEquals(trunk(0, 100), store.trees().getFirst().blocks());
	}

	@Test
	void oldLoosePieceIsIgnoredButStaysInTheFile() throws Exception {
		Path file = dir.resolve("trees.json");
		String branch = "{\"stripped_spruce_wood\": [[-753,139,-12],[-752,139,-13],[-751,139,-13],[-750,139,-13],[-749,139,-12]]}";
		String before = "{\"moonglade marsh\": {\"fig\": [" + branch + "], \"mangrove\": []}, \"torrhus canyon\": {\"helix\": []}}";
		Files.writeString(file, before);
		TreeStore store = TreeStore.load(file, List.of());
		assertEquals(before, Files.readString(file), "loading changed the file");
		assertTrue(store.trees().isEmpty());
		assertNull(store.find(TreeType.FIG, new BlockPos(-751, 139, -13)));

		store.add(TreeType.FIG, trunk(0, 100));
		String after = Files.readString(file);
		for (String log : List.of("[-753,139,-12]", "[-752,139,-13]", "[-751,139,-13]", "[-750,139,-13]", "[-749,139,-12]")) {
			assertTrue(after.replace(" ", "").contains(log), "saving dropped " + log);
		}
		assertEquals(1, TreeStore.load(file, List.of()).trees().size());
	}

	@Test
	void oldPieceOfARealTreeGoesOnceTheTreeIsSaved() throws Exception {
		Path file = dir.resolve("trees.json");
		Files.writeString(file, "{\"moonglade marsh\": {\"fig\": [{\"stripped_spruce_wood\": [[" + A.getX() + "," + A.getY() + "," + A.getZ() + "]]}]}}");
		TreeStore store = TreeStore.load(file, List.of());
		assertEquals(TreeStore.Result.NEW, store.add(TreeType.FIG, trunk(0, 100)));
		assertEquals(1, JsonParser.parseString(Files.readString(file)).getAsJsonObject()
				.getAsJsonObject("moonglade marsh").getAsJsonArray("fig").size());
	}

	@Test
	void reloadingGivesTheSameTrees() {
		Path file = dir.resolve("foraging/trees.json");
		TreeStore store = TreeStore.load(file, List.of());
		Map<BlockPos, String> fig = trunk(0, 100);
		fig.put(A, "stripped_spruce_log");
		Map<BlockPos, String> helix = trunk(0, 45);
		helix.replaceAll((pos, id) -> pos.getY() < A.getY() + 20 ? "stripped_birch_wood" : "stripped_mangrove_wood");
		store.add(TreeType.FIG, fig);
		store.add(TreeType.HELIX, helix);
		assertEquals(List.of(fig, helix), TreeStore.load(file, List.of()).trees().stream().map(Tree::blocks).toList());
	}

	/** What the mod comes with, and what goes on top of it. */
	private TreeStore withMap(Tree... builtIn) {
		return TreeStore.load(dir.resolve("trees.json"), List.of(builtIn));
	}

	@Test
	void aBuiltInTreeIsKnownAndNeverSaved() {
		TreeStore store = withMap(new Tree(TreeType.FIG, trunk(0, 100)));
		assertEquals(1, store.trees().size());
		assertTrue(store.isBuiltIn(store.find(TreeType.FIG, A)));
		assertEquals(TreeStore.Result.ALREADY_KNOWN, store.add(TreeType.FIG, trunk(0, 100)));
		assertEquals(TreeStore.Result.ALREADY_KNOWN, store.add(TreeType.FIG, trunk(60, 100)), "half-chopped");
		assertEquals(TreeStore.Result.ALREADY_KNOWN, store.add(TreeType.FIG, trunk(95, 100)), "nearly gone");
		assertFalse(Files.exists(dir.resolve("trees.json")));
	}

	@Test
	void myTreeReplacesABuiltInOneThatChanged() throws Exception {
		Tree fig = new Tree(TreeType.FIG, trunk(0, 100));
		Tree other = new Tree(TreeType.HELIX, trunk(300, 345));
		TreeStore store = withMap(fig, other);
		assertEquals(TreeStore.Result.NEW, store.add(TreeType.FIG, trunk(50, 160)));
		for (TreeStore each : List.of(store, withMap(fig, other))) {
			assertEquals(2, each.trees().size());
			assertEquals(trunk(50, 160), each.find(TreeType.FIG, A.above(60)).blocks());
			assertNull(each.find(TreeType.FIG, A));
		}
		assertFalse(Files.readString(dir.resolve("trees.json")).contains("[" + A.getX() + "," + A.getY() + "," + A.getZ() + "]"));
		assertEquals(1, withMap().trees().size(), "a built-in tree was saved");
	}

	@Test
	void myOlderPartOfABuiltInTreeDoesNotShrinkIt() {
		withMap().add(TreeType.FIG, trunk(40, 100));
		TreeStore store = withMap(new Tree(TreeType.FIG, trunk(0, 100)));
		assertEquals(1, store.trees().size());
		assertEquals(100, store.trees().getFirst().blocks().size());
	}

	@Test
	void theMapHasAllTrees() {
		TreeStore store = TreeStore.load(dir.resolve("trees.json"), BuiltInTrees.load());
		Map<TreeType, Integer> expected = Map.of(TreeType.FIG, 41, TreeType.MANGROVE, 20, TreeType.HELIX, 62);
		expected.forEach((type, count) -> assertEquals((long) count, store.trees().stream().filter(tree -> tree.type() == type).count(), type.key()));
		Set<BlockPos> logs = new HashSet<>();
		for (Tree tree : store.trees()) {
			assertTrue(tree.blocks().size() >= tree.type().leastBlocks());
			for (Map.Entry<BlockPos, String> log : tree.blocks().entrySet()) {
				assertTrue(logs.add(log.getKey()), "in two trees: " + log);
				assertTrue(tree.type().contains(BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(log.getValue()))), "wrong block: " + log);
			}
		}
	}

	@Test
	void aDamagedFileIsKeptAside() throws Exception {
		Path file = dir.resolve("trees.json");
		Files.writeString(file, "{ broken");
		// It used to stop the game. Now we start without it, and the next save can't lose what was in there.
		TreeStore store = TreeStore.load(file, List.of());
		assertEquals(List.of(), store.trees());
		assertEquals("{ broken", Files.readString(dir.resolve("broken-trees.json")));
	}

	@Test
	void readsTheIslandFromTheTabList() {
		assertEquals(Island.MOONGLADE_MARSH, Island.fromTabList(List.of("Info", " Area: Moonglade Marsh ")));
		assertEquals(Island.TORRHUS_CANYON, Island.fromTabList(List.of("Area: Torrhus Canyon")));
		assertNull(Island.fromTabList(List.of("Area: Hub")));
		assertNull(Island.fromTabList(List.of("Moonglade Marsh")));
		assertTrue(Island.saysArea(List.of("Info", " Area: Hub")) && Island.saysArea(List.of(" Dungeon: Catacombs")));
		assertFalse(Island.saysArea(List.of("Info", "Profile: Papaya")));
	}
}
