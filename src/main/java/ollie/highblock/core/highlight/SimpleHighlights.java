package ollie.highblock.core.highlight;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

/** The highlights as ordinary see-through sides and lines, for when a shader pack is on. Only the real corners get a line. */
class SimpleHighlights {
	/** How far it sticks out. At 0 the two surfaces would flicker through each other. */
	private static final double GAP = 0.01;

	/** One edge of a block: from this corner, one block along this direction. */
	record Edge(BlockPos from, Direction.Axis along) {
	}

	private SimpleHighlights() {
	}

	static void draw(LevelRenderContext context, List<HighlightLayer> layers) {
		Vec3 camera = context.levelState().cameraRenderState.pos;
		int order = 0;
		for (HighlightLayer layer : layers) {
			double gap = GAP * ++order; // So a later layer is on top.
			HighlightStyle style = layer.style();
			if (ARGB.alpha(style.fill()) > 0) {
				context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugFilledBox(), (pose, buffer) -> layer.shapes()
						.forEach(shape -> shape.forEach(face -> fill(pose, buffer, face, camera, gap, style.fill()))));
			}
			if (style.width() <= 0) continue;
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.lines(), (pose, buffer) -> layer.shapes()
					.forEach(shape -> corners(shape).forEach(edge -> line(pose, buffer, edge, camera, style.edge(), style.width()))));
		}
	}

	/** The game draws with the camera at 0,0,0, so every corner is given relative to the camera. */
	private static void fill(PoseStack.Pose pose, VertexConsumer buffer, BlockFace face, Vec3 camera, double gap, int color) {
		Direction side = face.side();
		for (int[] corner : FaceCorners.of(side)) {
			buffer.addVertex(pose, (float) (face.pos().getX() + corner[0] + side.getStepX() * gap - camera.x),
					(float) (face.pos().getY() + corner[1] + side.getStepY() * gap - camera.y),
					(float) (face.pos().getZ() + corner[2] + side.getStepZ() * gap - camera.z)).setColor(color);
		}
	}

	private static void line(PoseStack.Pose pose, VertexConsumer buffer, Edge edge, Vec3 camera, int color, float width) {
		Vec3 from = Vec3.atLowerCornerOf(edge.from()).subtract(camera);
		// A bit closer to me than the block, so it isn't half inside it.
		from = from.scale(0.998);
		Vec3 along = new Vec3(edge.along() == Direction.Axis.X ? 1 : 0, edge.along() == Direction.Axis.Y ? 1 : 0, edge.along() == Direction.Axis.Z ? 1 : 0);
		for (int end = 0; end <= 1; end++) {
			Vec3 at = from.add(along.scale(end));
			buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(color)
					.setNormal(pose, (float) along.x, (float) along.y, (float) along.z).setLineWidth(width);
		}
	}

	/** The edges where two sides meet at an angle. Between two blocks in one flat side there is no line. */
	static Set<Edge> corners(List<BlockFace> faces) {
		Map<Edge, Set<Direction>> sides = new HashMap<>();
		for (BlockFace face : faces) {
			for (Edge edge : edges(face)) sides.computeIfAbsent(edge, e -> EnumSet.noneOf(Direction.class)).add(face.side());
		}
		sides.values().removeIf(meeting -> meeting.size() < 2);
		return sides.keySet();
	}

	private static List<Edge> edges(BlockFace face) {
		List<Edge> edges = new ArrayList<>();
		int[][] corners = FaceCorners.of(face.side());
		for (int i = 0; i < 4; i++) {
			int[] a = corners[i], b = corners[(i + 1) % 4];
			Direction.Axis along = a[0] != b[0] ? Direction.Axis.X : a[1] != b[1] ? Direction.Axis.Y : Direction.Axis.Z;
			edges.add(new Edge(face.pos().offset(Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2])), along));
		}
		return edges;
	}
}
