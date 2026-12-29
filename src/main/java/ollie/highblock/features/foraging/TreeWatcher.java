package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ollie.highblock.core.Moment;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * Looks at every known tree near me once per tick, and tells what changed: which logs vanished and which came back.
 * It only reads blocks, so it can't know who chopped a tree.
 */
class TreeWatcher {
	/** What we need from the game, so tests can do without one. */
	interface World {
		/** @return false where the game doesn't have the blocks right now */
		boolean isLoaded(ChunkPos chunk);

		boolean isTree(TreeType type, BlockPos pos);

		static World of(Level level) {
			return new World() {
				@Override
				public boolean isLoaded(ChunkPos chunk) {
					return level.isLoaded(chunk.getWorldPosition());
				}

				@Override
				public boolean isTree(TreeType type, BlockPos pos) {
					return type.contains(level.getBlockState(pos).getBlock());
				}
			};
		}
	}

	interface Listener {
		/** The first look at a tree, or the first since we lost sight of it. */
		void onSeen(Watched tree, Moment now);

		/** @param before how many logs stood until now */
		void onChanged(Watched tree, int before, List<BlockPos> gone, List<BlockPos> back, Moment now);
	}

	static class Watched {
		private final Tree tree;
		private final BlockPos key;
		private final List<BlockPos> blocks;
		private final Set<ChunkPos> chunks = new HashSet<>();
		private final boolean[] standing;
		private final Map<BlockPos, Integer> places = new HashMap<>();
		private int left;

		private Watched(Tree tree) {
			this.tree = tree;
			key = tree.lowestBlock();
			blocks = List.copyOf(tree.blocks().keySet());
			blocks.forEach(pos -> chunks.add(ChunkPos.containing(pos)));
			standing = new boolean[blocks.size()];
			for (int i = 0; i < blocks.size(); i++) places.put(blocks.get(i), i);
		}

		Tree tree() {
			return tree;
		}

		/** The block that names this tree. */
		BlockPos key() {
			return key;
		}

		int size() {
			return blocks.size();
		}

		/** How many logs stand. */
		int left() {
			return left;
		}

		List<BlockPos> blocks() {
			return blocks;
		}

		boolean stands(BlockPos pos) {
			Integer place = places.get(pos);
			return place != null && standing[place];
		}

		List<BlockPos> missing() {
			List<BlockPos> missing = new ArrayList<>();
			for (int i = 0; i < standing.length; i++) {
				if (!standing[i]) missing.add(blocks.get(i));
			}
			return missing;
		}
	}

	private final List<Listener> listeners;
	/** The trees we can see. */
	private final Map<Tree, Watched> watched = new HashMap<>();
	/** Finding the lowest block and the chunks takes a moment, so that is done once per tree. */
	private final Map<Tree, Watched> prepared = new HashMap<>();

	TreeWatcher(Listener... listeners) {
		this.listeners = List.of(listeners);
	}

	/** For another world. */
	void clear() {
		watched.clear();
	}

	/** Null if we can't see this tree now. */
	Watched get(Tree tree) {
		return watched.get(tree);
	}

	Iterable<Watched> all() {
		return watched.values();
	}

	void tick(World world, List<Tree> trees, Moment now) {
		watched.keySet().retainAll(new HashSet<>(trees)); // A tree we learned more about is a new Tree.
		prepared.keySet().retainAll(new HashSet<>(trees));
		for (Tree tree : trees) {
			Watched state = prepared.computeIfAbsent(tree, Watched::new);
			if (!state.chunks.stream().allMatch(world::isLoaded)) {
				watched.remove(tree); // An unloaded chunk reads as air, which would look like a felled tree.
				continue;
			}
			look(world, state, watched.put(tree, state) == null, now);
		}
	}

	private void look(World world, Watched state, boolean first, Moment now) {
		List<BlockPos> gone = List.of();
		List<BlockPos> back = List.of();
		int before = state.left;
		int left = 0;
		for (int i = 0; i < state.standing.length; i++) {
			BlockPos pos = state.blocks.get(i);
			boolean stands = world.isTree(state.tree.type(), pos);
			if (stands) left++;
			if (stands == state.standing[i]) continue;
			state.standing[i] = stands;
			if (first) continue;
			if (stands) (back = back.isEmpty() ? new ArrayList<>() : back).add(pos);
			else (gone = gone.isEmpty() ? new ArrayList<>() : gone).add(pos);
		}
		state.left = left;
		if (first) {
			listeners.forEach(listener -> listener.onSeen(state, now));
		} else if (!gone.isEmpty() || !back.isEmpty()) {
			for (Listener listener : listeners) listener.onChanged(state, before, gone, back, now);
		}
	}
}
