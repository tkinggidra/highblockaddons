package ollie.highblock.core.panel;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import org.joml.Matrix3x2fc;

/**
 * Draws items sharply on a panel of any scale. The game makes one picture of each item, 16 GUI pixels big, and would
 * squeeze or stretch that. That drops some pixels and doubles others. So at any other size we have the item itself
 * drawn at that size, the way the game does it for items that are too big for a slot.
 */
public final class ItemPicture {
	private static final int FULL_SIZE = 16;
	private static final int FULL_LIGHT = 0xF000F0;

	private ItemPicture() {
	}

	/** Call once, when the game starts. */
	public static void register() {
		PictureInPictureRendererRegistry.register(context -> new Renderer());
	}

	/** How big it is on a panel of this scale, in whole GUI pixels, so its edges are on screen pixels too. */
	public static int sizeAt(int size, float scale) {
		return Math.max(1, Math.round(size * scale));
	}

	/** @param x and the others are on the panel, before its scale */
	public static void draw(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, int wantedSize) {
		Matrix3x2fc pose = graphics.pose();
		int size = sizeAt(wantedSize, pose.m00());
		int left = Math.round(pose.m20() + x * pose.m00());
		int top = Math.round(pose.m21() + y * pose.m11());
		if (size == FULL_SIZE) {
			graphics.pose().pushMatrix();
			graphics.pose().identity();
			graphics.fakeItem(stack, left, top);
			graphics.pose().popMatrix();
			return;
		}
		Minecraft client = Minecraft.getInstance();
		TrackingItemStackRenderState item = new TrackingItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(item, stack, ItemDisplayContext.GUI, client.level, null, 0);
		graphics.guiRenderState.addPicturesInPictureState(new State(item, left, top, size, graphics.scissorStack.peek()));
	}

	private record State(TrackingItemStackRenderState item, int x0, int y0, int size, ScreenRectangle scissorArea)
			implements PictureInPictureRenderState {
		@Override
		public int x1() {
			return x0 + size;
		}

		@Override
		public int y1() {
			return y0 + size;
		}

		/** An item is one unit big. */
		@Override
		public float scale() {
			return size;
		}

		@Override
		public ScreenRectangle bounds() {
			return PictureInPictureRenderState.getBounds(x0, y0, x1(), y1(), scissorArea);
		}
	}

	private static class Renderer extends PictureInPictureRenderer<State> {
		@Override
		public Class<State> getRenderStateClass() {
			return State.class;
		}

		@Override
		protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector collector) {
			pose.scale(1, -1, -1); // In the world up is up, but on the screen y goes down.
			Minecraft.getInstance().gameRenderer.lighting()
					.setupFor(state.item.usesBlockLight() ? Lighting.Entry.ITEMS_3D : Lighting.Entry.ITEMS_FLAT);
			state.item.submit(pose, collector, FULL_LIGHT, OverlayTexture.NO_OVERLAY, 0);
		}

		@Override
		protected float getTranslateY(int height, int guiScale) {
			return height / 2f;
		}

		@Override
		protected String getTextureLabel() {
			return "highblock item";
		}
	}
}
