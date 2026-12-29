package ollie.highblock.features.foraging;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import ollie.highblock.core.ChatText;
import ollie.highblock.core.Island;
import ollie.highblock.core.IslandDetector;
import ollie.highblock.core.JsonLines;
import ollie.highblock.core.ModChat;
import ollie.highblock.core.Moment;
import ollie.highblock.core.TabList;
import ollie.highblock.core.highlight.Highlights;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Watches the trees around me, for the regrow timers, the Done signal and the recorder. */
class LiveTrees {
	private static final long MOST_BYTES = 20_000_000;
	private static final long WORTH_MS = 10_000;
	private static final int NEXT_EVERY_TICKS = 5;

	private record Worth(Double coins, double chopMs, Moment at) {
	}

	private static final long TAB_MS = 1_000;

	private final IslandDetector islands;
	private final TreeStore store;
	private final ForagingConfig config;
	private final Function<Tree, Double> worth;
	private final ToDoubleFunction<Tree> chopMs;
	private final BestNextTree bestNext;
	private RegrowTimers.Tag next;
	private int ticks;
	private Tree lastHit;
	private Moment tabReadAt;
	private Double tabSweep;
	private final Map<Tree, Worth> worths = new HashMap<>();
	private final RegrowTimers timers;
	private final RegrowTags tags;
	private final SweepRecorder recorder;
	private final TreeWatcher watcher;
	private final RunningHits hits = new RunningHits(this::sweepInTabList);
	private final DoneSignal done;
	private final DoneMark doneMark;
	private final SweepHint hint;
	private Level level;
	private SweepParser sweeps = new SweepParser();

	/**
	 * @param worth  what a tree usually gives in coins, or null if we don't know
	 * @param chopMs how long I usually need for a tree
	 */
	LiveTrees(IslandDetector islands, TreeStore store, Path folder, ForagingConfig config, Highlights highlights, Function<Tree, Double> worth, ToDoubleFunction<Tree> chopMs, Runnable saveSettings) {
		this.islands = islands;
		this.store = store;
		this.config = config;
		this.chopMs = chopMs;
		this.worth = worth;
		// Without prices a bigger tree is still a better one.
		bestNext = new BestNextTree(tree -> rememberedWorth(tree) == null ? tree.blocks().size() : rememberedWorth(tree), tree -> remembered(tree).chopMs());
		JsonLines measured = new JsonLines(folder.resolve("regrow.jsonl"));
		timers = new RegrowTimers(new RegrowTimes(measured.readAll(), measured::append));
		tags = new RegrowTags(config.trees, this::rememberedWorth, highlights.config(), config.colors.next);
		ExecutorService writer = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("HighBlock recorder").factory());
		recorder = new SweepRecorder(folder.resolve("sweeps.jsonl"), MOST_BYTES, () -> config.done.advanced.record, writer);
		JsonLines endings = new JsonLines(folder.resolve("done.jsonl"));
		// Not for helix: that isn't measured yet, and a wrong "Done" would cost me the whole tree.
		Map<TreeType, DoneMargin> margins = new EnumMap<>(TreeType.class);
		List<JsonObject> before = endings.readAll();
		for (TreeType type : List.of(TreeType.FIG, TreeType.MANGROVE)) {
			margins.put(type, new DoneMargin(before.stream().filter(line -> new JsonPrimitive(type.key()).equals(line.get("tree_type"))).toList(), endings::append));
		}
		done = new DoneSignal(hits, margins, this::onStage);
		hint = new SweepHint(config.chat, saveSettings);
		doneMark = new DoneMark(highlights.config(), config.colors, config.done);
		watcher = new TreeWatcher(timers, recorder, hits, done);

