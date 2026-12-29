package ollie.highblock.features.foraging;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;
import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** Finds a whole tree from one of its blocks, with a flood fill. */
public final class TreeScanner {
	/** Far bigger than any tree. Reaching it means we leaked into a building made of the same wood. */
	static final int MAX_BLOCKS = 10_000;

	private TreeScanner() {
	}

	/** Scans the real world for a tree of this type. */
	public static Map<BlockPos, String> scan(Level level, TreeType type, BlockPos start) {
		return scan(start, pos -> {
			Block block = level.getBlockState(pos).getBlock();
			return type.contains(block) ? BuiltInRegistries.BLOCK.getKey(block).getPath() : null;
		});
	}

	/**
	 * Starts at one block and keeps stepping to neighbours that are also tree, until there are none left.
	 *
	 * @param blockIdAt gives the block id at a position, or null if that block isn't part of this kind of tree
	 * @return every connected position and its block id, or an empty map if MAX_BLOCKS was reached
	 */
	public static Map<BlockPos, String> scan(BlockPos start, Function<BlockPos, String> blockIdAt) {
		Map<BlockPos, String> found = new HashMap<>();
		Queue<BlockPos> toVisit = new ArrayDeque<>();

		String startId = blockIdAt.apply(start);
		if (startId == null) return found;
		found.put(start.immutable(), startId);
		toVisit.add(start.immutable());

		while (!toVisit.isEmpty()) {
			BlockPos pos = toVisit.remove();

			// The 3x3x3 cube around pos: diagonals count, because branches often only touch at a corner.
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						BlockPos neighbour = pos.offset(dx, dy, dz);
						if (found.containsKey(neighbour)) continue;

						String id = blockIdAt.apply(neighbour);
						if (id == null) continue;
						if (found.size() >= MAX_BLOCKS) return Map.of();

						found.put(neighbour, id);
						toVisit.add(neighbour);
					}
				}
			}
		}
		return found;
	}
}
