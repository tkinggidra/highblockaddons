package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ollie.highblock.core.Moment;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RegrowTest {
	@TempDir
	Path dir;

	/** The blocks that stand in the fake world. */
	private final Set<BlockPos> world = new HashSet<>();
	private boolean loaded = true;
	private final List<JsonObject> saved = new ArrayList<>();
	private final RegrowTimes times = new RegrowTimes(List.of(), saved::add);
	private final RegrowTimers timers = new RegrowTimers(times);
	private boolean recording = true;
	private SweepRecorder recorder;
	private TreeWatcher watcher;
	private final List<Tree> trees = new ArrayList<>();
	private long ms = 1_000_000;

	@BeforeAll
	static void startMinecraftRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void start() {
		recorder = new SweepRecorder(dir.resolve("sweeps.jsonl"), 20_000, () -> recording, Runnable::run);
		watcher = new TreeWatcher(timers, recorder);
	}

	private Moment now() {
		return new Moment(ms, ms * 1_000_000);
	}

	/** A column of logs, standing. */
	private Tree plant(TreeType type, int x, int size) {
		Map<BlockPos, String> blocks = IntStream.range(0, size).boxed().collect(Collectors.toMap(y -> new BlockPos(x, 70 + y, 0), y -> "log"));
		Tree tree = new Tree(type, blocks);
		trees.add(tree);
		world.addAll(blocks.keySet());
		return tree;
	}

	private void tick(long later) {
		ms += later;
		watcher.tick(new TreeWatcher.World() {
			@Override
			public boolean isLoaded(ChunkPos chunk) {
				return loaded;
			}

			@Override
			public boolean isTree(TreeType type, BlockPos pos) {
				return world.contains(pos);
			}
		}, trees, now());
		recorder.tick(now());
	}

	private void hit(Tree tree) {
		timers.onHit(tree.lowestBlock(), now());
		recorder.onHit(watcher.get(tree), tree.type(), tree.lowestBlock(), now());
	}

	private void chop(Tree tree) {
		hit(tree);
		fall(tree);
	}

	private void fall(Tree tree) {
		world.removeAll(tree.blocks().keySet());
		tick(50);
	}

	private void grow(Tree tree) {
		world.addAll(tree.blocks().keySet());
		tick(50);
	}

	/** What I would see from x, closest first. Ready trees are worth 38k. */
	private List<String> tags(double x, int most) {
		return timers.tags(watcher, new Vec3(x, 71, 0), most, now()).stream()
				.map(tag -> tag.tree().lowestBlock().getX() + " " + RegrowTags.text(tag, 38_000.0, false)).toList();
	}

	@Test
	void showsOnlyTheClosestOfTheWoodIChoppedLast() {
		Tree fig = plant(TreeType.HELIX, 0, 10);
		plant(TreeType.HELIX, 100, 10);
		plant(TreeType.HELIX, 50, 10);
		plant(TreeType.HELIX, 200, 10);
		Tree mangrove = plant(TreeType.MANGROVE, 5, 10);
		plant(TreeType.MANGROVE, 60, 10);
		tick(50);
		assertEquals(List.of(), tags(0, 5), "nothing chopped yet");

		chop(fig);
		assertEquals(List.of("0 gone 0s", "50 38.0k", "100 38.0k"), tags(0, 2), "the one I just felled takes no place");
		assertEquals(List.of("50 38.0k", "100 38.0k"), tags(60, 2), "I walked on, and it is further than two others");
		assertEquals(List.of("50 38.0k", "100 38.0k", "0 gone 0s"), tags(60, 3));

		chop(mangrove);
		assertEquals(List.of("5 gone 0s", "60 38.0k"), tags(0, 5));
		timers.onGift(TreeType.HELIX); // Felled with a throw, so there was no hit.
		assertEquals(3, tags(60, 3).size());
	}

	@Test
	void anotherPlayersTreeAlsoGetsATimerButDoesNotSwitchTheWood() {
		Tree mine = plant(TreeType.HELIX, 0, 10);
		Tree other = plant(TreeType.HELIX, 50, 10);
		Tree mangrove = plant(TreeType.MANGROVE, 60, 10);
		tick(50);
		chop(mine);
		fall(other);
		fall(mangrove);
		tick(7000);
		assertEquals(List.of("0 gone 7s", "50 gone 7s"), tags(0, 5));
	}

	@Test
	void learnsHowLongItTakes() {
		Tree fig = plant(TreeType.HELIX, 0, 100);
		Tree other = plant(TreeType.HELIX, 50, 100);
		tick(50);
		chop(fig);
		tick(29_950);
		assertEquals("0 gone 29s", tags(0, 5).getFirst());
		grow(fig);
		assertEquals(30_000, saved.getFirst().get("regrow_ms").getAsLong());
		assertEquals("0 38.0k", tags(0, 5).getFirst());

		fall(other);
		assertTrue(tags(0, 5).contains("50 ~30s"), tags(0, 5).toString());
		tick(21_050);
		assertTrue(tags(0, 5).contains("50 ~9.0s"), tags(0, 5).toString());
		tick(10_000);
		assertTrue(tags(0, 5).contains("50 any moment"), tags(0, 5).toString());
		grow(other); // 31.1 seconds
		for (int i = 0; i < 2; i++) {
			fall(fig);
			tick(29_950);
			grow(fig);
		}
		fall(fig);
		assertTrue(tags(0, 5).contains("0 30s"), "four that agree are enough: " + tags(0, 5));

		// After a restart it still knows.
		assertEquals(new RegrowTimes.Estimate(30_000, true), new RegrowTimes(saved, line -> { }).estimate(TreeType.HELIX, 100));
		assertNull(times.estimate(TreeType.MANGROVE, 100));
		assertFalse(times.estimate(TreeType.HELIX, 300).sure(), "another size may take longer");
	}

	@Test
	void timesThatDisagreeAreNotSure() {
		for (long time : new long[] {30_000, 40_000, 50_000, 60_000, 70_000}) times.add(TreeType.HELIX, 100, time, 0);
		times.add(TreeType.HELIX, 100, 100, 0); // A flicker.
		assertEquals(new RegrowTimes.Estimate(50_000, false), times.estimate(TreeType.HELIX, 100));
		assertEquals(5, saved.size());
	}

	@Test
	void growingBackInStepsIsOneMeasurement() {
		Tree fig = plant(TreeType.HELIX, 0, 10);
		tick(50);
		chop(fig);
		tick(19_950);
		List<BlockPos> blocks = List.copyOf(fig.blocks().keySet());
		world.addAll(blocks.subList(0, 6));
		tick(50);
		assertEquals("0 gone 20s", tags(0, 5).getFirst());
		world.addAll(blocks);
		tick(950);
		assertEquals(20_950, saved.getFirst().get("regrow_ms").getAsLong());
		assertEquals(1, saved.size());

		// One that never gets whole again, because the stored tree has a log too many.
		chop(fig);
		tick(20_000);
		world.addAll(blocks.subList(0, 8));
		tick(50);
		tick(3000);
		assertEquals("0 38.0k", tags(0, 5).getFirst());
		assertEquals(20_050, saved.getLast().get("regrow_ms").getAsLong(), "counted the wait as growing");
	}

	@Test
	void whatWeCannotSeeIsForgotten() {
		Tree fig = plant(TreeType.HELIX, 0, 10);
		Tree standing = plant(TreeType.HELIX, 50, 10);
		tick(50);
		chop(fig);
		loaded = false;
		tick(50);
		assertEquals(List.of(), tags(0, 5));
		loaded = true;
		tick(50);
		assertEquals(List.of("50 38.0k"), tags(0, 5), "it may have fallen again since");
		grow(fig);
		assertTrue(saved.isEmpty(), "measured without having seen it fall");

		// Once we know the time, a short look away is fine: it can't have come back yet.
		times.add(TreeType.HELIX, 10, 30_000, 0);
		fall(standing);
		loaded = false;
		tick(5000);
		loaded = true;
		tick(5000);
		assertEquals(List.of("0 38.0k", "50 ~20s"), tags(0, 5));

		// Another lobby has the same trees, but we know nothing about them.
		watcher.clear();
		timers.clear();
		tick(50);
		assertEquals(List.of("0 38.0k"), tags(0, 5), "a tree that is gone here has no known time");
	}

	@Test
	void fadesWhenSomeoneStartsChopping() {
		Tree fig = plant(TreeType.HELIX, 0, 100);
		Tree other = plant(TreeType.HELIX, 50, 100);
		tick(50);
		chop(other);
		assertEquals(1, timers.tags(watcher, Vec3.ZERO, 5, now()).stream().filter(tag -> tag.kind() == RegrowTimers.Kind.READY && tag.alpha() == 1).count());
		world.remove(fig.lowestBlock());
		tick(50);
		tick(250);
		assertEquals(0.5f, timers.tags(watcher, Vec3.ZERO, 5, now()).getFirst().alpha(), 0.01);
		tick(300);
		assertEquals(List.of("50 gone 0s"), tags(0, 5));
	}

	@Test
	void tagsSayWhichTreeUpClose() {
		RegrowTimers.Tag tag = new RegrowTimers.Tag(plant(TreeType.FIG, 0, 300), BlockPos.ZERO, RegrowTimers.Kind.READY, 0, true, 1);
		assertEquals("Big Fig 38.0k", RegrowTags.text(tag, 38_000.0, true));
		assertEquals("Ready", RegrowTags.text(tag, null, false));
		assertEquals("Mangrove", TreeType.MANGROVE.sizeName(300));
		assertEquals("Small Fig", TreeType.FIG.sizeName(104));
		assertEquals("Medium Fig", TreeType.FIG.sizeName(192));
	}

	// --- Recorder ---

	private List<JsonObject> recorded(String name) throws Exception {
		recorder.flush();
		return Files.exists(dir.resolve(name)) ? Files.readAllLines(dir.resolve(name)).stream().map(line -> JsonParser.parseString(line).getAsJsonObject()).toList() : List.of();
	}

	@Test
	void recordsTwoFastHitsApart() throws Exception {
		Tree fig = plant(TreeType.HELIX, 0, 10);
		Tree other = plant(TreeType.HELIX, 50, 10);
		world.remove(new BlockPos(0, 79, 0));
		tick(50);
		hit(fig);
		List<BlockPos> low = List.of(new BlockPos(0, 70, 0), new BlockPos(0, 71, 0));
		world.removeAll(low);
		tick(50);
		tick(50);
		hit(fig);
		SweepDetails sweep = new SweepDetails(now(), "Fig", 958.7, 9, 20, new ArrayList<>());
		recorder.onSweep(sweep);
		sweep.penalties().add(new SweepDetails.Penalty("Wrong Style", -50, 10, "Wrong Style: -50% Sweep 10 Logs Cut the trunk first!!"));
		world.remove(new BlockPos(0, 72, 0));
		tick(50);
		fall(other);
		fall(fig);
		grow(fig);

		List<JsonObject> lines = recorded("sweeps.jsonl");
		assertEquals(List.of("seen", "hit", "gone", "hit", "sweep", "gone", "penalty", "gone", "back"),
				lines.stream().map(line -> line.get("event").getAsString()).toList(), "a tree I didn't hit isn't recorded");
		assertEquals("[[0,79,0]]", lines.getFirst().get("missing").toString());
		assertEquals(9, lines.get(2).get("before").getAsInt());
		assertEquals(7, lines.get(2).get("left").getAsInt());
		assertEquals(100, lines.get(5).get("at_ms").getAsLong() - lines.get(2).get("at_ms").getAsLong());
		assertEquals(0, lines.get(7).get("left").getAsInt());
		assertEquals(10, lines.get(8).get("left").getAsInt());
	}

	@Test
	void theFileNeverGetsTooBig() throws Exception {
		Tree fig = plant(TreeType.HELIX, 0, 10);
		tick(50);
		for (int i = 0; i < 500; i++) {
			hit(fig);
			tick(5000);
		}
		assertTrue(recorded("sweeps.old.jsonl").size() > 10);
		assertTrue(Files.size(dir.resolve("sweeps.jsonl")) + Files.size(dir.resolve("sweeps.old.jsonl")) <= 20_000);
		recorded("sweeps.jsonl"); // Every line is still whole.
	}

	@Test
	void recordsNothingWhenOff() throws Exception {
		recording = false;
		Tree fig = plant(TreeType.HELIX, 0, 10);
		tick(50);
		chop(fig);
		assertEquals(List.of(), recorded("sweeps.jsonl"));
	}

	@Test
	void figsHaveACountdownBeforeIEverSawOneComeBack() {
		RegrowTimes fresh = new RegrowTimes(List.of(), saved::add);
		assertEquals(new RegrowTimes.Estimate(39_500, false), fresh.estimate(TreeType.FIG, 20));
		assertEquals(new RegrowTimes.Estimate(39_500, false), fresh.estimate(TreeType.FIG, 105));
		assertEquals(new RegrowTimes.Estimate(47_500, false), fresh.estimate(TreeType.FIG, 253));
		assertEquals(new RegrowTimes.Estimate(49_500, false), fresh.estimate(TreeType.FIG, 400));
		assertEquals(null, fresh.estimate(TreeType.MANGROVE, 100));
		fresh.add(TreeType.FIG, 100, 44_000, ms);
		assertEquals(44_000, fresh.estimate(TreeType.FIG, 105).ms(), "my own time counts more");
		assertEquals(49_500, fresh.estimate(TreeType.FIG, 310).ms(), "but not for another size");
	}
}
