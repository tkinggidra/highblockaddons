package ollie.highblock.features.foraging;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;

/**
 * Which logs one hit takes, and in which order. Measured on Hypixel, on figs: every log that goes puts the logs that
 * touch it at the end of a queue, corners too, and the hit eats through that queue.
 */
class SweepSpread {
	/** The order matters: Hypixel looks along x first, then y, then z. */
	private static final List<BlockPos> AROUND = new ArrayList<>();

	static {
		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					if (x != 0 || y != 0 || z != 0) AROUND.add(new BlockPos(x, y, z));
				}
			}
		}
	}

	private final Queue<BlockPos> queue = new ArrayDeque<>();
	private final Set<BlockPos> seen = new HashSet<>();

	SweepSpread(BlockPos hit) {
		queue.add(hit);
		seen.add(hit);
	}

	/** The next log in the queue, or null. */
	BlockPos peek() {
		return queue.peek();
	}

	/** Takes the next log out of the queue and looks around it. */
	BlockPos next(Predicate<BlockPos> stands) {
		BlockPos log = queue.remove();
		for (BlockPos step : AROUND) {
			BlockPos beside = log.offset(step);
			if (!seen.contains(beside) && stands.test(beside)) {
				seen.add(beside);
				queue.add(beside);
			}
		}
		return log;
	}

	/**
	 * A hit without any others at the same time.
	 *
	 * @param takes whether a log stands there that this hit can take
	 * @param most  with the log I hit
	 */
	static List<BlockPos> from(BlockPos hit, Predicate<BlockPos> takes, int most) {
		SweepSpread spread = new SweepSpread(hit);
		List<BlockPos> taken = new ArrayList<>();
		while (spread.peek() != null && taken.size() < most) taken.add(spread.next(takes));
		return taken;
	}
}
