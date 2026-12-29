package ollie.highblock.core.highlight;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** One side of one block. */
public record BlockFace(BlockPos pos, Direction side) {
	/** The sides of a group of blocks that don't touch another block of the group. The others can never be seen. */
	public static List<BlockFace> outside(Set<BlockPos> blocks) {
		List<BlockFace> faces = new ArrayList<>();
		for (BlockPos pos : blocks) {
			for (Direction side : Direction.values()) {
				if (!blocks.contains(pos.relative(side))) faces.add(new BlockFace(pos, side));
			}
		}
		return List.copyOf(faces);
	}
}
