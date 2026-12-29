package ollie.highblock.features.foraging;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonObject;

import ollie.highblock.core.ChatText;
import ollie.highblock.core.Island;
import ollie.highblock.core.IslandDetector;
import ollie.highblock.core.JsonLines;
import ollie.highblock.core.Moment;
import ollie.highblock.core.ProfileDetector;
import ollie.highblock.core.TabList;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

/**
 * Writes one line to chops.jsonl per felled tree:
 * 1. My first hit on a tree starts its clock.
 * 2. We watch the tree until its last block is gone, also when I'm already hitting the next one.
 * 3. The Tree Gift message stops the clock. We find the tree that just vanished and save the line.
 * ChopTracker can't do this, because it is done with a tree as soon as one block breaks.
 */
public class GiftTracker {
	/** A tree I left unfinished can still give its gift much later, so this is only a safety limit. */
	private static final long FORGET_TREE_MS = 10 * 60 * 1000;
	private static final long FORGET_SWEEP_MS = 2 * 60 * 1000;
	/**
	 * Wait this long after a gift before saving. The gift can arrive just before the blocks disappear, and we
	 * need those to see which tree fell. The clock already stopped when the gift arrived.
	 */
	private static final long SETTLE_MS = 500;

	/** Without a gift nobody tells us who felled the tree, so it only counts as mine this soon after my last hit. */
	private static final long MINE_MS = 5_000;

	private static final Pattern TIMBER = Pattern.compile("TIMBER! You felled the entire (.+) Tree!");

	/** A gift that is waiting to be saved. */
	private record WaitingGift(TreeGift gift, Island island, Moment previousGift, boolean karma) {
	}

	private final IslandDetector islands;
	private final ProfileDetector profiles;
	private final TreeStore store;
	private final JsonLines log;
	private final Tracker tracker;
	private final BooleanSupplier saySaved;
	private final BiConsumer<TreeGift, JsonObject> onSaved;

	/** The world everything below belongs to. */
	private Level level;
	private GiftParser gifts = new GiftParser();
	private SweepParser sweeps = new SweepParser();
	private Karma karma = new Karma();
	private final List<HitTree> hitTrees = new ArrayList<>();
	/** Sweep messages about a tree I haven't hit yet: thrown axes, since the game doesn't report those as hits. */
	private final List<SweepDetails> looseSweeps = new ArrayList<>();
	private final Deque<WaitingGift> waiting = new ArrayDeque<>();
	private Moment previousGift;

	/**
	 * @param saySaved whether to show a message for each saved tree
	 * @param onSaved  gets each gift with its line, once it is counted
	 */
	public GiftTracker(IslandDetector islands, ProfileDetector profiles, TreeStore store, JsonLines log, Tracker tracker,
			BooleanSupplier saySaved, BiConsumer<TreeGift, JsonObject> onSaved) {
		this.islands = islands;
		this.profiles = profiles;
		this.store = store;
		this.log = log;
		this.tracker = tracker;
		this.saySaved = saySaved;
		this.onSaved = onSaved;
	}

	public void onHit(Level hitLevel, BlockPos pos) {
		startOverInNewWorld(hitLevel);
		TreeType type = TreeType.of(islands.current(), hitLevel.getBlockState(pos).getBlock());
		if (type == null) return;

		Moment now = Moment.now();
		tracker.onHit(now);
		HitTree known = null;
		for (HitTree tree : hitTrees) {
			if (tree.type() == type && tree.contains(pos)) known = tree;
		}
		boolean isNewChop = known == null || known.isOver();
		Set<BlockPos> standing = isNewChop ? new HashSet<>(TreeScanner.scan(hitLevel, type, pos).keySet()) : Set.of();
		// A loose branch gives no gift, and hitting it on the way doesn't interrupt the tree I'm chopping.
		if (isNewChop && store.isLoosePiece(type, standing)) return;

		for (HitTree tree : hitTrees) {
			if (tree != known) tree.hitOtherTree();
		}
		if (!isNewChop) {
			known.hitAgain(now, blocksLeft(known));
			return;
		}
		// It has grown back, so this is a new chop. If the old one never got a gift, it is dropped, not mixed in.
		hitTrees.remove(known);

		if (standing.isEmpty()) return;
		Set<BlockPos> allBlocks = new HashSet<>(standing);

		// If someone already cut a gap in it, the scan stops there. trees.json knows where the rest is.
		Tree stored = store.find(type, pos);
		if (stored != null) {
			allBlocks.addAll(stored.blocks().keySet());
			stored.blocks().keySet().stream().filter(p -> isStanding(type, p)).forEach(standing::add);
		}
		hitTrees.add(new HitTree(type, pos.immutable(), now, standing, allBlocks));
	}

	/** Returns whether the message was only sweep details, which can be hidden now that we have them. */
	public boolean onMessage(Level currentLevel, Component message) {
		startOverInNewWorld(currentLevel);
		if (islands.current() == null) return false;

		Moment now = Moment.now();
		List<String> hover = ChatText.hoverLines(message);
		String text = ChatText.plain(message);
		tracker.onMessage(message, now);
		for (String line : text.split("\n")) {
			karma.accept(line, now);
			sweeps.accept(line, now).ifPresent(this::addSweep);
			markTimber(line);
			gifts.accept(line, hover, now).ifPresent(this::giftArrived);
		}
		return SweepParser.isSweepMessage(text);
	}

