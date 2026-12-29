package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import ollie.highblock.core.Island;
import ollie.highblock.core.Moment;

import net.minecraft.core.BlockPos;

/**
 * Builds one line of chops.jsonl: everything we know about one felled tree. Unknown values are null.
 * <pre>
 * island, tree_type      as in trees.json
 * tree                   [x,y,z] of the tree's lowest block in trees.json (then lowest z, then lowest x)
 * first_hit_block        [x,y,z] of the block I hit first. If trees.json gains a lower block later, "tree" no longer
 *                        matches, but looking up which tree contains this block always works
 * tree_size              blocks the tree has in trees.json
 * standing_at_first_hit  how many were there at my first hit. Fewer than tree_size: someone had already started
 * blocks_left            how many of those were still there half a second after the gift, as far as we could see
 *
 * first_hit_ms, gift_ms  wall clock, in ms since 1970
 * start_known            false if I may have started earlier than first_hit_ms, by throwing an axe
 * chop_ms                first hit to gift. Null if the start isn't known
 * hands_on_ms            first hit to my last hit on this tree. After that, sweep or Timber finished it without me
 * standing_at_last_hit   how many blocks were left for them to finish
 * last_hit_to_gift_ms    how long that took. Long, with a cut_percent below 100, is a tree I left unfinished
 * gone_ms_after_gift     when the last block vanished, compared to the gift. Negative is before it
 * interrupted            true if I hit another tree and then came back to this one. Then chop_ms and hands_on_ms
 *                        include time spent elsewhere, so leave this line out when averaging. Just moving on to the
 *                        next tree while this one finishes doesn't count
 * travel_ms              previous gift to this first hit. Null if the start isn't known, or there was no gift before
 *                        this in the same world. Negative when trees overlap: I hit this one before the previous
 *                        gift came. That's the real value, but it isn't walking time
 * attacks                times I began hitting a block: each press of the key, and each new block while holding it.
 *                        Holding it on one block counts once, however long, so this is NOT the number of swings
 * sweeps                 each Sweep Details message. ms_since_first_hit is negative for throws before the first hit.
 *                        The message doesn't say which tree it is about, so it goes to the one I hit most recently.
 *                        That can be wrong while trees overlap, or when I throw an axe at another tree
 *
 * cut_percent, reward_count, rewards, bonus_drops   from the gift. Amounts like "0-2" stay text
 * timber                 true if Timber felled the tree. Then I didn't cut all of it myself, so leave this line out
 *                        when averaging times. The message doesn't say which tree, so it goes to the latest one
 * karma                  true if the KARMA message said this gift was doubled
 * match_certain, match_problem                      is this the right tree, and if we aren't sure, why not
 * fortune, logs_per_block, estimated_logs           added by Tracker: how many logs I got, and what that is based on.
 *                        fortune is Foraging Fortune plus that of the wood, if the tab list had both
 * raw_gift, raw_hover                               the original text, in case we read something wrong
 * </pre>
 */
public final class ChopLine {
	private ChopLine() {
	}

