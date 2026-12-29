package ollie.highblock.core.highlight;

import net.minecraft.core.Direction;

/** The 4 corners of each side of a block, going around it, as x, y, z of 0 or 1. */
class FaceCorners {
	/** In the order of Direction.values(): down, up, north, south, west, east. */
	private static final int[][][] CORNERS = {
			{{0, 0, 1}, {1, 0, 1}, {1, 0, 0}, {0, 0, 0}},
			{{0, 1, 0}, {1, 1, 0}, {1, 1, 1}, {0, 1, 1}},
			{{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {0, 1, 0}},
			{{1, 0, 1}, {0, 0, 1}, {0, 1, 1}, {1, 1, 1}},
			{{0, 0, 1}, {0, 0, 0}, {0, 1, 0}, {0, 1, 1}},
			{{1, 0, 0}, {1, 0, 1}, {1, 1, 1}, {1, 1, 0}},
	};

	private FaceCorners() {
	}

	static int[][] of(Direction side) {
		return CORNERS[side.ordinal()];
	}
}
