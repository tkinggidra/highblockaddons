package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import ollie.highblock.core.Moment;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The live pace, the dye meter, the recap and the best next tree. */
class PaceTest {
	@TempDir
	Path dir;

	@BeforeAll
	static void startMinecraftRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static Moment at(long seconds) {
		return new Moment(1_000_000 + seconds * 1000, seconds * 1_000_000_000);
	}

	/** One tree every 20 seconds, from second to second. */
	private static void chop(LivePace pace, int from, int to, double coins) {
		for (int second = from; second < to; second += 20) {
			pace.onHit(at(second));
			pace.onHit(at(second + 10));
			pace.onTree(coins, at(second + 10));
		}
	}

	@Test
	void paceIsAboutTheLastFiveMinutesOfChopping() {
		LivePace pace = new LivePace(dir.resolve("pace.json"), () -> 30_000);
		assertNull(pace.now(at(0)));
		chop(pace, 0, 40, 50_000);
		assertNull(pace.now(at(40)), "too early to say");
		chop(pace, 40, 600, 50_000);
		assertEquals(3, pace.now(at(600)).treesPerMinute(), 0.21);
		assertEquals(9_000_000, pace.now(at(600)).coinsPerHour(), 610_000);
		assertFalse(pace.isPaused(at(600)));

		// A long break counts for no more than the pause setting.
		assertTrue(pace.isPaused(at(5000)));
		double after = pace.now(at(5000)).treesPerMinute();
		assertEquals(after, pace.now(at(9000)).treesPerMinute());
		assertTrue(after > 2.4, "fell to " + after);

		chop(pace, 9000, 9300, 10_000);
		assertTrue(pace.now(at(9300)).coinsPerHour() < 3_000_000);
		assertTrue(pace.best().coinsPerHour() > 8_000_000);
		assertEquals(pace.best(), new LivePace(dir.resolve("pace.json"), () -> 30_000).best(), "forgot it after a restart");
	}

	@Test
	void aShortBurstIsNoBest() throws Exception {
		LivePace pace = new LivePace(dir.resolve("pace.json"), () -> 30_000);
		chop(pace, 0, 240, 1_000_000);
		assertNull(pace.best());
		Files.writeString(dir.resolve("broken.json"), "{ nope");
		assertNull(new LivePace(dir.resolve("broken.json"), () -> 30_000).best());
	}

	@Test
	void dyeMeterAddsUpEachWood() {
		DyeMeter meter = new DyeMeter();
		assertEquals(0, meter.chanceSoFar());
		meter.add(TreeType.FIG, 23_544);
		meter.add(TreeType.HELIX, 1_916);
		assertEquals(25_460, meter.trees());
		assertEquals(1 - Math.pow(1 - 1e-6, 23_544) * Math.pow(1 - 1e-5, 1_916), meter.chanceSoFar(), 1e-12);
		assertEquals("~4.2%", DyeMeter.text(meter.chanceSoFar()));
		assertEquals("~0.05%", DyeMeter.text(0.0005));
		assertEquals("<0.01%", DyeMeter.text(0.000001));
		meter.found();
		assertEquals(0, meter.trees());
	}

	@Test
	void recapComesOnceWhenILeave() {
		List<String> chat = new ArrayList<>();
		SessionRecap recap = new SessionRecap(message -> chat.add(message.getString()), (trees, ms, between, coins, drops) -> { }, () -> 30_000);
		for (int i = 0; i < 6; i++) {
			recap.onHit(at(i * 20));
			recap.onTree(50_000, 5_000, i == 2 || i == 4 ? List.of("Signal Enhancer") : List.of(), at(i * 20));
		}
		recap.tick(true, true, true, true, at(100));
		recap.tick(true, false, true, true, at(101)); // Another lobby: the island isn't known for a moment.
		recap.tick(true, false, true, true, at(105));
		recap.tick(true, true, true, true, at(106));
		recap.tick(true, false, true, true, at(107));
		recap.tick(true, false, true, true, at(114));
		recap.tick(false, false, true, true, at(120)); // On a loading screen there is no chat.
		assertEquals(List.of(), chat);
		recap.tick(true, false, true, true, at(121));
		recap.tick(true, false, true, true, at(130));
		assertEquals(List.of("» Foraging done: 6 trees in 01:40, 300.0k (3.6 TPM, 10.8M/h), 30% between trees", "   Rare drops: Signal Enhancer x2"), chat);
		recap.tick(true, false, true, true, at(200));
		assertEquals(2, chat.size());

		recap.onTree(1, 0, List.of(), at(300)); // One tree isn't a visit worth telling about.
		recap.tick(true, false, true, true, at(310));
		recap.tick(true, false, true, true, at(320));
		for (int i = 0; i < 5; i++) recap.onTree(1, 0, List.of(), at(400));
		recap.tick(true, false, false, true, at(410));
		recap.tick(true, false, false, true, at(420));
		assertEquals(2, chat.size(), "turned off");
	}

	private static RegrowTimers.Tag tag(int x, int size, RegrowTimers.Kind kind, long ms) {
		Map<BlockPos, String> blocks = IntStream.range(0, size).boxed().collect(Collectors.toMap(y -> new BlockPos(x, y, 0), y -> "log"));
		Tree tree = new Tree(TreeType.FIG, blocks);
		return new RegrowTimers.Tag(tree, tree.lowestBlock(), kind, ms, true, 1);
	}

	@Test
	void nextTreeIsTheOneThatGivesTheMostPerSecond() {
		BestNextTree next = new BestNextTree(tree -> tree.blocks().size(), tree -> 1000 + 21 * tree.blocks().size());
		RegrowTimers.Tag small = tag(5, 100, RegrowTimers.Kind.READY, 0);
		RegrowTimers.Tag big = tag(40, 300, RegrowTimers.Kind.READY, 0);
		RegrowTimers.Tag far = tag(400, 300, RegrowTimers.Kind.READY, 0);
		RegrowTimers.Tag unknown = tag(3, 300, RegrowTimers.Kind.GONE, 5000);
		assertSame(big, next.choose(List.of(small, far, unknown, big), Vec3.ZERO));
		assertSame(small, next.choose(List.of(small, far, unknown), Vec3.ZERO));
		assertNull(next.choose(List.of(unknown), Vec3.ZERO));

		// Back in one second is as good as ready: I need longer to get there. A minute is too long.
		RegrowTimers.Tag soon = tag(20, 300, RegrowTimers.Kind.GROWING, 1000);
		assertSame(soon, next.choose(List.of(small, soon), Vec3.ZERO));
		assertSame(small, next.choose(List.of(small, tag(20, 300, RegrowTimers.Kind.GROWING, 60_000)), Vec3.ZERO));
	}

	@Test
	void nextTreeDoesNotJumpBackAndForth() {
		BestNextTree next = new BestNextTree(tree -> 1, tree -> 3000);
		RegrowTimers.Tag left = tag(-20, 100, RegrowTimers.Kind.READY, 0);
		RegrowTimers.Tag right = tag(20, 100, RegrowTimers.Kind.READY, 0);
		assertSame(left, next.choose(List.of(left, right), new Vec3(-1, 0, 0)));
		assertSame(left, next.choose(List.of(left, right), new Vec3(2, 0, 0)));
		assertSame(right, next.choose(List.of(left, right), new Vec3(15, 0, 0)));
	}
}
