package ollie.highblock.features.foraging;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import ollie.highblock.core.highlight.BlockFace;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * One logged tree. Never changes after it is made; an updated tree is a new Tree.
 *
 * @param trunk where to show something about it
 * @param box   just around all its blocks
 */
public record Tree(TreeType type, Map<BlockPos, String> blocks, List<BlockFace> outerFaces, Vec3 trunk, AABB box) {
	public Tree(TreeType type, Map<BlockPos, String> blocks) {
		this(type, Map.copyOf(blocks), BlockFace.outside(blocks.keySet()), findTrunk(blocks),
				blocks.keySet().stream().map(AABB::new).reduce(AABB::minmax).orElse(new AABB(BlockPos.ZERO)));
	}

	/** The block we use to name this tree in chops.jsonl: lowest y, then lowest z, then lowest x. */
	public BlockPos lowestBlock() {
		return Collections.min(blocks.keySet());
	}

	/** The middle of the trunk, at the height of my eyes when I stand next to it. */
	private static Vec3 findTrunk(Map<BlockPos, String> blocks) {
		if (blocks.isEmpty()) return Vec3.ZERO;
		int bottom = Collections.min(blocks.keySet()).getY();
		List<BlockPos> low = blocks.keySet().stream().filter(pos -> pos.getY() < bottom + 3).toList();
		return new Vec3(low.stream().mapToInt(BlockPos::getX).average().orElseThrow() + 0.5, bottom + 1.8,
				low.stream().mapToInt(BlockPos::getZ).average().orElseThrow() + 0.5);
	}

	/** The same tree object, so looking it up doesn't compare hundreds of blocks. */
	@Override
	public boolean equals(Object other) {
		return this == other;
	}

	@Override
	public int hashCode() {
		return System.identityHashCode(this);
	}
}
