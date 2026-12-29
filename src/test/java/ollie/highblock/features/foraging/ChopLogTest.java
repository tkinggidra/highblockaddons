package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import ollie.highblock.core.ChatText;
import ollie.highblock.core.Island;
import ollie.highblock.core.JsonLines;
import ollie.highblock.core.Moment;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChopLogTest {
	private static final String BAR = "▬".repeat(64);
	private static final BlockPos A = new BlockPos(-700, 70, 10);
	private static final BlockPos B = A.above();
	private static final BlockPos FAR = A.offset(50, 0, 0);

	@TempDir
	Path dir;

	@BeforeAll
	static void startMinecraftRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** A made-up time, in ms after some fixed start. */
	private static Moment at(long ms) {
		return new Moment(1_000_000 + ms, ms * 1_000_000);
	}

	private static List<TreeGift> read(GiftParser parser, List<String> hover, String... lines) {
		return List.of(lines).stream()
				.map(line -> parser.accept(line, line.contains("rewards gained") ? hover : List.of(), at(0)))
				.flatMap(Optional::stream)
				.toList();
	}

	// --- Reading gifts ---

	@Test
	void readsAWholeGift() {
		List<String> hover = List.of("Forest Essence x6", "Foraging Experience x300", "Foraging Experience x1,000",
				"Tender Wood x0-2", "Signal Enhancer (0.4%)");
		List<TreeGift> gifts = read(new GiftParser(), hover, BAR, "                 TREE GIFT",
				"      You helped cut 48.1% of the Fig Tree.", "        +5 rewards gained! (hover)", "",
				"   BONUS GIFT", "  Stretching Sticks (20%)", "  Enchanted Book (First Impression I) (0.4%)", BAR);

		assertEquals(1, gifts.size());
		TreeGift gift = gifts.getFirst();
		assertEquals("Fig", gift.treeName());
		assertEquals(48.1, gift.cutPercent());
		assertEquals(5, gift.rewardCount());
		assertEquals(List.of(
				new TreeGift.Reward("Forest Essence", "6", null),
				new TreeGift.Reward("Foraging Experience", "300", null),
				new TreeGift.Reward("Foraging Experience", "1,000", null),
				new TreeGift.Reward("Tender Wood", "0-2", null),
				new TreeGift.Reward("Signal Enhancer", null, 0.4)), gift.rewards());
		assertEquals(List.of(
				new TreeGift.Reward("Stretching Sticks", null, 20.0),
				new TreeGift.Reward("Enchanted Book (First Impression I)", null, 0.4)), gift.bonusDrops());
		assertEquals(hover, gift.rawHover());
		assertEquals("TREE GIFT", gift.rawLines().getFirst());
		assertEquals(6, gift.rawLines().size());
	}

	@Test
	void readsAGiftWithNoRewards() {
		TreeGift gift = read(new GiftParser(), List.of(), BAR, "TREE GIFT",
				"You helped cut 100% of the Mangrove Tree.", "+0 rewards gained!", BAR).getFirst();
		assertEquals("Mangrove", gift.treeName());
		assertEquals(100, gift.cutPercent());
		assertEquals(0, gift.rewardCount());
		assertTrue(gift.rewards().isEmpty());
		assertTrue(gift.bonusDrops().isEmpty());
	}

	@Test
	void ignoresOtherMessagesThatUseTheBar() {
		GiftParser parser = new GiftParser();
		assertTrue(read(parser, List.of(), BAR, "  SOMETHING ELSE", "  You helped cut 5% of the Fig Tree.", BAR).isEmpty());
		assertEquals(1, read(parser, List.of(), BAR, "TREE GIFT", "You helped cut 5% of the Fig Tree.", BAR).size());
	}

	@Test
	void unclosedGiftIsKeptButSwallowsNothing() {
		GiftParser parser = new GiftParser();
		assertTrue(read(parser, List.of(), BAR, "  TREE GIFT", "  You helped cut 12% of the Helix Tree.").isEmpty());
		assertTrue(parser.accept("[MVP+] Someone: hi", List.of(), at(100)).isEmpty());
		assertTrue(parser.expire(at(500)).isEmpty());

		TreeGift gift = parser.expire(at(5000)).orElseThrow();
		assertEquals(12, gift.cutPercent());
		assertEquals(List.of("TREE GIFT", "You helped cut 12% of the Helix Tree."), gift.rawLines());

		// It is over now: later lines are not part of any gift, and the next gift is read normally.
		assertTrue(parser.accept("  A centred line", List.of(), at(5001)).isEmpty());
		assertTrue(parser.expire(at(20_000)).isEmpty());
		assertEquals(99.0, read(parser, List.of(), BAR, "TREE GIFT", "You helped cut 99% of the Fig Tree.", BAR)
				.getFirst().cutPercent());
	}

	@Test
	void nextGiftEndsAnUnclosedOne() {
		List<TreeGift> gifts = read(new GiftParser(), List.of(), "TREE GIFT", "You helped cut 1% of the Fig Tree.",
				"TREE GIFT", "You helped cut 2% of the Fig Tree.", BAR);
		assertEquals(List.of(1.0, 2.0), gifts.stream().map(TreeGift::cutPercent).toList());
	}

	@Test
	void findsThePopupOnAChildAndRemovesColours() {
		Component popup = Component.literal("§aForest Essence §8x6\n\n§bTender Wood §8x0-2");
		Component message = Component.literal("   ").append(Component.literal("§a+2 rewards ").append(
				Component.literal("gained! (hover)").withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(popup)))));
		assertEquals("   +2 rewards gained! (hover)", ChatText.plain(message));
		assertEquals(List.of("Forest Essence x6", "Tender Wood x0-2"), ChatText.hoverLines(message));
	}

	@Test
	void countsEachBonusDropOnceAndNoMobs() {
		// Copied from a real gift.
		TreeGift gift = read(new GiftParser(), List.of(), BAR, "      TREE GIFT", "   You helped cut 100% of the Fig Tree.",
				"   +4 rewards gained! (hover)", "    BONUS GIFT", "   Stretching Sticks (10%)", "   Tree the Fish (0.05%)",
				"   A Phanpyre fell from the Tree!", " - Stretching Sticks", " - Tree the Fish", " - A wild Phanpyre appeared!", BAR).getFirst();
		assertEquals(List.of(new TreeGift.Reward("Stretching Sticks", null, 10.0), new TreeGift.Reward("Tree the Fish", null, 0.05)),
				gift.bonusDrops());
		assertEquals(10, gift.rawLines().size());

		TreeGift onlyMob = read(new GiftParser(), List.of(), BAR, "      TREE GIFT", "   You helped cut 100% of the Fig Tree.",
				"   A Dreadwing fell from the Tree!", " - A wild Dreadwing appeared!", BAR).getFirst();
		assertTrue(onlyMob.bonusDrops().isEmpty());
	}

	// --- Karma ---

	@Test
	void karmaBelongsToItsGift() {
		Karma karma = new Karma();
		assertFalse(karma.claimForNext(at(0)));
		karma.accept("KARMA! Your Tree Gift contained double loot!", at(1000));
		// Gift A ended in the same moment, but another one may follow, so A has to wait.
		assertFalse(karma.claimForPrevious(at(990), at(1000)));
		assertTrue(karma.claimForNext(at(1005)));
		assertFalse(karma.claimForNext(at(1010)), "one message, one gift");
		assertFalse(karma.claimForPrevious(at(990), at(1400)));

		karma = new Karma();
		karma.accept(" KARMA! Your Tree Gift contained doubled loot!", at(1000));
		assertTrue(karma.claimForPrevious(at(950), at(1250)));

		karma = new Karma();
		karma.accept("[MVP+] Someone: KARMA! Your Tree Gift contained double loot!", at(1000));
		assertFalse(karma.claimForNext(at(1001)));
		karma.accept("KARMA! Your Tree Gift contained double loot!", at(1000));
		assertFalse(karma.claimForNext(at(3000)));
		assertFalse(karma.claimForPrevious(at(0), at(1300)));
	}

	// --- Reading sweep details ---

	@Test
	void onlySweepLinesCanBeHidden() {
		for (String line : List.of("Sweep Details: 947.69∮ Sweep", "  Fig Tree Toughness: 0 20 Logs", "  Fig Tree Toughness: 3.5 18.13 Logs",
				"  Axe throw: -50% Sweep 20 Logs", "  Wrong Style: -50% Sweep 10 Logs Cut the trunk first!!")) {
			assertTrue(SweepParser.isSweepMessage(line), line);
		}
		assertTrue(SweepParser.isSweepMessage("Sweep Details: 1∮ Sweep\n  Fig Tree Toughness: 3 20 Logs"));
		for (String line : List.of("", " ", "Someone: Sweep Details: 947.69∮ Sweep", "Someone: Fig Tree Toughness: 0 20 Logs",
				"Someone: -50% Sweep 20 Logs", "Sweep: 947.69 -> 20.0 logs", "Sweep Details: 1∮ Sweep\nsomething else", "TREE GIFT")) {
			assertFalse(SweepParser.isSweepMessage(line), line);
		}
	}


	@Test
	void readsSweepDetailsWithPenalties() {
		SweepParser parser = new SweepParser();
		assertTrue(parser.accept("Sweep Details: 1,442.76∮ Sweep", at(0)).isEmpty());
		SweepDetails details = parser.accept("  Fig Tree Toughness: 3.5 18.13 Logs", at(0)).orElseThrow();
		assertFalse(details.isAxeThrow());
		parser.accept("  Axe throw: -50% Sweep 9.02 Logs", at(0));
		parser.accept("  Wrong Style: -50% Sweep 4.51 Logs Cut the trunk first!!", at(0));

		assertEquals("Fig", details.treeName());
		assertEquals(1442.76, details.sweep());
		assertEquals(3.5, details.toughness());
		assertEquals(18.13, details.logs());
		assertTrue(details.isAxeThrow());
		assertEquals(new SweepDetails.Penalty("Wrong Style", -50, 4.51, "Wrong Style: -50% Sweep 4.51 Logs Cut the trunk first!!"),
				details.penalties().get(1));
	}

	// --- Finding the tree ---

	private static HitTree hitTree(TreeType type, BlockPos pos, long firstHitMs) {
		return new HitTree(type, pos, at(firstHitMs), Set.of(pos, pos.above()), Set.of(pos, pos.above()));
	}

	/** Lets the last block of a tree vanish. */
	private static HitTree gone(HitTree tree, long ms) {
		tree.update(0, at(ms));
		return tree;
	}

	@Test
	void onlyTreeOfTheTypeIsCertainOnceItIsGone() {
		HitTree fig = hitTree(TreeType.FIG, A, 0);
		List<HitTree> trees = List.of(fig, gone(hitTree(TreeType.MANGROVE, FAR, 50), 100));
		GiftMatcher.Match standing = GiftMatcher.match(TreeType.FIG, at(100), 100.0, trees);
		assertSame(fig, standing.tree());
		assertNotNull(standing.problem());

		gone(fig, 100);
		assertEquals(new GiftMatcher.Match(fig, null), GiftMatcher.match(TreeType.FIG, at(100), 100.0, trees));
	}

	@Test
	void prefersTheTreeThatIsGoneOverTheLatest() {
		HitTree gone = gone(hitTree(TreeType.FIG, A, 0), 100);
		HitTree latest = hitTree(TreeType.FIG, FAR, 50);
		latest.update(1, at(100)); // Mostly gone, but not completely.
		assertEquals(new GiftMatcher.Match(gone, null), GiftMatcher.match(TreeType.FIG, at(100), 100.0, List.of(gone, latest)));

		HitTree first = hitTree(TreeType.FIG, A, 0);
		latest = hitTree(TreeType.FIG, FAR, 50);
		GiftMatcher.Match match = GiftMatcher.match(TreeType.FIG, at(100), 100.0, List.of(first, latest));
		assertSame(latest, match.tree());
		assertNotNull(match.problem());
	}

	@Test
	void overlappingTreesEachGetTheirOwnGiftInEitherOrder() {
		for (boolean firstTreeFinishesFirst : List.of(true, false)) {
			HitTree a = hitTree(TreeType.FIG, A, 0);
			a.hitAgain(at(1000), 1);
			a.hitOtherTree();
			HitTree b = hitTree(TreeType.FIG, FAR, 1500);
			b.hitAgain(at(5500), 1);
			gone(a, firstTreeFinishesFirst ? 3000 : 7000);
			gone(b, firstTreeFinishesFirst ? 7000 : 3000);

			// One gift arrives just before its tree is gone, the other just after.
			HitTree early = firstTreeFinishesFirst ? a : b;
			HitTree late = firstTreeFinishesFirst ? b : a;
			assertEquals(new GiftMatcher.Match(early, null), GiftMatcher.match(TreeType.FIG, at(2950), 100.0, List.of(a, b)));
			assertEquals(new GiftMatcher.Match(late, null), GiftMatcher.match(TreeType.FIG, at(7100), 100.0, List.of(a, b)));

			JsonObject line = ChopLine.build(Island.MOONGLADE_MARSH, gift(7100), at(2950), new GiftMatcher.Match(late, null),
					null, List.of(), false, 0);
			assertEquals(7100 - late.firstHit().msSince(at(0)), line.get("chop_ms").getAsLong());
			assertEquals(late == a ? 1000 : 4000, line.get("hands_on_ms").getAsLong());
			assertEquals(1, line.get("standing_at_last_hit").getAsInt());
			assertEquals(-100, line.get("gone_ms_after_gift").getAsLong());
			assertFalse(line.get("interrupted").getAsBoolean());
		}
	}

	@Test
	void treesThatVanishTogetherAreUncertain() {
		HitTree a = gone(hitTree(TreeType.FIG, A, 0), 1000);
		HitTree b = gone(hitTree(TreeType.FIG, FAR, 50), 1050);
		assertNotNull(GiftMatcher.match(TreeType.FIG, at(1000), 100.0, List.of(a, b)).problem());
		// The one that is left after an unsure gift isn't certain either.
		b.markMaybeFinished();
		assertNotNull(GiftMatcher.match(TreeType.FIG, at(1050), 100.0, List.of(b)).problem());
	}

	@Test
	void aTreeThatVanishedLongAgoIsUncertain() {
		HitTree tree = gone(hitTree(TreeType.FIG, A, 0), 1000);
		assertNotNull(GiftMatcher.match(TreeType.FIG, at(9000), 100.0, List.of(tree)).problem());
	}

	/** A tree of this many blocks, stacked up. */
	private static HitTree bigTree(BlockPos pos, int size, long firstHitMs) {
		Set<BlockPos> blocks = new HashSet<>();
		for (int i = 0; i < size; i++) blocks.add(pos.above(i));
		return new HitTree(TreeType.FIG, pos, at(firstHitMs), blocks, blocks);
	}

	@Test
	void unfinishedTreeGetsItsGiftAMinuteLater() {
		// The leftover blocks may still stand, vanish with the gift, or have vanished a bit after it.
		for (Integer vanishesAt : Arrays.asList(null, 62_000, 62_300)) {
			HitTree left = bigTree(A, 100, 0);
			left.update(65, at(1900));
			left.hitAgain(at(2000), 65);
			left.update(60, at(2100));
			left.hitOtherTree();

			// Meanwhile another tree is done just before that gift, and I'm busy with the next.
			HitTree done = bigTree(FAR, 100, 57_000);
			done.update(3, at(61_300));
			done.update(0, at(61_400));
			HitTree busy = bigTree(FAR.offset(20, 0, 0), 100, 61_600);
			busy.update(90, at(61_900));
			List<HitTree> trees = List.of(left, done, busy);

			assertEquals(new GiftMatcher.Match(done, null), GiftMatcher.match(TreeType.FIG, at(61_350), 100.0, trees));
			if (vanishesAt != null) left.update(0, at(vanishesAt));
			GiftMatcher.Match match = GiftMatcher.match(TreeType.FIG, at(62_000), 41.3, List.of(left, busy));
			assertEquals(new GiftMatcher.Match(left, null), match);
			// Even if the finished tree's own gift hasn't been handled yet.
			assertSame(left, GiftMatcher.match(TreeType.FIG, at(62_000), 41.3, trees).tree());

			JsonObject line = ChopLine.build(Island.MOONGLADE_MARSH, gift(62_000), null, match, null, List.of(), false, left.left());
			assertEquals(60_000, line.get("last_hit_to_gift_ms").getAsLong());
			assertEquals(2000, line.get("hands_on_ms").getAsLong());
			assertEquals(65, line.get("standing_at_last_hit").getAsInt());
			assertFalse(line.get("interrupted").getAsBoolean());
		}
	}

	@Test
	void unfinishedTreeDoesNotStealAGift() {
		HitTree old = bigTree(A, 100, 0);
		old.update(60, at(2000));
		HitTree done = gone(bigTree(FAR, 100, 50_000), 54_000);
		assertEquals(new GiftMatcher.Match(done, null), GiftMatcher.match(TreeType.FIG, at(54_000), 100.0, List.of(old, done)));
		// Others helped, so the percentage fits neither tree.
		assertEquals(new GiftMatcher.Match(done, null), GiftMatcher.match(TreeType.FIG, at(54_000), 80.0, List.of(old, done)));
	}

	@Test
	void twoUnfinishedTreesThatBothFitAreUncertain() {
		HitTree a = bigTree(A, 100, 0);
		HitTree b = bigTree(FAR, 100, 3000);
		a.update(60, at(1000));
		b.update(55, at(4000));
		assertNotNull(GiftMatcher.match(TreeType.FIG, at(60_000), 42.0, List.of(a, b)).problem());
		assertNotNull(GiftMatcher.match(TreeType.FIG, at(60_000), 90.0, List.of(a, b)).problem());
	}

	@Test
	void regrownTreeIsOverEvenWithoutAGift() {
		HitTree halfCut = bigTree(A, 100, 0);
		halfCut.update(60, at(1000));
		assertFalse(halfCut.isOver());
		halfCut.update(80, at(100_000)); // Growing back in steps.
		halfCut.update(100, at(101_000));
		assertTrue(halfCut.isOver());

		HitTree gone = gone(bigTree(A, 100, 0), 1000);
		assertTrue(gone.isOver());

		// The server putting back one block is not growing back.
		HitTree putBack = bigTree(A, 100, 0);
		putBack.update(99, at(1000));
		putBack.update(100, at(1100));
		assertFalse(putBack.isOver());
	}

	@Test
	void onlyComingBackCountsAsInterrupted() {
		HitTree tree = hitTree(TreeType.FIG, A, 0);
		tree.hitAgain(at(100), 2);
		tree.hitOtherTree();
		assertFalse(tree.interrupted());
		tree.hitAgain(at(5000), 1);
		assertTrue(tree.interrupted());
	}

	@Test
	void losingBlocksKeepsATreeAlive() {
		HitTree tree = hitTree(TreeType.FIG, A, 0);
		tree.update(1, at(3000));
		assertEquals(at(3000), tree.lastChange());
		tree.update(1, at(4000));
		assertEquals(at(3000), tree.lastChange());
		assertEquals(at(0), tree.lastHit());
		// Growing back doesn't undo "gone".
		tree.update(0, at(5000));
		tree.update(2, at(6000));
		assertEquals(at(5000), tree.goneAt());
	}

	@Test
	void treesHitAfterTheGiftAndUnknownTypesDoNotMatch() {
		List<HitTree> trees = List.of(hitTree(TreeType.FIG, A, 200));
		assertNull(GiftMatcher.match(TreeType.FIG, at(100), 100.0, trees).tree());
		assertNull(GiftMatcher.match(null, at(300), 100.0, trees).tree());
	}

	// --- Building and saving lines ---

	private static TreeGift gift(long ms) {
		return new TreeGift(at(ms), "Fig", 48.1, 2, List.of(new TreeGift.Reward("Foraging Experience", "1,000", null),
				new TreeGift.Reward("Tender Wood", "0-2", null)), List.of(), List.of("TREE GIFT"), List.of());
	}

	private static SweepDetails sweep(long ms, SweepDetails.Penalty... penalties) {
		return new SweepDetails(at(ms), "Fig", 400, 3.5, 18, List.of(penalties));
	}

	@Test
	void lineHasTheRightTimes() {
		HitTree tree = hitTree(TreeType.FIG, B, 2000);
		tree.addSweep(sweep(2100));
		tree.hitAgain(at(3000), 2);
		Tree stored = new Tree(TreeType.FIG, Map.of(A, "stripped_spruce_wood", B, "stripped_spruce_wood", B.above(), "stripped_spruce_wood"));
		JsonObject line = ChopLine.build(Island.MOONGLADE_MARSH, gift(6200), at(500), new GiftMatcher.Match(tree, null), stored, List.of(), false, 0);

		assertEquals(4200, line.get("chop_ms").getAsLong());
		assertEquals(1500, line.get("travel_ms").getAsLong());
		assertEquals(1_002_000, line.get("first_hit_ms").getAsLong());
		assertEquals(1_006_200, line.get("gift_ms").getAsLong());
		assertEquals(2, line.get("attacks").getAsInt());
		assertEquals(3, line.get("tree_size").getAsInt());
		assertEquals(2, line.get("standing_at_first_hit").getAsInt());
		assertEquals("[-700,70,10]", line.get("tree").toString());
		assertEquals("[-700,71,10]", line.get("first_hit_block").toString());
		assertEquals(100, line.getAsJsonArray("sweeps").get(0).getAsJsonObject().get("ms_since_first_hit").getAsLong());
		assertEquals("{\"name\":\"Foraging Experience\",\"amount\":1000}", line.getAsJsonArray("rewards").get(0).toString());
		assertEquals("{\"name\":\"Tender Wood\",\"amount\":\"0-2\"}", line.getAsJsonArray("rewards").get(1).toString());
		assertTrue(line.get("match_certain").getAsBoolean());

		line = ChopLine.build(Island.MOONGLADE_MARSH, gift(100), null,
				new GiftMatcher.Match(hitTree(TreeType.FIG, A, 0), null), null, List.of(), false, 0);
		assertTrue(line.get("travel_ms").isJsonNull());
		assertEquals(100, line.get("chop_ms").getAsLong());
	}

	@Test
	void axeThrownBeforeTheFirstHitMeansNoTimes() {
		SweepDetails thrown = sweep(0, new SweepDetails.Penalty("Axe throw", -50, 9, "Axe throw: -50% Sweep 9 Logs"));
		JsonObject line = ChopLine.build(Island.MOONGLADE_MARSH, gift(5000), at(-100),
				new GiftMatcher.Match(hitTree(TreeType.FIG, A, 1000), null), null, List.of(thrown), false, 0);
		assertFalse(line.get("start_known").getAsBoolean());
		assertTrue(line.get("chop_ms").isJsonNull());
		assertTrue(line.get("travel_ms").isJsonNull());
		assertEquals(-1000, line.getAsJsonArray("sweeps").get(0).getAsJsonObject().get("ms_since_first_hit").getAsLong());
	}

	@Test
	void giftWithoutATreeStillMakesALine() {
		JsonObject line = ChopLine.build(Island.MOONGLADE_MARSH, gift(100), null,
				new GiftMatcher.Match(null, "no tree"), null, List.of(sweep(50)), false, 0);
		assertEquals("fig", line.get("tree_type").getAsString());
		assertFalse(line.get("match_certain").getAsBoolean());
		assertEquals("no tree", line.get("match_problem").getAsString());
		assertEquals(1, line.getAsJsonArray("sweeps").size());
	}

	@Test
	void appendsWholeLinesEvenAfterAHalfWrittenOne() throws Exception {
		Path file = dir.resolve("foraging/chops.jsonl");
		JsonLines log = new JsonLines(file);
		JsonObject line = new JsonObject();
		line.addProperty("n", 1);
		assertTrue(log.append(line));
		assertTrue(log.append(line));
		assertEquals("{\"n\":1}\n{\"n\":1}\n", Files.readString(file));

		Files.writeString(file, "{\"n\":1}\n{\"n");
		assertTrue(log.append(line));
		assertEquals("{\"n\":1}\n{\"n\n{\"n\":1}\n", Files.readString(file));
		assertEquals(line, JsonParser.parseString(Files.readAllLines(file).getLast()));
	}

	@Test
	void failedWriteDoesNotThrow() {
		// The "file" is a folder, so writing to it fails.
		assertFalse(new JsonLines(dir).append(new JsonObject()));
	}

	// --- Colours ---

	@Test
	void figsAreColouredBySizeAndOtherTreesAreNot() {
		TreeColor small = TreeColor.SMALL_FIG;
		TreeColor medium = TreeColor.MEDIUM_FIG;
		TreeColor big = TreeColor.BIG_FIG;
		Map.of(98, small, 149, small, 150, medium, 202, medium, 249, medium, 250, big, 357, big)
				.forEach((blocks, color) -> assertEquals(color, TreeType.FIG.color(blocks), blocks + " blocks"));
		assertEquals(TreeColor.MANGROVE, TreeType.MANGROVE.color(10));
		assertEquals(TreeColor.MANGROVE, TreeType.MANGROVE.color(300));
		assertEquals(TreeColor.HELIX, TreeType.HELIX.color(300));
	}
}
