package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import ollie.highblock.core.Island;
import ollie.highblock.core.IslandDetector;
import ollie.highblock.core.highlight.HighlightColors;
import ollie.highblock.core.highlight.HighlightConfig;
import ollie.highblock.core.highlight.HighlightLayer;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Highlights every tree we know near me, whether or not it has grown back. Walls hide it. */
class TreeHighlighter {
	private static final int LOOK_EVERY_TICKS = 20;

	private final IslandDetector islands;
	private final TreeStore store;
	private final ForagingConfig settings;
	private final HighlightConfig look;
	private final Predicate<Tree> hasOwnColor;
	/** Built-in trees that really stand there. Without this we could be colouring air. */
	private final Set<Tree> seen = new HashSet<>();
	private int ticks;

	/** @param hasOwnColor whether another highlight colours this tree now */
	TreeHighlighter(IslandDetector islands, TreeStore store, ForagingConfig settings, HighlightConfig look, Predicate<Tree> hasOwnColor) {
		this.islands = islands;
		this.store = store;
		this.settings = settings;
		this.look = look;
		this.hasOwnColor = hasOwnColor;
	}

	/** Call every tick. Once we saw a tree standing, it counts until the game closes: every lobby has the same trees. */
	void tick(Level level) {
		Island island = islands.current();
		if (level == null || island == null || !settings.trees.highlight || ticks++ % LOOK_EVERY_TICKS != 0) return;
		for (Tree tree : store.trees()) {
			if (tree.type().island() == island && isUnseen(tree) && stands(level, tree)) seen.add(tree);
		}
	}

	private boolean isUnseen(Tree tree) {
		return store.isBuiltIn(tree) && !seen.contains(tree);
	}

	/** Half is enough, since someone may be chopping it. A chunk that isn't loaded reads as air. */
	private static boolean stands(Level level, Tree tree) {
		long standing = tree.blocks().keySet().stream().filter(pos -> tree.type().contains(level.getBlockState(pos).getBlock())).count();
		return standing * 2 >= tree.blocks().size();
	}

	void addTo(List<HighlightLayer> layers, Vec3 camera, int screenHeight) {
		Island island = islands.current();
		// This setting is only about drawing: trees are logged either way.
		if (island == null || !settings.trees.highlight) return;
		Map<TreeColor, List<Tree>> nearby = new EnumMap<>(TreeColor.class);
		for (Tree tree : store.trees()) {
			if (tree.type().island() != island || hasOwnColor.test(tree) || isUnseen(tree)) continue;
			int size = settings.trees.colourBySize ? tree.blocks().size() : Integer.MAX_VALUE;
			TreeColor color = tree.type().color(size);
			if (isNear(tree, settings.colors.of(color), camera)) nearby.computeIfAbsent(color, one -> new ArrayList<>()).add(tree);
		}
		nearby.forEach((color, trees) -> layers.add(new HighlightLayer(trees, trees.stream().map(Tree::outerFaces).toList(),
				look.style(settings.colors.of(color), screenHeight))));
	}

	/** Any one block will do for the distance: a tree is small compared to that. */
	private static boolean isNear(Tree tree, HighlightColors color, Vec3 camera) {
		BlockPos anyBlock = tree.outerFaces().getFirst().pos();
		return color.reaches(Vec3.atCenterOf(anyBlock), camera);
	}
}
