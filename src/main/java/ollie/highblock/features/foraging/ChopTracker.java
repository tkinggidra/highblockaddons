package ollie.highblock.features.foraging;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import ollie.highblock.core.IslandDetector;
import ollie.highblock.core.ModLog;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

/**
 * Turns my hits into logged trees, in two steps:
 * 1. On the first hit, scan the tree while it is still whole.
 * 2. Once a block I hit is gone, I really chopped it, so store that scan.
 */
public class ChopTracker {
	/** Forget a tree I hit but didn't break within 30 seconds. */
	private static final int GIVE_UP_TICKS = 30 * 20;

	/** A tree I have hit but not broken yet. */
	private record Pending(Level level, TreeType type, Map<BlockPos, String> blocks, Set<BlockPos> hits) {
	}

	private final IslandDetector islands;
	private final TreeStore store;
	private Pending pending;
	private int ticksSinceHit;

	public ChopTracker(IslandDetector islands, TreeStore store) {
		this.islands = islands;
		this.store = store;
	}

	public void onHit(Level level, BlockPos pos) {
		TreeType type = TreeType.of(islands.current(), level.getBlockState(pos).getBlock());
		if (type == null) return;
		ticksSinceHit = 0;

		// Same tree as the last hit: keep the first scan, since it is the most complete one.
		if (pending != null && pending.level == level && pending.blocks.containsKey(pos)) {
			pending.hits.add(pos.immutable());
			return;
		}

		Map<BlockPos, String> blocks = TreeScanner.scan(level, type, pos);
		if (blocks.isEmpty()) {
			ModLog.LOGGER.warn("Skipped {} at {}: more than {} connected blocks", type.key(), pos, TreeScanner.MAX_BLOCKS);
			return;
		}
		if (store.isLoosePiece(type, blocks.keySet())) return;
		pending = new Pending(level, type, blocks, new HashSet<>(Set.of(pos.immutable())));
	}

	public void tick(Minecraft client) {
		if (pending == null) return;

		if (client.level != pending.level || ++ticksSinceHit > GIVE_UP_TICKS) {
			pending = null;
		} else if (pending.hits.stream().anyMatch(this::isBroken)) {
			TreeStore.Result result = store.add(pending.type, pending.blocks);
			report(client, result);
			pending = null;
		}
	}

	private boolean isBroken(BlockPos pos) {
		// An unloaded chunk reads as air, which would look like a broken block.
		return pending.level.isLoaded(pos) && !pending.type.contains(pending.level.getBlockState(pos).getBlock());
	}

	private void report(Minecraft client, TreeStore.Result result) {
		if (result == TreeStore.Result.ALREADY_KNOWN) return;

		String verb = result == TreeStore.Result.NEW ? "Logged" : "Updated";
		String message = verb + " " + pending.type.key() + " tree (scanned " + pending.blocks.size() + " blocks)";
		ModLog.LOGGER.info(message);
		client.player.sendOverlayMessage(Component.literal(message));
	}
}
