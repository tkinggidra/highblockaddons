package ollie.highblock.features.foraging.helpers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;

/**
 * The honeyhives of Torrhus Canyon: which are ready, when the others are, and which one to take next.
 * A hive I can see says so itself. For the others we count from when I looted them. All times are on the wall clock, as
 * the hives go on filling while I'm away.
 */
class Honeyhives {
	/** What the block says. */
	enum Seen { READY, EMPTY }

	private static class Hive {
		private final BlockPos known;
		/** Where it really stands. Null if we looked and there is none. */
		private BlockPos block;
		/** When it was emptied, or 0 if we don't know of any time. */
		private long emptiedAt;
		/** Found empty without knowing since when, so it may be ready earlier than we say. */
		private boolean about;
		private Seen seen;

		private Hive(BlockPos known) {
			this.known = known;
			block = known;
		}
	}

	/** In the order of a loop past all of them. */
	private static final int[][] LOOP = {{-729, 129, 187}, {-733, 128, 188}, {-724, 92, 204}, {-721, 92, 207}, {-724, 93, 211},
			{-707, 92, 220}, {-705, 92, 225}, {-611, 98, 274}, {-606, 98, 275}, {-588, 150, 257}, {-581, 152, 258}, {-578, 151, 256},
			{-572, 101, 206}, {-577, 102, 205}, {-664, 96, 170}, {-665, 97, 167}, {-693, 93, 153}, {-693, 94, 147}, {-696, 93, 150}};
	static final long REFILL_MS = 60 * 60_000;
	/** With the Beekeeper perk. */
	static final long FAST_REFILL_MS = 48 * 60_000;
	/** Seen full this much before its time: then I have the perk. */
	private static final long EARLY_MS = 60_000;
	/** The listed places may be a few blocks off. */
	private static final double CLOSE = 4;

	private final List<Hive> hives = new ArrayList<>();
	private boolean fast;
	private Hive target;
	private Hive last;
	private boolean anyWaiting;

	Honeyhives() {
		for (int[] at : LOOP) hives.add(new Hive(new BlockPos(at[0], at[1], at[2])));
	}

	private long refillMs() {
		return fast ? FAST_REFILL_MS : REFILL_MS;
	}

	/** Where we think each hive is, for looking at the block. Null where there is none. */
	List<BlockPos> blocks() {
		return hives.stream().map(hive -> hive.block).toList();
	}

	/** Where the list says they are, in the same order. */
	List<BlockPos> listed() {
		return hives.stream().map(hive -> hive.known).toList();
	}

	/**
	 * Puts the hives where they really are. Each nest belongs to at most one hive, the closest pairs first.
	 *
	 * @param nests  every nest around here
	 * @param inView hives whose surroundings we can see, by their place in the list. Without a nest they don't exist
	 * @return the nests that belong to no hive we know
	 */
	List<BlockPos> place(Collection<BlockPos> nests, Collection<Integer> inView) {
		record Pair(int hive, BlockPos nest, double distance) {
		}
		List<Pair> pairs = new ArrayList<>();
		for (int i : inView) {
			for (BlockPos nest : nests) {
				double distance = Math.sqrt(hives.get(i).known.distSqr(nest));
				if (distance <= CLOSE) pairs.add(new Pair(i, nest, distance));
			}
		}
		pairs.sort(Comparator.comparingDouble(Pair::distance));
		BlockPos[] found = new BlockPos[hives.size()];
		List<BlockPos> free = new ArrayList<>(nests);
		for (Pair pair : pairs) {
			if (found[pair.hive()] == null && free.remove(pair.nest())) found[pair.hive()] = pair.nest();
		}
		for (int i : inView) hives.get(i).block = found[i];
		return free;
	}

	/** Call for each hive we can see. */
	void onSeen(int index, Seen seen, long now) {
		Hive hive = hives.get(index);
		if (seen == Seen.READY) {
			long waited = now - hive.emptiedAt;
			// The Queen Bee refills one at once, so only a wait close to the shorter time says something.
			if (hive.emptiedAt > 0 && !hive.about && waited >= FAST_REFILL_MS - EARLY_MS && waited < REFILL_MS - EARLY_MS) fast = true;
			hive.emptiedAt = 0;
			hive.about = false;
		} else if (hive.emptiedAt == 0 || now - hive.emptiedAt >= refillMs()) {
			// Still empty after the shorter time: then I don't have the perk any more.
			if (hive.emptiedAt > 0 && !hive.about && now - hive.emptiedAt < REFILL_MS) fast = false;
			// It just changed in front of us, or it was empty before we came.
			hive.about = hive.seen != Seen.READY;
			hive.emptiedAt = now;
			last = hive;
		}
		hive.seen = seen;
	}

