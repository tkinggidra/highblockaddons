package ollie.highblock.features.foraging.helpers;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Finds rare blocks around me. It walks over the loaded chunks, a few per tick, and starts again when it is through. A
 * chunk section lists which blocks it has at all, so nearly every one is skipped at once.
 */
class BlockFinder {
	private static final int CHUNKS_PER_TICK = 6;
	private static final int REACH = 10;

	private final Predicate<BlockState> wanted;
	private final Map<Long, Map<BlockPos, BlockState>> found = new HashMap<>();
	private Level level;
	private int step;
	private int version;

	BlockFinder(Predicate<BlockState> wanted) {
		this.wanted = wanted;
	}

	void clear() {
		if (!found.isEmpty()) version++;
		found.clear();
		step = 0;
	}

	/** Goes up whenever something changed. */
	int version() {
		return version;
	}

	Map<BlockPos, BlockState> all() {
		Map<BlockPos, BlockState> all = new HashMap<>();
		found.values().forEach(all::putAll);
		return all;
	}

	/** Whether we have looked at the chunk of this block, and still have it. */
	boolean hasLookedAt(BlockPos pos) {
		return found.containsKey(ChunkPos.containing(pos).pack());
	}

	void tick(Level now, BlockPos me) {
		if (now != level) {
			level = now;
			clear();
		}
		int side = 2 * REACH + 1;
		int x = SectionPos.blockToSectionCoord(me.getX()), z = SectionPos.blockToSectionCoord(me.getZ());
		for (int i = 0; i < CHUNKS_PER_TICK; i++) {
			step = (step + 1) % (side * side);
			look(x + step % side - REACH, z + step / side - REACH);
		}
		if (found.keySet().removeIf(chunk -> Math.abs(ChunkPos.getX(chunk) - x) > REACH || Math.abs(ChunkPos.getZ(chunk) - z) > REACH)) version++;
	}

	private void look(int chunkX, int chunkZ) {
		long key = ChunkPos.pack(chunkX, chunkZ);
		LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
		Map<BlockPos, BlockState> here = chunk == null ? null : scan(chunk);
		Map<BlockPos, BlockState> before = here == null ? found.remove(key) : found.put(key, here);
		if (!(here == null ? Map.of() : here).equals(before == null ? Map.of() : before)) version++;
	}

	private Map<BlockPos, BlockState> scan(LevelChunk chunk) {
		Map<BlockPos, BlockState> here = new HashMap<>();
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			if (section.hasOnlyAir() || !section.maybeHas(wanted)) continue;
			int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
			for (int x = 0; x < 16; x++) {
				for (int y = 0; y < 16; y++) {
					for (int z = 0; z < 16; z++) {
						BlockState state = section.getBlockState(x, y, z);
						if (wanted.test(state)) here.put(new BlockPos(chunk.getPos().getMinBlockX() + x, bottom + y, chunk.getPos().getMinBlockZ() + z), state);
					}
				}
			}
		}
		return here;
	}
}
