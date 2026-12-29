package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ollie.highblock.core.Moment;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;

/** Plays a real session of chopping figs once more, tick by tick, and looks at what the Done signal says. */
class DoneSignalReplayTest {
	private static final int TICK_MS = 50;

	private final Set<BlockPos> standing = new HashSet<>();
	private final Set<BlockPos> loaded = new HashSet<>();
	private final List<Tree> trees = new ArrayList<>();
	private final List<JsonObject> endings = new ArrayList<>();
	private final Map<BlockPos, Integer> saidDone = new HashMap<>();
	private boolean silent;
	private final RunningHits hits = new RunningHits(() -> 862.0);
	private final DoneSignal signal = new DoneSignal(hits, Map.of(TreeType.FIG, new DoneMargin(List.of(), endings::add)), (tree, stage, first, now) -> {
		if (stage == DoneSignal.Stage.DONE && first) saidDone.merge(tree.key(), 1, Integer::sum);
	});
	private final TreeWatcher watcher = new TreeWatcher(hits, signal);

	@BeforeAll
	static void startMinecraftRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static BlockPos position(JsonElement xyz) {
		JsonArray numbers = xyz.getAsJsonArray();
		return new BlockPos(numbers.get(0).getAsInt(), numbers.get(1).getAsInt(), numbers.get(2).getAsInt());
	}

	private static List<BlockPos> positions(JsonObject line, String key) {
		return line.getAsJsonArray(key).asList().stream().map(DoneSignalReplayTest::position).toList();
	}

	private void tick(long ms) {
		Moment now = new Moment(ms, ms * 1_000_000);
		watcher.tick(new TreeWatcher.World() {
			@Override
			public boolean isLoaded(ChunkPos chunk) {
				return true;
			}

			@Override
			public boolean isTree(TreeType type, BlockPos pos) {
				return standing.contains(pos);
			}
		}, trees.stream().filter(tree -> loaded.contains(tree.lowestBlock())).toList(), now);
		signal.tick(watcher, 0.85, type -> true, now);
	}

	private void play(JsonObject line, long at) {
		switch (line.get("event").getAsString()) {
			case "seen" -> {
				Tree tree = treeAt(position(line.get("tree")));
				loaded.remove(tree.lowestBlock());
				tick(at);
				standing.addAll(tree.blocks().keySet());
				positions(line, "missing").forEach(standing::remove);
				loaded.add(tree.lowestBlock());
				tick(at);
			}
			case "hit" -> {
				BlockPos log = position(line.get("block"));
				hits.onClick(log, new Moment(at, at * 1_000_000));
				TreeWatcher.Watched tree = watcher.get(treeAt(log));
				if (tree != null) signal.onClick(tree);
			}
			case "sweep" -> {
				if (!silent) hits.onSweep(new SweepDetails(new Moment(at, at * 1_000_000), line.get("tree_name").getAsString(), 0, 0, line.get("logs").getAsDouble(), new ArrayList<>()));
			}
			case "gone" -> positions(line, "blocks").forEach(standing::remove);
			case "back" -> standing.addAll(positions(line, "blocks"));
			default -> { }
		}
	}

	private Tree treeAt(BlockPos pos) {
		return trees.stream().filter(tree -> tree.blocks().containsKey(pos)).findFirst().orElseThrow();
	}

	@Test
	void isRightOnRecordedTrees() throws IOException {
		assertEquals(Map.of("right", 7L, "helped", 2L), replay(), "I chopped 11 trees, and none of the green ones stayed");
		assertEquals(Set.of(1), Set.copyOf(saidDone.values()), "said it twice for a tree");
	}

	/** With Sweep Details off, there is only the Sweep in my tab list. */
	@Test
	void neverWrongWithoutTheMessages() throws IOException {
		silent = true;
		Map<String, Long> count = replay();
		System.out.println("SILENT " + count);
		assertEquals(null, count.get("wrong"));
		assertTrue(count.values().stream().mapToLong(n -> n).sum() >= 3, "never says it: " + count);
	}

	private Map<String, Long> replay() throws IOException {
		List<JsonObject> lines = new ArrayList<>();
		try (var in = new BufferedReader(new InputStreamReader(new GZIPInputStream(getClass().getResourceAsStream("/recorded-figs.jsonl.gz")), StandardCharsets.UTF_8))) {
			in.lines().map(line -> JsonParser.parseString(line).getAsJsonObject()).forEach(lines::add);
		}
		long now = 0;
		for (JsonObject line : lines) {
			if (line.get("event").getAsString().equals("tree")) {
				Map<BlockPos, String> blocks = new HashMap<>();
				positions(line, "blocks").forEach(pos -> blocks.put(pos, "stripped_spruce_wood"));
				trees.add(new Tree(TreeType.FIG, blocks));
				continue;
			}
			long at = line.get("at_ms").getAsLong();
			for (; now + TICK_MS < at; now += TICK_MS) tick(now + TICK_MS);
			play(line, at);
			if (line.get("event").getAsString().matches("gone|back")) tick(now = at);
		}
		Map<String, Long> count = endings.stream().collect(Collectors.groupingBy(line -> line.get("ending").getAsString(), Collectors.counting()));
		endings.forEach(line -> System.out.println("REPLAY " + line));
		return count;
	}
}
