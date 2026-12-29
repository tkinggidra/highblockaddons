package ollie.highblock.core.pictures;

/** The pixels of a picture, as 0xAARRGGBB, row by row. An animation has its frames below each other. */
record Picture(int width, int height, int[] pixels) {
	static final int SMALLEST = 16;
	static final int BIGGEST = 512;

	/**
	 * Makes it fit on a block. The size becomes a power of two, because the game would otherwise lower the quality of
	 * every block texture to what fits this one. See-through parts turn black, since the game doesn't draw what is
	 * behind a log.
	 *
	 * @param animated keeps all frames. Otherwise only the middle square is used
	 */
	Picture forBlock(boolean animated) {
		int side = animated ? width : Math.min(width, height);
		int left = (width - side) / 2;
		int frames = animated ? height / width : 1;
		int top = animated ? 0 : (height - side) / 2;
		int size = goodSize(side);
		int[] result = new int[size * size * frames];
		for (int frame = 0; frame < frames; frame++) {
			for (int y = 0; y < size; y++) {
				for (int x = 0; x < size; x++) {
					result[(frame * size + y) * size + x] = average(left, top + frame * side, side, size, x, y);
				}
			}
		}
		return new Picture(size, size * frames, result);
	}

	/** The nearest power of two that isn't too small or too big. */
	static int goodSize(int side) {
		int below = Integer.highestOneBit(side);
		int nearest = side > below * 1.42 ? below * 2 : below;
		return Math.clamp(nearest, SMALLEST, BIGGEST);
	}

	/** The colour of one new pixel: the average of the old ones it covers. */
	private int average(int left, int top, int side, int size, int x, int y) {
		int fromX = x * side / size;
		int toX = Math.max(fromX + 1, (x + 1) * side / size);
		int fromY = y * side / size;
		int toY = Math.max(fromY + 1, (y + 1) * side / size);
		long red = 0;
		long green = 0;
		long blue = 0;
		for (int row = fromY; row < toY; row++) {
			for (int column = fromX; column < toX; column++) {
				int pixel = pixels[(top + row) * width + left + column];
				int alpha = pixel >>> 24;
				red += (pixel >> 16 & 255) * alpha;
				green += (pixel >> 8 & 255) * alpha;
				blue += (pixel & 255) * alpha;
			}
		}
		long all = 255L * (toX - fromX) * (toY - fromY);
		return 0xFF000000 | (int) (red / all) << 16 | (int) (green / all) << 8 | (int) (blue / all);
	}
}
