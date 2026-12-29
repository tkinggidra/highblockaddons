package ollie.highblock.core.pictures;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.function.Consumer;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.math.Quadrant;
import com.mojang.serialization.MapCodec;

import ollie.highblock.core.ModLog;

import net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.UnbakedExtraModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSources;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;

/**
 * Your own pictures as blocks. The game puts all block textures on one big sheet when it loads its resource packs, and
 * assets/minecraft/atlases/blocks.json in this mod adds this class to the places it takes them from. So the pictures
 * don't need a resource pack, and no other pack changes.
 *
 * <p>Nothing here may throw while the game loads: it would switch off all resource packs.
 */
public class Pictures implements SpriteSource {
	private static final Identifier MODEL = Identifier.fromNamespaceAndPath("highblock", "block/picture");
	private static final int MOST_BYTES = 32 << 20;
	private static final int MOST_PIXELS = 4096 * 4096;

	private final PictureFolder folder;
	private final MapCodec<Pictures> codec = MapCodec.unit(this);
	private final Map<String, ExtraModelKey<BlockStateModel>> models = new ConcurrentHashMap<>();
	/** What went wrong or was changed the last time, in words for the player. */
	private final Set<String> notes = new ConcurrentSkipListSet<>();
	/** The names that loaded. The game loads on many threads. */
	private final Set<String> loaded = new ConcurrentSkipListSet<>();

	public Pictures(Path folder) {
		this.folder = new PictureFolder(folder);
	}

	/** Call once, when the game starts. */
	public void register() {
		SpriteSources.ID_MAPPER.put(Identifier.fromNamespaceAndPath("highblock", "pictures"), codec);
		ModelLoadingPlugin.register(this::addModels);
	}

	@Override
	public MapCodec<Pictures> codec() {
		return codec;
	}

	/** The game asks for the pictures: at the start, and each time the resource packs load. */
	@Override
	public void run(ResourceManager resources, Output output) {
		notes.clear();
		loaded.clear();
		folder.files(notes::add).forEach((name, file) -> output.add(sprite(name), loader -> load(name, file)));
	}

	private static Identifier sprite(String name) {
		return Identifier.fromNamespaceAndPath("highblock", "picture/" + name);
	}

	/** Null if it can't be used. */
	private SpriteContents load(String name, Path file) {
		try {
			SpriteContents contents = read(name, file);
			loaded.add(name);
			return contents;
		} catch (IOException | RuntimeException | OutOfMemoryError e) {
			notes.add(file.getFileName() + ": " + (e.getMessage() == null ? "could not be read" : e.getMessage()));
			ModLog.LOGGER.warn("Skipped the picture {}", file, e);
			return null;
		}
	}

	private SpriteContents read(String name, Path file) throws IOException {
		if (Files.size(file) > MOST_BYTES) throw new IOException("the file is too big");
		byte[] bytes = Files.readAllBytes(file);
		checkSize(bytes);
		Optional<AnimationMetadataSection> animation = animation(file);
		Picture picture;
		try (NativeImage image = NativeImage.read(bytes)) {
			picture = new Picture(image.getWidth(), image.getHeight(), image.getPixels());
		}
		if (animation.isPresent()) {
			boolean otherFrames = animation.get().frameWidth().orElse(picture.width()) != picture.width()
					|| animation.get().frameHeight().orElse(picture.width()) != picture.width();
			if (otherFrames || picture.height() % picture.width() != 0) throw new IOException("the frames of an animation must be square and below each other");
		} else if (picture.width() != picture.height()) {
			notes.add(file.getFileName() + ": not square, so only the middle is used");
		}
		Picture ready = picture.forBlock(animation.isPresent());
		NativeImage image = new NativeImage(ready.width(), ready.height(), false);
		for (int i = 0; i < ready.pixels().length; i++) image.setPixel(i % ready.width(), i / ready.width(), ready.pixels()[i]);
		// The frames may have a new size now, so the game has to work it out again.
		Optional<AnimationMetadataSection> frames = animation.map(old ->
				new AnimationMetadataSection(old.frames(), Optional.empty(), Optional.empty(), old.defaultFrameTime(), old.interpolatedFrames()));
		return new SpriteContents(sprite(name), new FrameSize(ready.width(), ready.width()), image, frames, List.of(), Optional.empty());
	}

