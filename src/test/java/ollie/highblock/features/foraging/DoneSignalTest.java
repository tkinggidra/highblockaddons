package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonObject;
import ollie.highblock.core.Moment;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;

/** The Done signal on made-up trees, with a server that takes one log every 0.1 seconds. */
class DoneSignalTest {
	private final Set<BlockPos> world = new HashSet<>();
	private final List<Tree> trees = new ArrayList<>();
	private final List<JsonObject> endings = new ArrayList<>();
	private final List<String> said = new ArrayList<>();
	private final RunningHits hits = new RunningHits(() -> null);
	private final DoneSignal signal = new DoneSignal(hits, Map.of(TreeType.FIG, new DoneMargin(List.of(), endings::add), TreeType.MANGROVE, new DoneMargin(List.of(), endings::add)),
			(tree, stage, first, now) -> said.add(tree.key().getX() + " " + stage + (first ? "" : " again")));
	private final TreeWatcher watcher = new TreeWatcher(hits, signal);
	private long ms = 1_000_000;

	@BeforeAll
	static void startMinecraftRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** What Hypixel says at my first hit. Without it we stay quiet. */
	@BeforeEach
	void knowsMyHits() {
		mySweep(20);
	}

	private void mySweep(double logs) {
		for (String wood : List.of("Fig", "Mangrove")) hits.onSweep(new SweepDetails(new Moment(0, 0), wood, 950, 0, logs, new ArrayList<>()));
	}

	@Test
	void staysQuietWithoutMySweep() {
		Double[] tab = {null};
		RunningHits unknown = new RunningHits(() -> tab[0]);
		Tree tree = plant(TreeType.FIG, 0, 20);
		TreeWatcher.Watched watched = watcher.get(tree);
		unknown.onClick(tree.lowestBlock(), now());
		unknown.onChanged(watched, 20, List.of(tree.lowestBlock()), List.of(), now());
		assertFalse(unknown.isMine(watched));
		assertEquals(0, unknown.nextLogs(TreeType.FIG, watched));
		tab[0] = 30.0;
		assertEquals(6, unknown.nextLogs(TreeType.FIG, watched), "from the tab list");
		unknown.onClick(tree.lowestBlock(), now());
		unknown.onChanged(watched, 20, List.of(tree.lowestBlock()), List.of(), now());
		assertEquals(2, unknown.outlook(watched, now()).logs().size(), "half of the 6, and one is gone already");
	}

	/** With little Sweep a hit takes 3 logs, so only the last one is enough. */
	@Test
	void waitsLongerWithLittleSweep() {
		mySweep(3.6);
		Tree tree = plant(TreeType.FIG, 0, 40); // 34 have to go.
		for (int y = 0; y < 30; y += 3) {
			click(tree, y);
			wait(200);
			take(tree, y, y + 3);
			assertEquals(List.of(), said, "after " + (y + 3) + " logs");
		}
	}

	private Moment now() {
		return new Moment(ms, ms * 1_000_000);
	}

	/** A column of logs. */
	private Tree plant(TreeType type, int x, int size) {
		Map<BlockPos, String> blocks = new HashMap<>();
		for (int y = 0; y < size; y++) blocks.put(new BlockPos(x, 70 + y, 0), "log");
		Tree tree = new Tree(type, blocks);
		trees.add(tree);
		world.addAll(blocks.keySet());
		tick();
		return tree;
	}

	private void tick() {
		ms += 50;
		watcher.tick(new TreeWatcher.World() {
			@Override
			public boolean isLoaded(ChunkPos chunk) {
				return true;
			}

			@Override
			public boolean isTree(TreeType type, BlockPos pos) {
				return world.contains(pos);
			}
		}, trees, now());
		signal.tick(watcher, 0.85, type -> true, now());
	}

	private void wait(int laterMs) {
		for (int i = 0; i < laterMs; i += 50) tick();
	}

	private void click(Tree tree, int y) {
		BlockPos log = tree.lowestBlock().above(y);
		hits.onClick(log, now());
		if (watcher.get(tree) != null) signal.onClick(watcher.get(tree));
	}

	/** The server takes these logs, one every 0.1 seconds. */
	private void take(Tree tree, int from, int to) {
		for (int y = from; y < to; y++) {
			world.remove(tree.lowestBlock().above(y));
			wait(100);
		}
	}

	private void fall(Tree tree) {
		world.removeAll(tree.blocks().keySet());
		tick();
	}

	@Test
	void saysDoneOnceWhenTheHitIsEnough() {
		Tree tree = plant(TreeType.FIG, 0, 20); // 17 have to go, and one hit takes 20.
		click(tree, 0);
		wait(200);
		assertEquals(List.of(), said, "the server hasn't answered yet");
		take(tree, 0, 17);
		assertEquals(List.of(), signal.at(DoneSignal.Stage.NOT_DONE, watcher));
		assertEquals(List.of(tree), signal.at(DoneSignal.Stage.DONE, watcher));
		fall(tree);
		assertEquals(List.of("0 DONE"), said);
		assertEquals("right", endings.getFirst().get("ending").getAsString());
		assertEquals(List.of(), signal.at(DoneSignal.Stage.DONE, watcher));
	}