		highlights.add((layers, camera, screenHeight) -> {
			tags.addTo(layers, camera, screenHeight);
			doneMark.addTo(layers, camera, screenHeight);
		});
		highlights.addText(tags::drawText);
		highlights.addText(doneMark::drawText);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			recorder.flush();
			writer.shutdown();
			try {
				writer.awaitTermination(2, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
	}

	/** Reading many gifts for every frame would be a waste, and what a tree is worth hardly changes. */
	private Worth remembered(Tree tree) {
		Moment now = Moment.now();
		Worth known = worths.get(tree);
		if (known == null || now.msSince(known.at()) > WORTH_MS) {
			known = new Worth(worth.apply(tree), chopMs.applyAsDouble(tree), now);
			worths.put(tree, known);
		}
		return known;
	}

	private Double rememberedWorth(Tree tree) {
		return remembered(tree).coins();
	}

	/** For the game test. */
	BlockPos nextTree() {
		return next == null ? null : next.key();
	}

	/** For the game test. */
	List<Tree> done() {
		return doneMark.done();
	}

	/** For the game test. */
	List<Tree> notDone() {
		return doneMark.notDone();
	}

	void onHit(Level hitLevel, BlockPos pos) {
		TreeType type = TreeType.of(islands.current(), hitLevel.getBlockState(pos).getBlock());
		if (type == null) return;
		Moment now = Moment.now();
		Tree tree = store.find(type, pos);
		TreeWatcher.Watched watched = tree == null ? null : watcher.get(tree);
		lastHit = tree;
		if (tree != null) timers.onHit(tree.lowestBlock(), now);
		if (watched != null) done.onClick(watched);
		hits.onClick(pos, now);
		recorder.onHit(watched, type, pos, now);
	}

	void onMessage(Component message) {
		if (islands.current() == null) return;
		Moment now = Moment.now();
		for (String line : ChatText.plain(message).split("\n")) sweeps.accept(line, now).ifPresent(details -> {
			recorder.onSweep(details);
			hits.onSweep(details);
			hint.onSweep();
		});
	}

	void onGift(TreeGift gift) {
		timers.onGift(TreeType.fromName(gift.treeName()));
		if ((config.done.show || config.sweepArea.show) && hint.onGift(TreeType.fromName(gift.treeName()))) ModChat.show(ModChat.line(SweepHint.TEXT));
		recorder.onGift(gift);
	}

	/** When the tree I hit last is back, such as "12s", or null. */
	String hitIsBackIn() {
		TreeWatcher.Watched watched = lastHit == null ? null : watcher.get(lastHit);
		RegrowTimers.Tag tag = watched == null ? null : timers.growing(watched, Moment.now());
		return tag == null ? null : RegrowTags.text(tag, null, false);
	}

	/** How many logs a hit on this log takes. 0 if we can't know. */
	int nextLogs(TreeType type, BlockPos log) {
		Tree tree = store.find(type, log);
		return hits.nextLogs(type, tree == null ? null : watcher.get(tree));
	}

	/** The tab list has 80 lines, so not every tick. */
	private Double sweepInTabList() {
		Moment now = Moment.now();
		if (tabReadAt == null || now.msSince(tabReadAt) > TAB_MS) {
			tabReadAt = now;
			tabSweep = SweepTable.inTabList(TabList.lines(Minecraft.getInstance()));
		}
		return tabSweep;
	}

	/** The logs that hits I already made will still take. */
	Set<BlockPos> going(TreeType type, BlockPos log) {
		Tree tree = store.find(type, log);
		TreeWatcher.Watched watched = tree == null ? null : watcher.get(tree);
		return watched == null ? Set.of() : new HashSet<>(hits.outlook(watched, Moment.now()).logs());
	}

	private boolean isNeeded() {
		return config.sweepArea.show || config.trees.tags || config.done.advanced.record || config.trees.next || config.done.show || config.done.sound.on || config.done.notDoneSound.on;
	}

	private void onStage(TreeWatcher.Watched tree, DoneSignal.Stage stage, boolean first, Moment now) {
		recorder.onStage(tree, stage, now);
		if (first) (stage == DoneSignal.Stage.DONE ? config.done.sound : config.done.notDoneSound).play();
	}

	private void chooseNext(RegrowTimers.Tag chosen) {
		boolean grewBack = next != null && chosen != null && next.key().equals(chosen.key())
				&& next.kind() != RegrowTimers.Kind.READY && chosen.kind() == RegrowTimers.Kind.READY;
		next = chosen;
		if (grewBack) config.done.nextSound.play();
	}

	/** Whether the Done signal colours this tree now. */
	boolean isMarked(Tree tree) {
		return doneMark.marks(tree);
	}

	/** Call every tick, after a tree that just broke is stored. */
	void tick(Minecraft client) {
		if (client.level != level) {
			level = client.level;
			sweeps = new SweepParser();
			watcher.clear();
			timers.clear();
			hits.clear();
			lastHit = null;
			done.clear();
			doneMark.show(List.of(), List.of());
			recorder.clear();
			tags.show(List.of(), null);
		}
		Moment now = Moment.now();
		recorder.tick(now);
		Island island = islands.current();
		if (level == null || island == null || !isNeeded()) {
			watcher.clear();
			tags.show(List.of(), null);
			doneMark.show(List.of(), List.of());
			return;
		}
		watcher.tick(TreeWatcher.World.of(level), store.trees().stream().filter(tree -> tree.type().island() == island).toList(), now);
		Vec3 me = client.player.position();
		if (!config.trees.next) next = null;
		else if (ticks++ % NEXT_EVERY_TICKS == 0) chooseNext(bestNext.choose(timers.all(watcher, now), me));
		tags.show(config.trees.tags ? timers.tags(watcher, me, config.trees.tagCount, now) : List.of(), next);
		done.tick(watcher, config.done.advanced.fallsAt / 100.0, type -> type != TreeType.MANGROVE || config.done.mangroves, now);
		if (config.done.show) doneMark.show(done.at(DoneSignal.Stage.DONE, watcher), done.at(DoneSignal.Stage.NOT_DONE, watcher));
		else doneMark.show(List.of(), List.of());
	}
}
