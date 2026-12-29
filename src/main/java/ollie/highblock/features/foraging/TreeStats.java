package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;

/** What each single tree and each wood gave me, from chops.jsonl. For a single tree, only chops of which we are sure which one it was. */
class TreeStats {
	/** Big, and not needed here. */
	private static final List<String> LEFT_OUT = List.of("raw_gift", "raw_hover", "sweeps");

	/** @param log one that I hit, which tells which tree it is */
	private record Chop(TreeType type, BlockPos log, JsonObject line) {
	}

	/**
	 * @param coins null if there are no prices
	 */
	record Stats(int chops, Double coins, long chopMs, List<String> rare) {
	}

	/**
	 * All trees of one wood.
	 *
	 * @param coins null if there are no prices
	 * @param best  the coins of the best tree, or null
	 */
	record Wood(int trees, Double coins, long chopMs, Double best, int dyes) {
	}

	private final List<Chop> chops = new ArrayList<>();

	/** Those of chops that gave a Mango Dye. */
	private final List<Chop> withDye = new ArrayList<>();
	private final Map<TreeType, List<JsonObject>> byWood = new EnumMap<>(TreeType.class);
	private final Map<TreeType, Sum> sums = new EnumMap<>(TreeType.class);

	TreeStats(List<JsonObject> lines) {
		lines.forEach(this::add);
	}

	void add(JsonObject line) {
		try {
			TreeType type = TreeType.fromLine(line).orElse(null);
			if (type == null) return;
			JsonObject small = new JsonObject();
			line.entrySet().stream().filter(one -> !LEFT_OUT.contains(one.getKey())).forEach(one -> small.add(one.getKey(), one.getValue()));
			boolean dye = Tracker.rareDrops(small).contains(DyeMeter.DYE); // Also throws if the line has no drops at all.
			byWood.computeIfAbsent(type, one -> new ArrayList<>()).add(small);
			if (!line.has("first_hit_block") || !line.get("first_hit_block").isJsonArray() || !line.get("match_certain").getAsBoolean()) return;
			JsonArray at = line.getAsJsonArray("first_hit_block");
			Chop chop = new Chop(type, new BlockPos(at.get(0).getAsInt(), at.get(1).getAsInt(), at.get(2).getAsInt()), small);
			chops.add(chop);
			if (dye) withDye.add(chop);
		} catch (RuntimeException e) {
			// A strange line. It only means one chop less here.
		}
	}

	/** Null if I never chopped it. */
	Stats of(Tree tree, Function<JsonObject, Double> worth) {
		int count = 0;
		double coins = 0;
		boolean hasCoins = false;
		long ms = 0;
		List<String> rare = new ArrayList<>();
		for (Chop chop : chops) {
			if (chop.type() != tree.type() || !tree.blocks().containsKey(chop.log())) continue;
			count++;
			Double gave = worth.apply(chop.line());
			if (gave != null) {
				coins += gave;
				hasCoins = true;
			}
			Double took = LogRates.number(chop.line(), "chop_ms");
			if (took != null) ms += took.longValue();
			rare.addAll(Tracker.rareDrops(chop.line()));
		}
		return count == 0 ? null : new Stats(count, hasCoins ? coins : null, ms, rare);
	}

	/** All lines of one wood added up, at the prices of that moment. */
	private static class Sum {
		private final Object prices;
		private int trees, dyes;
		private Double coins, best;
		private long ms;

		private Sum(Object prices) {
			this.prices = prices;
		}

		private void add(JsonObject line, Function<JsonObject, Double> worth) {
			trees++;
			Double gave = worth.apply(line), took = LogRates.number(line, "chop_ms");
			if (gave != null) {
				coins = (coins == null ? 0 : coins) + gave;
				best = best == null ? gave : Math.max(best, gave);
			}
			if (took != null) ms += took.longValue();
			dyes += (int) Tracker.rareDrops(line).stream().filter(drop -> drop.endsWith(" Dye")).count();
		}
	}

	/**
	 * Everything of one wood, also when we don't know which tree it was. This is asked again and again, and there can be
	 * thousands of trees. So we remember the sum, and only add what is new.
	 *
	 * @param prices something that changes when the prices do: then we add it all up again
	 */
	Wood of(TreeType type, Function<JsonObject, Double> worth, Object prices) {
		List<JsonObject> lines = byWood.getOrDefault(type, List.of());
		Sum sum = sums.get(type);
		if (sum == null || !sum.prices.equals(prices)) sums.put(type, sum = new Sum(prices));
		while (sum.trees < lines.size()) sum.add(lines.get(sum.trees), worth);
		return new Wood(sum.trees, sum.coins, sum.ms, sum.best, sum.dyes);
	}

	/** The trees that gave me a Mango Dye. */
	Set<Tree> withDye(List<Tree> trees) {
		Set<Tree> found = new HashSet<>();
		for (Chop chop : withDye) {
			trees.stream().filter(tree -> tree.type() == chop.type() && tree.blocks().containsKey(chop.log())).forEach(found::add);
		}
		return found;
	}
}
