package ollie.highblock.features.foraging;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.ToIntBiFunction;

import ollie.highblock.core.Island;
import ollie.highblock.core.highlight.BlockFace;
import ollie.highblock.core.highlight.HighlightConfig;
import ollie.highblock.core.highlight.HighlightLayer;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** A border around the logs that a hit on the log I look at would take. Only on trees we know: buildings have the same logs. A guess: other hits may still be eating from the same tree. */
class SweepArea {
	private final SweepAreaConfig config;
	private final HighlightConfig look;
	private final BiFunction<TreeType, BlockPos, Tree> trees;
	private final ToIntBiFunction<TreeType, BlockPos> logs;
	private final BiFunction<TreeType, BlockPos, Set<BlockPos>> goingAlready;
	private List<BlockPos> area = List.of();
	private List<BlockFace> faces = List.of();

	/**
	 * @param trees        the tree a log belongs to, or null
	 * @param logs         how many a hit on this log takes
	 * @param goingAlready the logs of this tree that hits I already made will take
	 */
	SweepArea(SweepAreaConfig config, HighlightConfig look, BiFunction<TreeType, BlockPos, Tree> trees, ToIntBiFunction<TreeType, BlockPos> logs, BiFunction<TreeType, BlockPos, Set<BlockPos>> goingAlready) {
		this.config = config;
		this.look = look;
		this.trees = trees;
		this.logs = logs;
		this.goingAlready = goingAlready;
	}

	void tick(Minecraft client, Island island) {
		List<BlockPos> now = config.show && client.player != null && island != null ? find(client, client.level, island) : List.of();
		if (now.equals(area)) return;
		area = now;
		faces = BlockFace.outside(new HashSet<>(now));
	}

	private List<BlockPos> find(Minecraft client, Level level, Island island) {
		if (!client.player.getMainHandItem().is(ItemTags.AXES) || !(client.hitResult instanceof BlockHitResult at) || at.getType() != HitResult.Type.BLOCK) return List.of();
		BlockPos aim = at.getBlockPos().immutable();
		TreeType type = TreeType.of(island, level.getBlockState(aim).getBlock());
		Tree tree = type == null || !type.givesGifts() ? null : trees.apply(type, aim);
		if (tree == null) return List.of();
		Set<BlockPos> going = goingAlready.apply(type, aim);
		Block hit = level.getBlockState(aim).getBlock();
		return SweepSpread.from(aim, pos -> tree.blocks().containsKey(pos) && type.sweepsTogether(hit, level.getBlockState(pos).getBlock()) && !going.contains(pos), logs.applyAsInt(type, aim));
	}

	void addTo(List<HighlightLayer> layers, int screenHeight) {
		if (!area.isEmpty()) layers.add(new HighlightLayer(area, List.of(faces), look.style(config.color, screenHeight)));
	}

	/** For the game test. */
	List<BlockPos> area() {
		return area;
	}
}
