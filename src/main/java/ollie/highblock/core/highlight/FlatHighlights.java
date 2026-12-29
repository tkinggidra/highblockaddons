package ollie.highblock.core.highlight;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;

/**
 * Draws each layer in a few steps, a bit like the game draws glowing entities:
 * <ol>
 * <li>The whole shape on an empty picture, "shape". Each shape has its own number there, so we can tell where one ends.
 * <li>Only what I can see of it on a second one, "seen": the world's own depth says what is in front. Water and glass don't count.
 * <li>smooth.fsh turns those two into the part that I can see, without specks and holes. So where something is in front, the
 * outline follows that.
 * <li>Then highlight.fsh goes over the screen once. Every pixel that is seen gets the tint, or the outline if the shape ends
 * within a few pixels. Since that is per pixel, sides and blocks can't add up, and the outline is equally wide everywhere.
 * </ol>
 */
class FlatHighlights {
	/** Makes the blocks a tiny bit bigger, so they are in front of the real ones. They overlap, but in these pictures that doesn't show. */
	private static final float GROW = 0.003f;

	private static final RenderPipeline SHAPE = mask("shape", DepthStencilState.DEFAULT);
	private static final RenderPipeline SEEN = mask("seen", new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false));
	private static final RenderPipeline SMOOTH = wholeScreen("smooth", ColorTargetState.DEFAULT);
	private static final RenderPipeline ON_SCREEN = wholeScreen("highlight", new ColorTargetState(BlendFunction.TRANSLUCENT));

	private static final RenderPipeline LINE = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
			.withLocation(id("pipeline/line"))
			.withVertexShader(id("core/line"))
			.withFragmentShader(id("core/line"))
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withCull(false)
			.build();

	/** What we sent to the graphics card for one layer. The corners are relative to the origin. */
	private record Mesh(Object key, BlockPos origin, GpuBuffer corners, int indices) {
	}

	private final List<Mesh> meshes = new ArrayList<>();
	private final SolidDepth solid = new SolidDepth();
	private RenderTarget shape;
	private RenderTarget seen;
	/** Between the two steps of smooth.fsh, and what it makes. */
	private RenderTarget counted;
	private RenderTarget part;
	private FeatureRenderDispatcher textDrawer;
	private final SubmitNodeStorage textStorage = new SubmitNodeStorage();
	private RenderBuffers textBuffers;

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("highblock", path);
	}

	private static RenderPipeline mask(String name, DepthStencilState depth) {
		return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
				.withLocation(id("pipeline/highlight_" + name))
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withVertexShader("core/position_color")
				.withFragmentShader("core/position_color")
				.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.withColorTargetState(ColorTargetState.DEFAULT)
				.withDepthStencilState(depth)
				.withCull(false)
				.build();
	}

	private static RenderPipeline wholeScreen(String name, ColorTargetState colors) {
		return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
				.withLocation(id("pipeline/" + name))
				.withVertexShader("core/screenquad")
				.withFragmentShader(id("core/" + name))
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withBindGroupLayout(BindGroupLayout.builder().withUniform("Shape", UniformType.COMBINED_IMAGE_SAMPLER)
						.withUniform("Seen", UniformType.COMBINED_IMAGE_SAMPLER).build())
				.withColorTargetState(colors)
				.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				.build();
	}

	private static RenderTarget picture(String name, RenderTarget screen) {
		return new TextureTarget("HighBlock " + name, screen.width, screen.height, GpuFormat.RGBA8_UNORM, null);
	}

	/** Call when everything solid is drawn, but no water or glass yet. */
	void keepSolidDepth() {
		solid.keep();
	}

	/** @param reach how far smooth.fsh looks around each pixel, in pixels */
	void draw(List<HighlightLayer> layers, Vec3 camera, int reach) {
		while (meshes.size() > layers.size()) free(meshes.removeLast());
		if (layers.isEmpty()) return;
		RenderTarget screen = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (shape == null) {
			shape = new TextureTarget("HighBlock shape", screen.width, screen.height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
			seen = picture("seen", screen);
			counted = picture("counted", screen);
			part = picture("part", screen);
		} else if (shape.width != screen.width || shape.height != screen.height) {
			for (RenderTarget picture : List.of(shape, seen, counted, part)) picture.resize(screen.width, screen.height);
		}
		GpuTextureView world = solid.use(screen);
		for (int i = 0; i < layers.size(); i++) {
			HighlightLayer layer = layers.get(i);
			Mesh mesh = i < meshes.size() ? meshes.get(i) : null;
			if (mesh == null || !mesh.key().equals(layer.key())) {
				if (mesh != null) free(mesh);
				Mesh made = build(layer);
				if (mesh == null) meshes.add(made);
				else meshes.set(i, made);
				mesh = made;
			}
			if (mesh.indices() == 0) continue;
			Matrix4f view = RenderSystem.getModelViewMatrixCopy().translate((float) (mesh.origin().getX() - camera.x),
					(float) (mesh.origin().getY() - camera.y), (float) (mesh.origin().getZ() - camera.z));
			GpuBufferSlice place = RenderSystem.getDynamicUniforms().writeTransform(view);
			drawMask(mesh, SHAPE, place, shape.getColorTextureView(), shape.getDepthTextureView(), OptionalDouble.of(RenderSystem.DEFAULT_DEPTH_CLEAR_VALUE));
			if (layer.style().throughWalls()) {
				overWholeScreen(ON_SCREEN, styleNumbers(layer.style()), shape, shape, screen);
				continue;
			}
			drawMask(mesh, SEEN, place, seen.getColorTextureView(), world, OptionalDouble.empty());
			overWholeScreen(SMOOTH, smoothNumbers(false, reach), shape, seen, counted);
			overWholeScreen(SMOOTH, smoothNumbers(true, reach), shape, counted, part);
			overWholeScreen(ON_SCREEN, styleNumbers(layer.style()), part, seen, screen);
		}
	}

	/** In front of everything that is drawn already. */
	void drawLine(GuideLine line, Vec3 camera) {
		Matrix4f view = RenderSystem.getModelViewMatrixCopy().translate((float) (line.to().x - camera.x), (float) (line.to().y - camera.y), (float) (line.to().z - camera.z));
		GpuBufferSlice numbers = RenderSystem.getDynamicUniforms().writeTransform(view, ARGB.vector4fFromARGB32(line.color()), new Vector3f(),
				new Matrix4f().setColumn(0, new Vector4f(line.width(), 0, 0, 0)));
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "HighBlock line",
				Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView(), Optional.empty())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(LINE));
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", numbers);
			pass.draw(6, 1, 0, 0);
		}
	}

	private static void drawMask(Mesh mesh, RenderPipeline pipeline, GpuBufferSlice place, GpuTextureView onto, GpuTextureView depth, OptionalDouble clearDepth) {
		Optional<Vector4fc> empty = Optional.of(new Vector4f(0, 0, 0, 0));
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "HighBlock highlight mask", onto, empty, depth, clearDepth)) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", place);
			RenderSystem.AutoStorageIndexBuffer order = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
			pass.setVertexBuffer(0, mesh.corners().slice());
			pass.setIndexBuffer(order.getBuffer(mesh.indices()), order.type());
			pass.drawIndexed(mesh.indices(), 1, 0, 0, 0);
		}
	}

	/** The game already has a block of numbers for every draw call. We use its colour and a matrix for ours; see the .fsh files. */
	private static GpuBufferSlice smoothNumbers(boolean second, int reach) {
		return RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(), new Vector4f(second ? 1 : 0, reach, 0, 0), new Vector3f(), new Matrix4f());
	}

	private static GpuBufferSlice styleNumbers(HighlightStyle style) {
		return RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(),
				ARGB.vector4fFromARGB32(style.fill()), new Vector3f(),
				new Matrix4f().setColumn(0, ARGB.vector4fFromARGB32(style.edge())).setColumn(1, new Vector4f(style.width(), style.glow(), 0, 0)));
	}

	private static void overWholeScreen(RenderPipeline pipeline, GpuBufferSlice numbers, RenderTarget shape, RenderTarget seen, RenderTarget onto) {
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "HighBlock highlight", onto.getColorTextureView(), Optional.empty())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", numbers);
			pass.setUniform("Shape", shape.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			pass.setUniform("Seen", seen.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			pass.draw(3, 1, 0, 0);
		}
	}

	private static Mesh build(HighlightLayer layer) {
		int faces = layer.shapes().stream().mapToInt(List::size).sum();
		if (faces == 0) return new Mesh(layer.key(), BlockPos.ZERO, null, 0);
		BlockPos origin = layer.shapes().stream().filter(shape -> !shape.isEmpty()).findFirst().orElseThrow().getFirst().pos();
		try (ByteBufferBuilder memory = ByteBufferBuilder.exactlySized(faces * 4 * DefaultVertexFormat.POSITION_COLOR.getVertexSize())) {
			BufferBuilder buffer = new BufferBuilder(memory, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
			int number = 0;
			for (List<BlockFace> shape : layer.shapes()) {
				int color = ARGB.color(number++ % 255 + 1, 0xFFFFFF); // 0 is for nothing.
				for (BlockFace face : shape) {
					for (int[] corner : FaceCorners.of(face.side())) {
						buffer.addVertex(face.pos().getX() - origin.getX() + grown(corner[0]), face.pos().getY() - origin.getY() + grown(corner[1]),
								face.pos().getZ() - origin.getZ() + grown(corner[2])).setColor(color);
					}
				}
			}
			try (MeshData data = buffer.buildOrThrow()) {
				return new Mesh(layer.key(), origin, RenderSystem.getDevice().createBuffer(() -> "HighBlock highlight", GpuBuffer.USAGE_VERTEX, data.vertexBuffer()), faces * 6);
			}
		}
	}

	private static float grown(int corner) {
		return corner == 0 ? -GROW : 1 + GROW;
	}

	private static void free(Mesh mesh) {
		if (mesh.corners() != null) mesh.corners().close();
	}

	/** The game has drawn its own text by now, so ours gets a round of its own to be on top of the highlights. */
	void drawTexts(Consumer<SubmitNodeCollector> texts) {
		texts.accept(textStorage);
		if (textStorage.seeThrough().isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		if (textDrawer == null) {
			textBuffers = new RenderBuffers(1);
			textDrawer = new FeatureRenderDispatcher(textBuffers, client.getModelManager(), client.getAtlasManager(), client.font, client.gameRenderer.gameRenderState());
		}
		try (FeatureRenderDispatcher.PreparedFrame frame = textDrawer.prepareFrame(textStorage);
				RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "HighBlock text",
						client.gameRenderer.mainRenderTarget().getColorTextureView(), Optional.empty())) {
			RenderSystem.bindDefaultUniforms(pass);
			frame.executeSeeThrough(pass);
		}
		textBuffers.endFrame();
	}
}