	/** Reads the size from the start of the file, before the whole picture takes up memory. */
	static void checkSize(byte[] png) throws IOException {
		if (png.length < 24 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') throw new IOException("not a real PNG file");
		long width = number(png, 16);
		long height = number(png, 20);
		if (width < 1 || height < 1 || width * height > MOST_PIXELS) throw new IOException("the picture is too big, " + width + "x" + height);
	}

	private static long number(byte[] bytes, int at) {
		return (bytes[at] & 255L) << 24 | (bytes[at + 1] & 255L) << 16 | (bytes[at + 2] & 255L) << 8 | bytes[at + 3] & 255L;
	}

	/** From "name.png.mcmeta", the same file that resource packs use. */
	private static Optional<AnimationMetadataSection> animation(Path file) throws IOException {
		Path meta = file.resolveSibling(file.getFileName() + ".mcmeta");
		if (!Files.isRegularFile(meta)) return Optional.empty();
		try (InputStream stream = Files.newInputStream(meta)) {
			return ResourceMetadata.fromJsonStream(stream).getSection(AnimationMetadataSection.TYPE);
		} catch (RuntimeException e) {
			throw new IOException("could not read " + meta.getFileName(), e);
		}
	}

	private void addModels(ModelLoadingPlugin.Context context) {
		Map<String, Path> files = folder.files(problem -> { });
		for (String name : files.keySet()) {
			if (PictureFolder.isTop(name, files)) continue;
			boolean hasTop = files.containsKey(name + PictureFolder.TOP);
			for (Direction.Axis axis : Direction.Axis.values()) context.addModel(key(name, axis), new PictureModel(name, hasTop, axis));
		}
	}

	private ExtraModelKey<BlockStateModel> key(String name, Direction.Axis axis) {
		return models.computeIfAbsent(name + " " + axis, id -> ExtraModelKey.create(() -> id));
	}

	/** The name to use for what someone typed, or null if there is no such picture. */
	public String find(String typed) {
		String name = typed == null ? "" : PictureFolder.clean(typed);
		return loaded.contains(name) ? name : null;
	}

	/** The picture itself, for a name from find(). */
	public TextureAtlasSprite onSheet(String name) {
		return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(sprite(name));
	}

	/** Null while the game is still loading it. */
	public BlockStateModel model(String name, Direction.Axis axis) {
		return Minecraft.getInstance().getModelManager().getModel(key(name, axis));
	}

	/** Loads the folder again, together with all resource packs. Gives what to tell the player, once it is done. */
	public void reload(Consumer<List<String>> done) {
		createFolder();
		Minecraft.getInstance().reloadResourcePacks().thenRun(() -> done.accept(report()));
	}

	public void openFolder() {
		createFolder();
		Blaze3D.openPath(folder.path());
	}

	private void createFolder() {
		try {
			Files.createDirectories(folder.path());
		} catch (IOException e) {
			ModLog.LOGGER.warn("Could not make the folder {}", folder.path(), e);
		}
	}

	private List<String> report() {
		List<String> lines = new ArrayList<>();
		lines.add(loaded.isEmpty() ? "No pictures found" : "Pictures: " + String.join(", ", loaded));
		lines.addAll(notes);
		return lines;
	}

	/** A full block with the picture on its sides. Only turned if there is another one for the ends. */
	private record PictureModel(String name, boolean hasTop, Direction.Axis axis) implements UnbakedExtraModel<BlockStateModel> {
		@Override
		public void resolveDependencies(Resolver resolver) {
			resolver.markDependency(MODEL);
		}

		@Override
		public BlockStateModel bake(ModelBaker baker) {
			ResolvedModel cube = baker.getModel(MODEL);
			TextureSlots textures = new TextureSlots.Resolver()
					.addLast(new TextureSlots.Data.Builder()
							.addTexture("side", new Material(sprite(name)))
							.addTexture("end", new Material(sprite(hasTop ? name + PictureFolder.TOP : name)))
							.build())
					.addLast(cube.wrapped().textureSlots())
					.resolve(cube);
			BlockModelRotation turned = !hasTop ? BlockModelRotation.IDENTITY : switch (axis) {
				case X -> BlockModelRotation.get(Quadrant.fromXYAngles(Quadrant.R90, Quadrant.R90));
				case Y -> BlockModelRotation.IDENTITY;
				case Z -> BlockModelRotation.get(Quadrant.fromXYAngles(Quadrant.R90, Quadrant.R0));
			};
			// Not cube.bakeTopGeometry(...): that remembers its first result, so every picture would look like the first one.
			QuadCollection sides = cube.getTopGeometry().bake(textures, baker, turned, cube);
			return new SingleVariant(new SimpleModelWrapper(sides, true, ResolvedModel.resolveParticleMaterial(textures, baker, cube)));
		}
	}
}
