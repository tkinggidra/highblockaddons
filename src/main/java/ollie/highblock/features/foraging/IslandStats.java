package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import com.google.gson.JsonObject;

import ollie.highblock.core.Island;
import ollie.highblock.core.Moment;
import ollie.highblock.core.panel.PanelStyle;
import ollie.highblock.features.foraging.insights.Milestones;
import ollie.highblock.features.foraging.insights.Swoop;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.Vec3;

/** What each wood gave me, as text in the world at a place that I choose. */
class IslandStats {
	record Line(String text, int color) {
	}

	/**
	 * Everything I ever chopped of one wood, also before this mod.
	 *
	 * @param coins at today's prices, or null if there are none
	 */
	record AllTime(int trees, Double coins) {
	}

	private static final int LOOK_EVERY_TICKS = 10;
	/** Prices change. */
	private static final long KEEP_MS = 10_000;
	/** From the ground to the lowest line, in blocks. */
	private static final double ABOVE_GROUND = 1.1;
	private static final Map<TreeType, Integer> TITLES = Map.of(TreeType.FIG, 0xFFB45E, TreeType.MANGROVE, 0xFF7A6B, TreeType.HELIX, 0xF0D9A0);
	private static final int WHITE = 0xFFFFFF;
	private static final int GREY = 0xC8CCD6;
	private static final int DYE = 0xFDBE02;

	private final IslandStatsConfig config;
	private final TreeStats stats;
	private final Function<JsonObject, Double> worth;
	private final Supplier<Object> prices;
	private final Function<TreeType, Swoop.Gifts> gifts;
	private final BiFunction<TreeType, Integer, AllTime> allTime;
	private final Map<TreeType, List<Line>> shown = new EnumMap<>(TreeType.class);
	private Moment madeAt;
	private int ticks;

	/** @param prices something that changes when the prices do */
	IslandStats(IslandStatsConfig config, TreeStats stats, Function<JsonObject, Double> worth, Supplier<Object> prices, Function<TreeType, Swoop.Gifts> gifts, BiFunction<TreeType, Integer, AllTime> allTime) {
		this.allTime = allTime;
		this.config = config;
		this.stats = stats;
		this.worth = worth;
		this.prices = prices;
		this.gifts = gifts;
		config.figHere = here(place -> config.fig = place);
		config.mangroveHere = here(place -> config.mangrove = place);
		config.helixHere = here(place -> config.helix = place);
	}

	private static Runnable here(Consumer<String> set) {
		return () -> {
			var player = Minecraft.getInstance().player;
			if (player != null) set.accept(String.format(Locale.ROOT, "%.1f / %.1f / %.1f", player.getX(), player.getY(), player.getZ()));
		};
	}

	void onTree() {
		madeAt = null;
	}

	void tick(Minecraft client, Island island) {
		if (ticks++ % LOOK_EVERY_TICKS != 0) return;
		Vec3 me = client.player == null || island == null || !config.show ? null : client.player.position();
		boolean old = madeAt == null || Moment.now().msSince(madeAt) > KEEP_MS;
		if (old) madeAt = Moment.now();
		for (TreeType type : TITLES.keySet()) {
			Vec3 place = me == null || type.island() != island ? null : config.place(type);
			if (place == null || !config.tag.reaches(place, me)) shown.remove(type);
			else if (old || !shown.containsKey(type)) {
				TreeStats.Wood wood = stats.of(type, worth, prices.get());
				shown.put(type, lines(type, wood, gifts.apply(type), allTime.apply(type, wood.trees())));
			}
		}
	}

	/** @param gifts of all time, from Swoop's menu, or null if we don't know
	 *  @param all   if I chopped more than this mod logged, or null */
	static List<Line> lines(TreeType type, TreeStats.Wood wood, Swoop.Gifts gifts, AllTime all) {
		List<Line> lines = new ArrayList<>();
		lines.add(new Line(type.displayName() + " Trees", TITLES.get(type)));
		if (gifts != null) lines.add(new Line(Milestones.progress(gifts), PanelStyle.LEVEL));
		if (all != null) {
			addAllTime(lines, wood, gifts, all);
			return lines;
		}
		if (wood.trees() == 0) {
			lines.add(new Line("none logged yet", GREY));
			return lines;
		}
		lines.add(new Line(String.format(Locale.ROOT, "%,d logged", wood.trees()), WHITE));
		if (wood.coins() != null) lines.add(new Line(TrackerPanel.coins(wood.coins()) + " coins", PanelStyle.COINS.first()));
		if (wood.chopMs() > 0) lines.add(new Line(TrackerPanel.time(wood.chopMs()) + " chopping", GREY));
		addBest(lines, wood);
		return lines;
	}

	private static void addBest(List<Line> lines, TreeStats.Wood wood) {
		if (wood.best() != null) lines.add(new Line("best tree " + TrackerPanel.coins(wood.best()), PanelStyle.COINS.first()));
		if (wood.dyes() > 0) lines.add(new Line(wood.dyes() + (wood.dyes() == 1 ? " dye" : " dyes"), DYE));
	}

	/** Nobody timed the trees from before this mod, so for those I take my average. */
	private static void addAllTime(List<Line> lines, TreeStats.Wood wood, Swoop.Gifts gifts, AllTime all) {
		if (gifts == null) lines.add(new Line(String.format(Locale.ROOT, "%,d trees", all.trees()), WHITE));
		if (all.coins() != null) lines.add(new Line("~" + TrackerPanel.coins(down(all.coins())) + " coins", PanelStyle.COINS.first()));
		if (wood.trees() >= Tracker.ENOUGH_FOR_AVERAGE && wood.chopMs() > 0) lines.add(new Line("~" + hours(wood.chopMs() * all.trees() / wood.trees()) + " chopping", GREY));
		addBest(lines, wood);
	}

	/** So that it isn't rounded up when it is shown as 1.2M. */
	static double down(double coins) {
		double step = coins >= 1e9 ? 1e7 : coins >= 1e6 ? 1e5 : coins >= 1e3 ? 100 : 1;
		return Math.floor(coins / step) * step;
	}

	private static String hours(long ms) {
		return ms < 3_600_000 ? TrackerPanel.time(ms) : ms / 3_600_000 + "h";
	}

	void drawText(LevelRenderContext context, SubmitNodeCollector collector) {
		shown.forEach((type, lines) -> {
			Vec3 place = config.place(type);
			if (place == null) return;
			for (int i = 0; i < lines.size(); i++) {
				WorldText.drawStill(context, collector, place.add(0, ABOVE_GROUND, 0), lines.get(i).text(), lines.get(i).color(), config.tag, i - lines.size() + 1);
			}
		});
	}

	/** For the game test. */
	Map<TreeType, List<Line>> shown() {
		return shown;
	}
}