	/**
	 * @param previousGift when the gift before this one came, or null
	 * @param stored       the tree's entry in trees.json, or null
	 * @param looseSweeps  sweep messages that came while I hadn't hit any tree of this type
	 * @param karma        whether this gift was doubled
	 * @param blocksLeft   ignored if no tree matched
	 */
	public static JsonObject build(Island island, TreeGift gift, Moment previousGift, GiftMatcher.Match match,
			Tree stored, List<SweepDetails> looseSweeps, boolean karma, int blocksLeft) {
		HitTree tree = match.tree();
		boolean startKnown = tree != null && looseSweeps.stream().noneMatch(SweepDetails::isAxeThrow);

		JsonObject json = new JsonObject();
		json.addProperty("island", island == null ? null : island.key());
		json.addProperty("tree_type", gift.treeName() == null ? null : gift.treeName().toLowerCase(Locale.ROOT));
		json.add("tree", stored == null ? null : position(stored.lowestBlock()));
		json.add("first_hit_block", tree == null ? null : position(tree.firstHitBlock()));
		json.addProperty("tree_size", stored == null ? null : stored.blocks().size());
		json.addProperty("standing_at_first_hit", tree == null ? null : tree.standing().size());
		json.addProperty("blocks_left", tree == null ? null : blocksLeft);

		json.addProperty("first_hit_ms", tree == null ? null : tree.firstHit().epochMs());
		json.addProperty("gift_ms", gift.at().epochMs());
		json.addProperty("start_known", startKnown);
		json.addProperty("chop_ms", startKnown ? gift.at().msSince(tree.firstHit()) : null);
		json.addProperty("hands_on_ms", startKnown ? tree.lastHit().msSince(tree.firstHit()) : null);
		json.addProperty("standing_at_last_hit", tree == null ? null : tree.leftAtLastHit());
		json.addProperty("last_hit_to_gift_ms", tree == null ? null : gift.at().msSince(tree.lastHit()));
		json.addProperty("gone_ms_after_gift", tree == null || tree.goneAt() == null ? null : tree.goneAt().msSince(gift.at()));
		json.addProperty("interrupted", tree == null ? null : tree.interrupted());
		json.addProperty("travel_ms", startKnown && previousGift != null ? tree.firstHit().msSince(previousGift) : null);
		json.addProperty("attacks", tree == null ? null : tree.attacks());
		json.add("sweeps", sweeps(tree, looseSweeps));

		json.addProperty("cut_percent", gift.cutPercent());
		json.addProperty("reward_count", gift.rewardCount());
		json.add("rewards", rewards(gift.rewards()));
		json.add("bonus_drops", rewards(gift.bonusDrops()));
		json.addProperty("timber", tree == null ? null : tree.timber());
		json.addProperty("karma", karma);
		json.addProperty("match_certain", match.problem() == null);
		json.addProperty("match_problem", match.problem());
		json.add("raw_gift", strings(gift.rawLines()));
		json.add("raw_hover", strings(gift.rawHover()));
		return json;
	}

	private static JsonArray sweeps(HitTree tree, List<SweepDetails> looseSweeps) {
		List<SweepDetails> all = new ArrayList<>(looseSweeps);
		if (tree != null) all.addAll(tree.sweeps());
		all.sort(Comparator.comparingLong(details -> details.at().nanos()));

		JsonArray array = new JsonArray();
		for (SweepDetails details : all) {
			JsonArray penalties = new JsonArray();
			for (SweepDetails.Penalty penalty : details.penalties()) {
				JsonObject json = new JsonObject();
				json.addProperty("name", penalty.name());
				json.addProperty("percent", penalty.percent());
				json.addProperty("logs", penalty.logs());
				json.addProperty("text", penalty.text());
				penalties.add(json);
			}
			JsonObject json = new JsonObject();
			json.addProperty("ms_since_first_hit", tree == null ? null : details.at().msSince(tree.firstHit()));
			json.addProperty("sweep", details.sweep());
			json.addProperty("toughness", details.toughness());
			json.addProperty("logs", details.logs());
			json.add("penalties", penalties);
			array.add(json);
		}
		return array;
	}

	private static JsonArray rewards(List<TreeGift.Reward> rewards) {
		JsonArray array = new JsonArray();
		for (TreeGift.Reward reward : rewards) {
			JsonObject json = new JsonObject();
			json.addProperty("name", reward.name());
			if (reward.amount() != null) {
				// "1,000" is a plain number with a separator; "0-2" isn't a number at all.
				if (reward.amount().matches("\\d{1,3}(,\\d{3})+|\\d{1,18}")) {
					json.addProperty("amount", Long.parseLong(reward.amount().replace(",", "")));
				} else {
					json.addProperty("amount", reward.amount());
				}
			}
			if (reward.chancePercent() != null) json.addProperty("chance_percent", reward.chancePercent());
			array.add(json);
		}
		return array;
	}

	private static JsonArray position(BlockPos pos) {
		JsonArray xyz = new JsonArray();
		xyz.add(pos.getX());
		xyz.add(pos.getY());
		xyz.add(pos.getZ());
		return xyz;
	}

	private static JsonArray strings(List<String> lines) {
		JsonArray array = new JsonArray();
		lines.forEach(array::add);
		return array;
	}
}
