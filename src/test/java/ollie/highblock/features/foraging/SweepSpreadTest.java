package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class SweepSpreadTest {
	private static BlockPos at(int x, int y, int z) {
		return new BlockPos(x, 70 + y, z);
	}

	@Test
	void spreadsLikeAQueueAndAlongXFirst() {
		Set<BlockPos> logs = Set.of(at(0, 0, 0), at(1, 1, 1), at(-1, 1, 0), at(0, 1, 0), at(-2, 2, 0), at(4, 4, 4));
		List<BlockPos> all = List.of(at(0, 0, 0), at(-1, 1, 0), at(0, 1, 0), at(1, 1, 1), at(-2, 2, 0));
		assertEquals(all, SweepSpread.from(at(0, 0, 0), logs::contains, 20));
		assertEquals(all.subList(0, 2), SweepSpread.from(at(0, 0, 0), logs::contains, 2));
	}
}
