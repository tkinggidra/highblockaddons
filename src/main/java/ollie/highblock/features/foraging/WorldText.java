package ollie.highblock.features.foraging;

import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/** Draws text in the world that always faces me, also through leaves and logs. */
public class WorldText {
	/** The size of a name tag at this distance. A tag grows with the distance, so it looks equally big everywhere. */
	private static final double NORMAL_DISTANCE = 8;
	private static final float NAME_TAG_SCALE = 0.025f;
	private static final int LINE = 11;

	private WorldText() {
	}

	public static void draw(LevelRenderContext context, SubmitNodeCollector collector, Vec3 at, String text, int color, TagStyle style) {
		draw(context, collector, at, text, color, style, 1, 0);
	}

	/**
	 * A tag, equally big from everywhere.
	 *
	 * @param alpha from 0 to 1
	 * @param down  how many lines below that place
	 */
	public static void draw(LevelRenderContext context, SubmitNodeCollector collector, Vec3 at, String text, int color, TagStyle style, float alpha, float down) {
		double distance = at.distanceTo(context.levelState().cameraRenderState.pos);
		write(context, collector, at, text, color, style, (float) Math.max(0.3, distance / NORMAL_DISTANCE), alpha, down);
	}

	/** Like the text that Hypixel puts in the world: it stays as big as it is, so it gets smaller when I walk away. */
	public static void drawStill(LevelRenderContext context, SubmitNodeCollector collector, Vec3 at, String text, int color, TagStyle style, float down) {
		write(context, collector, at, text, color, style, 1, 1, down);
	}

	private static void write(LevelRenderContext context, SubmitNodeCollector collector, Vec3 at, String text, int color, TagStyle style, float size, float alpha, float down) {
		var camera = context.levelState().cameraRenderState;
		if (!style.reaches(at, camera.pos)) return;
		Font font = Minecraft.getInstance().font;
		PoseStack pose = new PoseStack();
		float scale = NAME_TAG_SCALE * size * style.size / 100;
		var letters = Component.literal(text).withStyle(one -> one.withBold(style.bold)).getVisualOrderText();
		pose.pushPose();
		pose.translate(at.x - camera.pos.x, at.y - camera.pos.y, at.z - camera.pos.z);
		pose.rotate(camera.orientation);
		pose.scale(scale, -scale, scale);
		collector.submitText(pose, -font.width(letters) / 2f, -4 + down * LINE, letters, false, Font.DisplayMode.SEE_THROUGH,
				LightCoordsUtil.FULL_BRIGHT, ARGB.color(Math.round(255 * alpha), color), ARGB.color(Math.round(255 * style.background / 100f * alpha), 0), 0);
		pose.popPose();
	}
}
