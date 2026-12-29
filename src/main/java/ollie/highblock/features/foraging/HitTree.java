package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import ollie.highblock.core.Moment;

import net.minecraft.core.BlockPos;

/**
 * A tree I have hit, kept until its gift arrives. There are often several at once: I can move on to the next tree
 * while sweep or Timber finishes this one, or leave it half cut and still get its gift much later.
 */
public class HitTree {
	private final TreeType type;
	private final BlockPos firstHitBlock;
	private final Moment firstHit;
	private final Set<BlockPos> standing;
	private final Set<BlockPos> allBlocks;
	private final List<SweepDetails> sweeps = new ArrayList<>();
	private int attacks = 1;
	private boolean timber;

	private Moment lastHit;
	private int leftAtLastHit;
	/** I hit another tree after this one. Coming back after that makes it interrupted. */
	private boolean movedOn;
	private boolean interrupted;

	private int left;
	private int fewestLeft;
	private int leftBeforeGone;
	private Moment lastChange;
	private Moment goneAt;
	private boolean regrown;
	private boolean maybeFinished;

	/**
	 * @param standing  the blocks that were there at the first hit
	 * @param allBlocks those, plus the ones we know from trees.json that were already gone
	 */
	public HitTree(TreeType type, BlockPos firstHitBlock, Moment firstHit, Set<BlockPos> standing, Set<BlockPos> allBlocks) {
		this.type = type;
		this.firstHitBlock = firstHitBlock;
		this.firstHit = firstHit;
		this.standing = Set.copyOf(standing);
		this.allBlocks = Set.copyOf(allBlocks);
		this.lastHit = firstHit;
		this.lastChange = firstHit;
		this.left = standing.size();
		this.fewestLeft = left;
		this.leftAtLastHit = left;
	}

	/** @param blocksLeft how many of the standing blocks are still there */
	public void hitAgain(Moment now, int blocksLeft) {
		attacks++;
		lastHit = now;
		lastChange = now;
		leftAtLastHit = blocksLeft;
		if (movedOn) interrupted = true;
	}

	public void hitOtherTree() {
		movedOn = true;
	}

	/** Call every tick. This is how we know when the tree is gone, also when something else than my hits finishes it. */
	public void update(int blocksLeft, Moment now) {
		// Once gone it stays gone: if blocks come back, that is the next tree growing.
		if (isOver()) return;

		// Whole again after losing a good part of it: a half-cut tree that grew back. The game can also put back a
		// single block when the server disagrees that it broke, so losing just a few doesn't count.
		if (blocksLeft == standing.size() && fewestLeft < 0.9 * standing.size()) {
			regrown = true;
			return;
		}
		if (blocksLeft < left) lastChange = now;
		if (blocksLeft == 0) {
			goneAt = now;
			leftBeforeGone = left;
		}
		left = blocksLeft;
		fewestLeft = Math.min(fewestLeft, left);
	}

	/** Whether this tree is gone or has grown back. Hitting it again then starts a new chop. */
	public boolean isOver() {
		return goneAt != null || regrown;
	}

	/**
	 * How much of the tree was cut, in percent, to compare with the gift. If the rest vanished all at once, those
	 * blocks weren't cut, so they don't count.
	 */
	public double percentCut() {
		int notCut = goneAt != null ? leftBeforeGone : fewestLeft;
		return 100.0 * (standing.size() - notCut) / allBlocks.size();
	}

	/** The blocks that were still there when we last looked. */
	public int left() {
		return left;
	}

	/** An earlier gift could have been for this tree, but we gave it to another one. */
	public void markMaybeFinished() {
		maybeFinished = true;
	}

	public void addSweep(SweepDetails details) {
		sweeps.add(details);
	}

	/** The Timber message came: the rest of the tree falls by itself. */
	public void markTimber() {
		timber = true;
	}

	public boolean timber() {
		return timber;
	}

	public boolean contains(BlockPos pos) {
		return allBlocks.contains(pos);
	}

	public TreeType type() {
		return type;
	}

	public BlockPos firstHitBlock() {
		return firstHitBlock;
	}

	public Moment firstHit() {
		return firstHit;
	}

	public Moment lastHit() {
		return lastHit;
	}

	/** How many blocks were left when I hit it for the last time, so what was finished without me. */
	public int leftAtLastHit() {
		return leftAtLastHit;
	}

	/** My last hit, or the last time it lost blocks. */
	public Moment lastChange() {
		return lastChange;
	}

	/** When the last block went, or null if some are still there. */
	public Moment goneAt() {
		return goneAt;
	}

	public boolean interrupted() {
		return interrupted;
	}

	public boolean maybeFinished() {
		return maybeFinished;
	}

	public Set<BlockPos> standing() {
		return standing;
	}

	public List<SweepDetails> sweeps() {
		return sweeps;
	}

	public int attacks() {
		return attacks;
	}
}
