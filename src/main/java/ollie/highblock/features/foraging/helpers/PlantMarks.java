package ollie.highblock.features.foraging.helpers;

import java.util.List;
import java.util.Set;

import ollie.highblock.core.Island;
import ollie.highblock.core.highlight.BlockFace;
import ollie.highblock.core.highlight.HighlightColors;
import ollie.highblock.core.highlight.HighlightConfig;
import ollie.highblock.core.highlight.HighlightLayer;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Marks the plants that are worth picking up on the way. */
class PlantMarks {
	private enum Plant {
		SEA_LUMIES(Island.MOONGLADE_MARSH, Blocks.SEA_PICKLE),
		LUSHLILAC(Island.MOONGLADE_MARSH, Blocks.FLOWERING_AZALEA),
		VEILSHROOM(Island.TORRHUS_CANYON, Blocks.CRIMSON_FUNGUS);

		private final Island island;
		private final Block block;

		Plant(Island island, Block block) {
			this.island = island;
			this.block = block;
		}
	}

	/** So a layer is only built again when something changed. */
	private record Key(Plant plant, Set<BlockPos> places) {
	}

	private final HelpersConfig config;
	private final HighlightConfig look;
	private final BlockFinder finder = new BlockFinder(this::isWanted);
	private Island island;
	private int least;
	private int version = -1;
	private List<Key> shown = List.of();
	private List<List<List<BlockFace>>> shapes = List.of();

	PlantMarks(HelpersConfig config, HighlightConfig look) {
		this.config = config;
		this.look = look;
	}

	private boolean isOn(Plant plant) {
		return plant.island == island && switch (plant) {
			case SEA_LUMIES -> config.seaLumies;
			case LUSHLILAC -> config.lushlilac;
			case VEILSHROOM -> config.veilshrooms;
		};
	}

	private HighlightColors lookOf(Plant plant) {
		return switch (plant) {
			case SEA_LUMIES -> config.lumiesLook;
			case LUSHLILAC -> config.lilacLook;
			case VEILSHROOM -> config.veilshroomLook;
		};
	}

	private boolean isWanted(BlockState state) {
		for (Plant plant : Plant.values()) {
			if (state.is(plant.block) && isOn(plant)) return plant != Plant.SEA_LUMIES || state.getValue(SeaPickleBlock.PICKLES) >= least;
		}
		return false;
	}

	/** @param now the island I'm on, or null */
	void tick(Level level, Island now, BlockPos me) {
		if (now != island || least != config.seaLumiesCount) finder.clear();
		island = now;
		least = config.seaLumiesCount;
		if (level != null && island != null) finder.tick(level, me);
		else finder.clear();
		if (finder.version() == version) return;
		version = finder.version();
		var all = finder.all();
		shown = java.util.Arrays.stream(Plant.values()).map(plant -> new Key(plant, all.entrySet().stream()
				.filter(entry -> entry.getValue().is(plant.block)).map(java.util.Map.Entry::getKey).collect(java.util.stream.Collectors.toUnmodifiableSet())))
				.filter(key -> !key.places().isEmpty()).toList();
		shapes = shown.stream().map(key -> key.places().stream().map(pos -> BlockFace.outside(Set.of(pos))).toList()).toList();
	}

	void addTo(List<HighlightLayer> layers, Vec3 camera, int screenHeight) {
		for (int i = 0; i < shown.size(); i++) {
			Key key = shown.get(i);
			if (!isOn(key.plant())) continue;
			HighlightColors color = lookOf(key.plant());
			List<List<BlockFace>> near = shapes.get(i).stream().filter(one -> color.reaches(Vec3.atCenterOf(one.getFirst().pos()), camera)).toList();
			if (!near.isEmpty()) layers.add(new HighlightLayer(near, near, look.style(color, screenHeight)));
		}
	}

	/** For the game test. */
	Set<BlockPos> places() {
		return shown.stream().filter(key -> isOn(key.plant())).flatMap(key -> key.places().stream()).collect(java.util.stream.Collectors.toSet());
	}
}