	/**
	 * Chat said that I put my hand in a hive.
	 *
	 * @param me the hive I looked at, or else where I stand
	 */
	void onLooted(BlockPos me, long now) {
		Hive hive = hives.stream().filter(one -> one.block != null).min(Comparator.comparingDouble(one -> one.block.distSqr(me))).orElse(null);
		if (hive == null || hive.block.distSqr(me) > 10 * 10) return;
		hive.emptiedAt = now;
		hive.about = false;
		hive.seen = Seen.EMPTY;
		last = hive;
	}

	/** "QUEEN BEE!": the one I just looted is full again. */
	void onQueenBee() {
		if (last == null) return;
		last.emptiedAt = 0;
		last.about = false;
		last.seen = Seen.READY;
	}

	/** In milliseconds, 0 when it is ready. */
	long waitMs(int index, long now) {
		Hive hive = hives.get(index);
		return hive.emptiedAt == 0 ? 0 : Math.max(0, hive.emptiedAt + refillMs() - now);
	}

	/** Whether the wait may be shorter. */
	boolean isAbout(int index) {
		return hives.get(index).about;
	}

	int size() {
		return hives.size();
	}

	int ready(long now) {
		int ready = 0;
		for (int i = 0; i < hives.size(); i++) if (hives.get(i).block != null && waitMs(i, now) == 0) ready++;
		return ready;
	}

	/** The one that is ready first. Only call it if there are any. */
	int soonest(long now) {
		return IntStream.range(0, hives.size()).filter(i -> hives.get(i).block != null).boxed().min(Comparator.comparingLong(i -> waitMs(i, now))).orElseThrow();
	}

	/** How many there are at all. */
	int existing() {
		return (int) hives.stream().filter(hive -> hive.block != null).count();
	}

	/** The hive to go to, or -1. It stays the same until it is looted, and then the next ready one in the loop comes. */
	int next(BlockPos me, long now) {
		if (target != null && isReady(target, now)) return hives.indexOf(target);
		int before = target == null ? -1 : hives.indexOf(target);
		target = null;
		if (before >= 0) {
			for (int step = 1; step < hives.size() && target == null; step++) {
				Hive hive = hives.get((before + step) % hives.size());
				if (isReady(hive, now)) target = hive;
			}
		} else {
			target = hives.stream().filter(hive -> isReady(hive, now)).min(Comparator.comparingDouble(hive -> hive.block.distSqr(me))).orElse(null);
		}
		return target == null ? -1 : hives.indexOf(target);
	}

	/** After a while away, start again at the closest one. */
	void forgetTarget() {
		target = null;
	}

	private boolean isReady(Hive hive, long now) {
		return hive.block != null && waitMs(hives.indexOf(hive), now) == 0;
	}

	/** True once, when the last hive I was waiting for is ready. */
	boolean allJustBack(long now) {
		boolean waiting = ready(now) < existing();
		boolean back = anyWaiting && !waiting;
		anyWaiting = waiting;
		return back;
	}

	JsonObject save() {
		JsonObject json = new JsonObject();
		json.addProperty("beekeeper", fast);
		JsonArray list = new JsonArray();
		for (Hive hive : hives) {
			if (hive.emptiedAt == 0) continue;
			JsonObject one = new JsonObject();
			JsonArray at = new JsonArray();
			for (int part : new int[] {hive.known.getX(), hive.known.getY(), hive.known.getZ()}) at.add(part);
			one.add("hive", at);
			one.addProperty("emptied_ms", hive.emptiedAt);
			if (hive.about) one.addProperty("about", true);
			list.add(one);
		}
		json.add("waiting", list);
		return json;
	}

	/** Leaves out what it doesn't understand. */
	static Honeyhives load(JsonObject json, long now) {
		Honeyhives hives = new Honeyhives();
		if (json == null) return hives;
		try {
			hives.fast = json.has("beekeeper") && json.get("beekeeper").getAsBoolean();
			for (var element : json.getAsJsonArray("waiting")) {
				JsonObject one = element.getAsJsonObject();
				int[] at = one.getAsJsonArray("hive").asList().stream().mapToInt(part -> part.getAsInt()).toArray();
				for (int i = 0; i < LOOP.length; i++) {
					if (!Arrays.equals(LOOP[i], at)) continue;
					hives.hives.get(i).emptiedAt = Math.min(now, one.get("emptied_ms").getAsLong());
					hives.hives.get(i).about = one.has("about");
				}
			}
		} catch (RuntimeException e) {
			// A damaged file only means that we have to look at the hives again.
		}
		hives.allJustBack(now); // What came back while the game was closed is no news.
		return hives;
	}
}