	public void tick(Minecraft client) {
		startOverInNewWorld(client.level);
		if (level == null) return;

		Moment now = Moment.now();
		for (HitTree tree : hitTrees) {
			// Far away we can't see the blocks, so then we keep what we last saw.
			if (tree.standing().stream().allMatch(level::isLoaded)) tree.update(blocksLeft(tree), now);
		}
		gifts.expire(now).ifPresent(this::giftArrived);
		if (!waiting.isEmpty() && karma.claimForPrevious(waiting.getLast().gift().at(), now)) {
			WaitingGift last = waiting.removeLast();
			waiting.add(new WaitingGift(last.gift(), last.island(), last.previousGift(), true));
		}
		while (!waiting.isEmpty() && now.msSince(waiting.peek().gift().at()) >= SETTLE_MS) {
			String message = save(waiting.remove());
			if (message != null) client.player.sendOverlayMessage(Component.literal(message));
		}
		for (HitTree tree : List.copyOf(hitTrees)) {
			if (!tree.type().givesGifts() && tree.goneAt() != null && now.msSince(tree.goneAt()) >= SETTLE_MS) saveWithoutGift(tree);
		}
		hitTrees.removeIf(tree -> now.msSince(tree.lastChange()) > FORGET_TREE_MS);
		looseSweeps.removeIf(details -> now.msSince(details.at()) > FORGET_SWEEP_MS);
	}

	private void markTimber(String line) {
		Matcher timber = TIMBER.matcher(line.strip());
		if (timber.matches()) latestTree(timber.group(1)).ifPresent(HitTree::markTimber);
	}

	/** The tree with this name in chat that I hit most recently. */
	private Optional<HitTree> latestTree(String treeName) {
		TreeType type = TreeType.fromName(treeName);
		return hitTrees.stream()
				.filter(tree -> tree.type() == type)
				.max(Comparator.comparingLong(tree -> tree.lastHit().nanos()));
	}

	private void addSweep(SweepDetails details) {
		latestTree(details.treeName()).ifPresentOrElse(tree -> tree.addSweep(details), () -> looseSweeps.add(details));
	}

	private void giftArrived(TreeGift gift) {
		waiting.add(new WaitingGift(gift, islands.current(), previousGift, karma.claimForNext(gift.at())));
		previousGift = gift.at();
	}

	/** Returns the message to show me, or null for none. */
	private String save(WaitingGift waitingGift) {
		TreeGift gift = waitingGift.gift();
		GiftMatcher.Match match = GiftMatcher.match(TreeType.fromName(gift.treeName()), gift.at(), gift.cutPercent(), hitTrees);
		HitTree tree = match.tree();
		Tree stored = tree == null ? null : store.find(tree.type(), tree.firstHitBlock());
		List<SweepDetails> loose = looseSweeps.stream().filter(details -> details.treeName().equals(gift.treeName())).toList();

		JsonObject line = ChopLine.build(waitingGift.island(), gift, waitingGift.previousGift(), match, stored, loose,
				waitingGift.karma(), tree == null ? 0 : tree.left());
		line.addProperty("profile", profiles.current());
		tracker.addLogs(line, TabList.lines(Minecraft.getInstance()));
		hitTrees.remove(tree);
		if (match.problem() != null) {
			// We may have picked the wrong one, so the gifts of the others aren't certain either.
			hitTrees.stream().filter(other -> other.goneAt() != null).forEach(HitTree::markMaybeFinished);
		}
		looseSweeps.removeAll(loose);

		if (!log.append(line)) return "Could not save chop, see the log";
		tracker.onChopSaved(line, Moment.now());
		onSaved.accept(gift, line);
		if (!saySaved.getAsBoolean()) return null;
		String time = line.get("chop_ms").isJsonNull() ? "?"
				: String.format(Locale.ROOT, "%.1f", line.get("chop_ms").getAsLong() / 1000.0);
		String name = gift.treeName() == null ? "Unknown tree" : gift.treeName();
		String cut = gift.cutPercent() == null ? "?" : gift.cutPercent().toString();
		return name + " saved: " + time + "s, " + cut + "%" + (match.problem() == null ? "" : " (tree unsure)");
	}

	/** In the Park a tree is done when its last log is gone. If that was long after my last hit, someone else did it. */
	private void saveWithoutGift(HitTree tree) {
		hitTrees.remove(tree);
		if (tree.goneAt().msSince(tree.lastHit()) > MINE_MS) return;
		Tree stored = store.find(tree.type(), tree.firstHitBlock());
		double cut = 100.0 * tree.standing().size() / (stored == null ? tree.standing().size() : stored.blocks().size());
		TreeGift none = new TreeGift(tree.goneAt(), tree.type().displayName(), Math.min(100, cut), null, List.of(), List.of(), List.of(), List.of());
		JsonObject line = ChopLine.build(islands.current(), none, previousGift, new GiftMatcher.Match(tree, null), stored, List.of(), false, 0);
		previousGift = none.at();
		line.addProperty("profile", profiles.current());
		tracker.addLogs(line, TabList.lines(Minecraft.getInstance()));
		if (!log.append(line)) return;
		tracker.onChopSaved(line, Moment.now());
		onSaved.accept(none, line);
	}

	private int blocksLeft(HitTree tree) {
		return (int) tree.standing().stream().filter(pos -> isStanding(tree.type(), pos)).count();
	}

	/** An unloaded chunk reads as air, so there we can't tell and assume the block is still there. */
	private boolean isStanding(TreeType type, BlockPos pos) {
		return !level.isLoaded(pos) || type.contains(level.getBlockState(pos).getBlock());
	}

	/** Trees and times from one world mean nothing in the next. Gifts that already arrived are still saved. */
	private void startOverInNewWorld(Level current) {
		if (current == level) return;

		waiting.forEach(this::save);
		waiting.clear();
		hitTrees.clear();
		looseSweeps.clear();
		gifts = new GiftParser();
		sweeps = new SweepParser();
		karma = new Karma();
		previousGift = null;
		level = current;
	}
}
