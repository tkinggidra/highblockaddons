package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** Ready-made choices of what shows. A preset only turns switches on or off: colours, sounds and places stay as they are. */
enum Preset {
	SIMPLE, MONEY, LEVELS, EVERYTHING;

	/** One switch, and the presets besides Everything that have it on. */
	private record Switch(Predicate<ForagingConfig> get, BiConsumer<ForagingConfig, Boolean> set, List<Preset> on) {
	}

	private static final List<Switch> SWITCHES = List.of(
			new Switch(c -> c.tracker.show, (c, on) -> c.tracker.show = on, List.of(SIMPLE, MONEY)),
			new Switch(c -> c.tracker.pace, (c, on) -> c.tracker.pace = on, List.of(MONEY)),
			new Switch(c -> c.tracker.levelPanel, (c, on) -> c.tracker.levelPanel = on, List.of(LEVELS)),
			new Switch(c -> c.tracker.buffsPanel, (c, on) -> c.tracker.buffsPanel = on, List.of(MONEY, LEVELS)),
			new Switch(c -> c.tracker.dyeMeter, (c, on) -> c.tracker.dyeMeter = on, List.of(MONEY)),
			new Switch(c -> c.trees.tags, (c, on) -> c.trees.tags = on, List.of(MONEY, LEVELS)),
			new Switch(c -> c.trees.stats, (c, on) -> c.trees.stats = on, List.of()),
			new Switch(c -> c.islandStats.show, (c, on) -> c.islandStats.show = on, List.of(MONEY, LEVELS)),
			new Switch(c -> c.sweepArea.show, (c, on) -> c.sweepArea.show = on, List.of()),
			new Switch(c -> c.helpers.treeProgress, (c, on) -> c.helpers.treeProgress = on, List.of(LEVELS)),
			new Switch(c -> c.helpers.timberAlert, (c, on) -> c.helpers.timberAlert = on, List.of()),
			new Switch(c -> c.helpers.couponPrices, (c, on) -> c.helpers.couponPrices = on, List.of(MONEY)),
			new Switch(c -> c.helpers.heartMenu, (c, on) -> c.helpers.heartMenu = on, List.of(MONEY, LEVELS)),
			new Switch(c -> c.levels.levelUp, (c, on) -> c.levels.levelUp = on, List.of(SIMPLE, MONEY, LEVELS)),
			new Switch(c -> c.sessions.dailyTrees, (c, on) -> c.sessions.dailyTrees = on, List.of()));

	/** @return how it was, for undo */
	List<Boolean> apply(ForagingConfig config) {
		List<Boolean> before = new ArrayList<>();
		for (Switch one : SWITCHES) {
			before.add(one.get().test(config));
			one.set().accept(config, this == EVERYTHING || one.on().contains(this));
		}
		return before;
	}

	static void undo(ForagingConfig config, List<Boolean> before) {
		for (int i = 0; i < before.size(); i++) SWITCHES.get(i).set().accept(config, before.get(i));
	}
}
