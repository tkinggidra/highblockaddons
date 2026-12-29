package ollie.highblock.core.highlight;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A line from my crosshair to somewhere. FlatHighlights draws it, in front of everything.
 *
 * @param color with its opacity
 * @param width in pixels
 */
public record GuideLine(Vec3 to, int color, float width) {
	private static final RenderType IN_WORLD = RenderType.create("highblock_line", RenderSetup.builder(RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
			.withLocation(Identifier.fromNamespaceAndPath("highblock", "pipeline/line_in_world")).withColorTargetState(ColorTargetState.DEFAULT)
			.withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false)).build()).createRenderSetup());
	/** Nothing closer than this in front of the camera can be drawn. */
	private static final float CLOSEST = 0.1f;
	/** Far enough that it doesn't shake when I walk. */
	private static final float START_DISTANCE = 10;
	/** Closer to the crosshair than this, as a part of the distance, there is no line to draw. */
	private static final float LEAST = 0.005f;

	/** With a shader pack, as part of the world. Leaves may cover it then. */
	void drawInWorld(LevelRenderContext context) {
		var camera = context.levelState().cameraRenderState;
		List<Vector3f> line = ends(new Quaternionf(camera.orientation).conjugate().transform(to.subtract(camera.pos).toVector3f()));
		if (line.isEmpty()) return;
		line.forEach(camera.orientation::transform);
		Vector3f along = new Vector3f(line.get(1)).sub(line.get(0)).normalize();
		context.submitNodeCollector().submitCustomGeometry(new PoseStack(), IN_WORLD, (pose, buffer) -> {
			for (Vector3f at : line) {
				buffer.addVertex(pose, at.x, at.y, at.z).setColor(color).setNormal(pose, along.x, along.y, along.z).setLineWidth(width);
			}
		});
	}

	/**
	 * Both ends as the camera sees them: x to the right, y up, and what is in front has a z below 0.
	 *
	 * @return nothing if I look straight at it
	 */
	static List<Vector3f> ends(Vector3f to) {
		if (to.z < 0 && Math.hypot(to.x, to.y) < -to.z * LEAST) return List.of();
		Vector3f from = new Vector3f(0, 0, -START_DISTANCE);
		// The graphics card can't draw to a point behind me: the line would jump to the other side. So it ends just before that.
		if (to.z > -CLOSEST) to = new Vector3f(from).lerp(to, (from.z + CLOSEST) / (from.z - to.z));
		return List.of(from, to);
	}
}
