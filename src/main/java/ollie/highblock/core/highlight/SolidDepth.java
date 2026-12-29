package ollie.highblock.core.highlight;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlTexture;

import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL43;

/**
 * How far away everything is that I can't look through. Water and coloured glass write their own distance over that, so it is
 * copied just before the game draws them. The game is in the middle of drawing then and allows no copy of its own, but the
 * graphics card does. Without OpenGL 4.3 there is no copy, and outlines end at water, as they did before.
 */
class SolidDepth {
	private RenderTarget copy;
	private boolean fresh;

	/** Call when everything solid is drawn, and nothing else yet. */
	void keep() {
		fresh = false;
		RenderTarget screen = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (!(screen.getDepthTexture() instanceof GlTexture from) || GL.getCapabilities().glCopyImageSubData == 0) return;
		if (copy != null && (copy.width != screen.width || copy.height != screen.height)) copy.resize(screen.width, screen.height);
		if (copy == null) copy = new TextureTarget("HighBlock solid depth", screen.width, screen.height, GpuFormat.RGBA8_UNORM, from.getFormat());
		if (!(copy.getDepthTexture() instanceof GlTexture to)) return;
		GL43.glCopyImageSubData(from.glId(), GL11.GL_TEXTURE_2D, 0, 0, 0, 0, to.glId(), GL11.GL_TEXTURE_2D, 0, 0, 0, 0, screen.width, screen.height, 1);
		fresh = true;
	}

	/** Of this frame, or the usual one if there is no copy. */
	GpuTextureView use(RenderTarget screen) {
		boolean usable = fresh && copy.width == screen.width && copy.height == screen.height;
		fresh = false;
		return usable ? copy.getDepthTextureView() : screen.getDepthTextureView();
	}
}
