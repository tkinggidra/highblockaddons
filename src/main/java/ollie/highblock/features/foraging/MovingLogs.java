package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ollie.highblock.core.Island;
import ollie.highblock.core.highlight.BlockFace;
import ollie.highblock.core.highlight.Surface;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Logs that look like the void or a galaxy. Only the trees near me: from far away they are black, see LogLooks. */
class MovingLogs {
	private static final double RANGE = 64;
	private static final int LOOK_EVERY_TICKS = 2;

	/** @param standing the logs that it was made for */
	private record Shown(Set<BlockPos> standing, Map<Surface.Moving, List<BlockFace>> faces) {
	}

	private final ForagingConfig.LooksPage settings;
	private Map<Tree, Shown> shown = Map.of();
	private int ticks;

	MovingLogs(ForagingConfig.LooksPage settings) {
		this.settings = settings;
	}

	void tick(Level level, Island island, List<Tree> trees, Vec3 me) {
		if (ticks++ % LOOK_EVERY_TICKS != 0) return;
		Map<LogLooks.Part, Surface.Moving> chosen = new HashMap<>();
		if (level != null && island != null && settings.show) {
			for (TreeType type : TreeType.values()) {
				for (boolean second : new boolean[] {false, true}) {
					Surface.Moving look = type.island() == island && (type == TreeType.HELIX || !second) ? Surface.Moving.find(settings.name(type, second)) : null;
					if (look != null) chosen.put(new LogLooks.Part(type, second), look);
				}
			}
		}
		Map<Tree, Shown> now = new HashMap<>();
		if (!chosen.isEmpty()) {
			for (Tree tree : trees) {
				if (tree.type().island() != island || tree.trunk().distanceTo(me) > RANGE) continue;
				Map<BlockPos, Surface.Moving> looks = new HashMap<>();
				tree.blocks().forEach((pos, block) -> {
					Surface.Moving look = chosen.get(LogLooks.Part.of(tree.type(), block));
					if (look != null && tree.type().contains(level.getBlockState(pos).getBlock())) looks.put(pos, look);
				});
				Shown before = shown.get(tree);
				boolean same = before != null && before.standing().equals(looks.keySet()) && looks.entrySet().stream().allMatch(one -> before.faces().containsKey(one.getValue()));
				now.put(tree, same ? before : new Shown(new HashSet<>(looks.keySet()), faces(level, tree, looks)));
			}
		}
		shown = now;
	}

	/** Not between two logs of the tree: nobody can see that. */
	private static Map<Surface.Moving, List<BlockFace>> faces(Level level, Tree tree, Map<BlockPos, Surface.Moving> looks) {
		Map<Surface.Moving, List<BlockFace>> faces = new EnumMap<>(Surface.Moving.class);
		for (BlockFace face : BlockFace.outside(looks.keySet())) {
			if (tree.type().contains(level.getBlockState(face.pos().relative(face.side())).getBlock())) continue;
			faces.computeIfAbsent(looks.get(face.pos()), look -> new ArrayList<>()).add(face);
		}
		return faces;
	}

	void draw(LevelRenderContext context) {
		for (Shown tree : shown.values()) tree.faces().forEach((look, faces) -> Surface.draw(context, faces, look));
	}

	/** For the game test. */
	int trees() {
		return (int) shown.values().stream().filter(tree -> !tree.standing().isEmpty()).count();
	}
}
