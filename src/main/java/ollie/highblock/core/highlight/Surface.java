package ollie.highblock.core.highlight;

import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/** Draws something over the sides of blocks: a moving look, or a picture. */
public final class Surface {
	/** Looks that move. You see them through the block, like a window. */
	public enum Moving {
		/** What the game itself draws in an end portal. */
		VOID,
		/** Our own, in galaxy.fsh. */
		GALAXY;

		/** Null if it isn't one. */
		public static Moving find(String name) {
			for (Moving look : values()) if (name != null && look.name().toLowerCase(Locale.ROOT).equals(name.strip().toLowerCase(Locale.ROOT))) return look;
			return null;
		}
	}

	/** Just outside the block, so they don't flicker through each other. The lines of a highlight are at 0.003. */
	private static final float GAP = 0.002f;
	private static final RenderType GALAXY = RenderType.create("highblock_galaxy", RenderSetup.builder(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
			.withLocation(id("pipeline/galaxy"))
			.withVertexShader(id("core/galaxy"))
			.withFragmentShader(id("core/galaxy"))
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withBindGroupLayout(BindGroupLayouts.FOG)
			.withVertexBinding(0, DefaultVertexFormat.POSITION)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withColorTargetState(ColorTargetState.DEFAULT)
			.withDepthStencilState(DepthStencilState.DEFAULT)
			.build()).createRenderSetup());

	private Surface() {
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("highblock", path);
	}

	public static void draw(LevelRenderContext context, List<BlockFace> faces, Moving look) {
		if (faces.isEmpty()) return;
		Vec3 camera = context.levelState().cameraRenderState.pos;
		// A shader pack doesn't know our own shader, but it does know the portal.
		RenderType type = look == Moving.VOID || ShaderPacks.isOn() ? RenderTypes.endPortal() : GALAXY;
		context.submitNodeCollector().submitCustomGeometry(new PoseStack(), type, (pose, buffer) -> {
			for (BlockFace face : faces) for (int i = 3; i >= 0; i--) corner(pose, buffer, face, FaceCorners.of(face.side())[i], camera);
		});
	}

	/** @param opacity from 0 to 255 */
	public static void draw(LevelRenderContext context, List<BlockFace> faces, TextureAtlasSprite picture, int opacity) {
		if (faces.isEmpty() || opacity <= 0) return;
		Vec3 camera = context.levelState().cameraRenderState.pos;
		context.submitNodeCollector().submitCustomGeometry(new PoseStack(), RenderTypes.entityTranslucent(picture.atlasLocation()), (pose, buffer) -> {
			for (BlockFace face : faces) {
				Direction side = face.side();
				for (int i = 3; i >= 0; i--) {
					int[] corner = FaceCorners.of(side)[i];
					// Upright on the walls.
					float across = side.getAxis() == Direction.Axis.X ? corner[2] : corner[0];
					float down = side.getAxis() == Direction.Axis.Y ? corner[2] : 1 - corner[1];
					corner(pose, buffer, face, corner, camera).setColor(ARGB.color(opacity, 0xFFFFFF)).setUv(picture.getU(across), picture.getV(down))
							.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
				}
			}
		});
	}

	/** Go through the corners backwards: the game skips a side whose corners don't go left around, as seen from the front. */
	private static VertexConsumer corner(PoseStack.Pose pose, VertexConsumer buffer, BlockFace face, int[] corner, Vec3 camera) {
		Direction side = face.side();
		return buffer.addVertex(pose, (float) (face.pos().getX() + corner[0] - camera.x) + side.getStepX() * GAP,
				(float) (face.pos().getY() + corner[1] - camera.y) + side.getStepY() * GAP, (float) (face.pos().getZ() + corner[2] - camera.z) + side.getStepZ() * GAP);
	}
}
