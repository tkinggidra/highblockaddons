package ollie.highblock.features.foraging;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import ollie.highblock.core.Island;
import ollie.highblock.core.highlight.Surface;
import ollie.highblock.core.pictures.Pictures;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Lets the logs of my trees look like another block, or like a picture of your own. Only the drawing changes: the block itself stays what it is, for
 * the game and for the rest of this mod. It goes through Fabric's own way to change models, which Sodium supports too.
 */
class LogLooks {
	/** One of the two is null. */
	private record Look(TreeType type, Block block, String picture) {
	}

	/** Some logs of a tree. Only helix has two kinds of wood. */
	record Part(TreeType type, boolean second) {
		/** @param block as in trees.json */
		static Part of(TreeType type, String block) {
			return new Part(type, type == TreeType.HELIX && block.contains("mangrove"));
		}
	}

	/** What to draw instead of a log. */
	private record Drawn(BlockStateModel model, BlockState state) {
	}

	private final ForagingConfig.LooksPage settings;
	private final Pictures pictures;
	/** What to draw where. The game builds chunks on other threads, so this map is replaced and never changed. */
	private volatile Map<BlockPos, Look> looks = Map.of();
	private Object shownFor = List.of(Map.of(), List.of());
	private ClientLevel shownIn;

	LogLooks(ForagingConfig.LooksPage settings, Pictures pictures) {
		this.settings = settings;
		this.pictures = pictures;
		ModelLoadingPlugin.register(plugin -> plugin.modifyBlockModelAfterBake().register((model, context) ->
				isLog(context.state().getBlock()) ? new LookModel(model) : model));
	}

	private static boolean isLog(Block block) {
		for (TreeType type : TreeType.values()) {
			if (type.contains(block)) return true;
		}
		return false;
	}

	/** Call every tick. Does nothing until a setting, the island or a tree changes. */
	void tick(ClientLevel level, Island island, List<Tree> trees) {
		Map<Part, Look> chosen = new HashMap<>();
		if (settings.show && island != null) {
			for (TreeType type : TreeType.values()) {
				for (boolean second : type == TreeType.HELIX ? new boolean[] {false, true} : new boolean[] {false}) {
					Look look = type.island() == island ? choose(type, settings.name(type, second)) : null;
					if (look != null) chosen.put(new Part(type, second), look);
				}
			}
		}
		List<Tree> changed = chosen.isEmpty() ? List.of() : trees.stream().filter(tree -> chosen.keySet().stream().anyMatch(part -> part.type() == tree.type())).toList();
		Object now = List.of(chosen, changed);
		if (level == shownIn && now.equals(shownFor)) return;
		shownIn = level;
		shownFor = now;

		Map<BlockPos, Look> before = looks;
		Map<BlockPos, Look> after = new HashMap<>();
		for (Tree tree : changed) {
			tree.blocks().forEach((pos, block) -> {
				Look look = chosen.get(Part.of(tree.type(), block));
				if (look != null) after.put(pos, look);
			});
		}
		looks = after;
		if (level != null) drawAgain(level, before, after);
	}

	/** One of your own pictures, or else a block. Null for the normal look. */
	private Look choose(TreeType type, String name) {
		// MovingLogs draws the rest. This shows from far away, and for a moment when a log goes.
		if (Surface.Moving.find(name) != null) return new Look(type, Blocks.COAL_BLOCK, null);
		String picture = pictures.find(name);
		if (picture != null) return new Look(type, null, picture);
		Block block = find(name);
		return block == null ? null : new Look(type, block, null);
	}

	/** Only the parts of the world where a log looks different now. */
	private static void drawAgain(ClientLevel level, Map<BlockPos, Look> before, Map<BlockPos, Look> after) {
		Set<BlockPos> all = new HashSet<>(before.keySet());
		all.addAll(after.keySet());
		Set<SectionPos> sections = new HashSet<>();
		for (BlockPos pos : all) {
			Look old = before.get(pos);
			if (old == null || !old.equals(after.get(pos))) sections.add(SectionPos.of(pos));
		}
		sections.forEach(section -> level.setSectionDirtyWithNeighbors(section.x(), section.y(), section.z()));
	}

	/**
	 * The block for a name such as "cherry_log" or "Cherry Log". Null if there is none, or if it isn't a full block: the
	 * game doesn't draw what is behind a log, so there would be holes in the world.
	 */
	static Block find(String name) {
		if (name == null || name.isBlank()) return null;
		Identifier id = Identifier.tryParse(name.strip().toLowerCase(Locale.ROOT).replace(' ', '_'));
		Block block = id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
		if (block == null) return null;
		BlockState state = block.defaultBlockState();
		return state.isSolidRender() && state.getRenderShape() == RenderShape.MODEL ? block : null;
	}

	private Look at(BlockPos pos, BlockState state) {
		Look look = looks.get(pos);
		return look != null && look.type().contains(state.getBlock()) ? look : null;
	}

	/** The block that is drawn here instead, or null. */
	BlockState lookOf(BlockPos pos, BlockState state) {
		Look look = at(pos, state);
		if (look == null || look.block() == null) return null;
		BlockState drawn = look.block().defaultBlockState();
		// A log that lies on its side keeps lying on its side.
		if (drawn.hasProperty(BlockStateProperties.AXIS)) drawn = drawn.setValue(BlockStateProperties.AXIS, axis(state));
		return drawn == state ? null : drawn;
	}

	/** The picture that is drawn here instead, or null. */
	String pictureOf(BlockPos pos, BlockState state) {
		Look look = at(pos, state);
		return look == null ? null : look.picture();
	}

	private static Direction.Axis axis(BlockState state) {
		return state.getValueOrElse(BlockStateProperties.AXIS, Direction.Axis.Y);
	}

	/** Null to draw the block as it is. */
	private Drawn drawn(BlockPos pos, BlockState state) {
		String picture = pictureOf(pos, state);
		if (picture != null) {
			BlockStateModel model = pictures.model(picture, axis(state));
			return model == null ? null : new Drawn(model, state);
		}
		BlockState look = lookOf(pos, state);
		return look == null ? null : new Drawn(Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(look), look);
	}

	private class LookModel extends WrapperBlockStateModel {
		private LookModel(BlockStateModel model) {
			super(model);
		}

		@Override
		public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cullTest) {
			Drawn look = drawn(pos, state);
			if (look == null) super.emitQuads(emitter, level, pos, state, random, cullTest);
			else look.model().emitQuads(emitter, level, pos, look.state(), random, cullTest);
		}

		@Override
		public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
			Drawn look = drawn(pos, state);
			return look == null ? super.createGeometryKey(level, pos, state, random) : look.model().createGeometryKey(level, pos, look.state(), random);
		}

		@Override
		public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
			Drawn look = drawn(pos, state);
			return look == null ? super.particleMaterial(level, pos, state) : look.model().particleMaterial(level, pos, look.state());
		}

		@Override
		public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
			Drawn look = drawn(pos, state);
			return look == null ? super.materialFlags(level, pos, state, random) : look.model().materialFlags(level, pos, look.state(), random);
		}

		@Override
		public boolean hasMaterialFlag(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, int flag) {
			Drawn look = drawn(pos, state);
			return look == null ? super.hasMaterialFlag(level, pos, state, random, flag) : look.model().hasMaterialFlag(level, pos, look.state(), random, flag);
		}
	}
}
