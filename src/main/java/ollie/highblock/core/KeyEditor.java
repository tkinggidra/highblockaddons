package ollie.highblock.core;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.notenoughupdates.moulconfig.GuiTextures;
import io.github.notenoughupdates.moulconfig.common.IMinecraft;
import io.github.notenoughupdates.moulconfig.common.text.StructuredText;
import io.github.notenoughupdates.moulconfig.gui.GuiComponent;
import io.github.notenoughupdates.moulconfig.gui.GuiImmediateContext;
import io.github.notenoughupdates.moulconfig.gui.KeyboardEvent;
import io.github.notenoughupdates.moulconfig.gui.MouseEvent;
import io.github.notenoughupdates.moulconfig.gui.editors.ComponentEditor;
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption;

import net.minecraft.client.input.KeyEvent;

/**
 * The button that changes a key on the settings screen. MoulConfig has one too, but that keeps a number of its own.
 * This one changes the key in Minecraft's Controls, so the two can never disagree.
 */
public class KeyEditor extends ComponentEditor {
	private static final int WIDTH = 64;
	private static final int HEIGHT = 16;

	private final GuiComponent whole;
	private boolean waiting;

	public KeyEditor(ProcessedOption option) {
		super(option);
		whole = wrapComponent(new Button());
	}

	@Override
	public GuiComponent getDelegate() {
		return whole;
	}

	private ToggleKey key() {
		return (ToggleKey) option.get();
	}

	private class Button extends GuiComponent {
		@Override
		public int getWidth() {
			return WIDTH;
		}

		@Override
		public int getHeight() {
			return HEIGHT;
		}

		@Override
		public void render(GuiImmediateContext context) {
			context.getRenderContext().drawTexturedRect(GuiTextures.BUTTON, 0, 0, WIDTH, HEIGHT);
			context.getRenderContext().drawStringCenteredScaledMaxWidth(StructuredText.of(waiting ? "> ... <" : key().keyName()),
					IMinecraft.INSTANCE.getDefaultFontRenderer(), WIDTH / 2f, HEIGHT / 2f, false, WIDTH - 8, 0xFF303030);
		}

		@Override
		public boolean mouseEvent(MouseEvent event, GuiImmediateContext context) {
			if (!(event instanceof MouseEvent.Click click) || !click.getMouseState()) return false;
			if (waiting) {
				finish(InputConstants.Type.MOUSE.getOrCreate(click.getMouseButton()));
				return true;
			}
			if (click.getMouseButton() != InputConstants.MOUSE_BUTTON_LEFT || !context.isHovered()) return false;
			waiting = true;
			return true;
		}

		@Override
		public boolean keyboardEvent(KeyboardEvent event, GuiImmediateContext context) {
			if (!waiting) return false;
			// Only once the key is let go. Otherwise Escape would clear the key and then also close the screen.
			if (event instanceof KeyboardEvent.KeyPressed pressed && !pressed.getPressed()) {
				boolean clear = pressed.getKeycode() == InputConstants.KEY_ESCAPE;
				finish(clear ? InputConstants.UNKNOWN : InputConstants.getKey(new KeyEvent(pressed.getKeycode(), pressed.getScancode(), 0)));
			}
			return true;
		}

		private void finish(InputConstants.Key chosen) {
			waiting = false;
			key().change(chosen);
		}
	}
}