	@Test
	void aBigTreeNeedsMoreHits() {
		Tree tree = plant(TreeType.FIG, 0, 60);
		click(tree, 0);
		wait(200);
		take(tree, 0, 20);
		wait(3000);
		assertEquals(List.of(), said);
	}

	@Test
	void warnsWhenTheTreeDoesNotFall() {
		Tree tree = plant(TreeType.FIG, 0, 20);
		click(tree, 0);
		wait(200);
		take(tree, 0, 14); // The hit stops early.
		assertEquals(List.of("0 DONE"), said);
		wait(3000);
		assertEquals(List.of("0 DONE", "0 NOT_DONE"), said);
		assertEquals(List.of(tree), signal.at(DoneSignal.Stage.NOT_DONE, watcher));
		assertEquals("wrong", endings.getFirst().get("ending").getAsString());

		click(tree, 14); // I come back for it.
		wait(200);
		take(tree, 14, 17);
		fall(tree);
		assertEquals(List.of("0 DONE", "0 NOT_DONE", "0 DONE again"), said);

		world.addAll(tree.blocks().keySet()); // It grew back, so it counts as a new tree.
		tick();
		click(tree, 0);
		wait(200);
		take(tree, 0, 17);
		fall(tree);
		assertEquals("0 DONE", said.getLast());
	}

	@Test
	void twoTreesAtOnceDoNotMix() {
		Tree first = plant(TreeType.FIG, 0, 20);
		Tree second = plant(TreeType.FIG, 50, 60);
		click(first, 0);
		wait(100);
		click(second, 0);
		wait(200);
		for (int y = 0; y < 14; y++) {
			world.remove(first.lowestBlock().above(y));
			world.remove(second.lowestBlock().above(y));
			wait(100);
		}
		assertEquals(List.of(first), signal.at(DoneSignal.Stage.DONE, watcher));
		fall(first);
		wait(3000);
		assertEquals(List.of("0 DONE"), said, "the second is far from done");
		assertEquals("right", endings.getFirst().get("ending").getAsString(), "hits on another tree didn't help this one");
	}

	@Test
	void staysQuietForWoodsThatAreNotMeasuredAndForOthers() {
		Tree helix = plant(TreeType.HELIX, 0, 20);
		Tree fig = plant(TreeType.FIG, 50, 20);
		click(helix, 0);
		wait(200);
		take(helix, 0, 15);
		take(fig, 0, 15); // Somebody else chops it.
		assertEquals(List.of(), said);
	}

	@Test
	void aFewLogsThatStayAreNoMiss() {
		Tree tree = plant(TreeType.MANGROVE, 0, 87);
		for (int i = 0; i < 5; i++) {
			click(tree, i * 15);
			wait(200);
			take(tree, i * 15, i * 15 + 15);
		}
		assertEquals(List.of(tree), signal.at(DoneSignal.Stage.DONE, watcher));
		for (int y = 75; y < 84; y++) world.remove(tree.lowestBlock().above(y)); // It falls, but 3 logs stay.
		tick();
		wait(4000);
		assertEquals(List.of("0 DONE"), said);
		assertEquals("right", endings.getFirst().get("ending").getAsString());
		assertEquals("mangrove", endings.getFirst().get("tree_type").getAsString());
	}

	@Test
	void aWrongStyleHitTakesLess() {
		Tree tree = plant(TreeType.FIG, 0, 20);
		click(tree, 0);
		wait(150);
		List<SweepDetails.Penalty> penalties = new ArrayList<>();
		hits.onSweep(new SweepDetails(now(), "Fig", 950, 0, 20, penalties));
		penalties.add(new SweepDetails.Penalty("Wrong Style", -50, 10, "Cut the trunk first!!"));
		take(tree, 0, 10);
		assertEquals(List.of(), said);
	}

	@Test
	void learnsFromItsMisses() {
		DoneMargin margin = new DoneMargin(List.of(), endings::add);
		assertTrue(margin.isEnough(15, 10));
		assertFalse(margin.isEnough(14, 10));
		TreeWatcher.Watched tree = watcher.get(plant(TreeType.FIG, 0, 20));
		margin.add(DoneMargin.Ending.WRONG, tree, 3000, ms);
		assertFalse(margin.isEnough(16, 10));
		for (int i = 0; i < 99; i++) margin.add(DoneMargin.Ending.RIGHT, tree, 500, ms);
		assertEquals(1.25, margin.times(), 1e-6, "1 in 100 wrong is where it should stay");
		margin.add(DoneMargin.Ending.HELPED, tree, 500, ms);
		assertEquals(1.25, new DoneMargin(endings, line -> { }).times(), 1e-6, "forgot it after a restart");
	}
}
