package ollie.highblock.core.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.notenoughupdates.moulconfig.GuiTextures;
import io.github.notenoughupdates.moulconfig.common.IFontRenderer;
import io.github.notenoughupdates.moulconfig.common.IMinecraft;
import io.github.notenoughupdates.moulconfig.common.RenderContext;
import io.github.notenoughupdates.moulconfig.common.text.StructuredText;
import io.github.notenoughupdates.moulconfig.gui.GuiComponent;
import io.github.notenoughupdates.moulconfig.gui.GuiImmediateContext;
import io.github.notenoughupdates.moulconfig.gui.MouseEvent;
import io.github.notenoughupdates.moulconfig.gui.component.SwitchComponent;
import io.github.notenoughupdates.moulconfig.observer.GetSetter;

/**
 * Draws one low line: a triangle if there is more below it, the name, one row of text, and a switch or buttons on the right. So a page is
 * a list you can read at once. Text that doesn't fit shows whole with the mouse on it. A banner is the same with a big name.
 */
final class LineComponent extends GuiComponent {
	private static final int HEIGHT = 28, BANNER_HEIGHT = 46;
	private static final int TEXT_LEFT = 18, BANNER_LEFT = 10;
	private static final int SWITCH_WIDTH = 48, SWITCH_HEIGHT = 14;
	private static final int BUTTON_WIDTH = 48, BUTTON_HEIGHT = 16, BUTTON_PADDING = 6, MARGIN = 6;
	/** How much of the button's picture you can see. Its edges are see-through, and they get wider with the button. */
	private static final float BUTTON_SEEN = 0.86f;
	private static final int TOOLTIP_WIDTH = 220;
	private static final int NAME = 0xFFE8E8E8, TEXT = 0xFF9A9A9A;

	private final MenuLine line;
	private final Supplier<MenuScreen<?>> screen;
	/** Null if there is nothing below it. */
	private final FoldEditor fold;
	private final SwitchComponent toggle;

	LineComponent(MenuLine line, Supplier<MenuScreen<?>> screen, FoldEditor fold) {
		this.line = line;
		this.screen = screen;
		this.fold = fold;
		toggle = line.kind() != MenuLine.Kind.SWITCH ? null : new SwitchComponent(new GetSetter<>() {
			@Override
			public Boolean get() {
				return line.isOn();
			}

			@Override
			public void set(Boolean on) {
				line.set(on);
				if (!on && fold != null) fold.setToggled(false);
			}
		}, 100);
	}

	@Override
	public int getWidth() {
		return 0;
	}

	@Override
	public int getHeight() {
		return line.isBanner() ? BANNER_HEIGHT : HEIGHT;
	}

	private static IFontRenderer font() {
		return IMinecraft.INSTANCE.getDefaultFontRenderer();
	}

	/** A button that shows now, and where it is on the line. */
	private record Placed(MenuLine.Button button, int x, int width) {
	}

	/** The first one is on the far right, and the others go to the left of it. Each is wide enough for its text. */
	private List<Placed> buttons(int lineWidth) {
		List<Placed> placed = new ArrayList<>();
		int right = lineWidth - MARGIN;
		for (MenuLine.Button button : line.buttons()) {
			if (!button.shown().getAsBoolean()) continue;
			int width = Math.max(BUTTON_WIDTH, Math.round((font().getStringWidth(button.text()) + 2 * BUTTON_PADDING) / BUTTON_SEEN));
			placed.add(new Placed(button, right - width, width));
			right -= width + MARGIN;
		}
		return placed;
	}

	private GuiImmediateContext toggleContext(GuiImmediateContext context) {
		return context.translated(context.getWidth() - SWITCH_WIDTH - MARGIN, (getHeight() - SWITCH_HEIGHT) / 2, SWITCH_WIDTH, SWITCH_HEIGHT);
	}

	@Override
	public void render(GuiImmediateContext context) {
		RenderContext draw = context.getRenderContext();
		IFontRenderer font = font();
		int height = getHeight();
		draw.drawDarkRect(0, 0, context.getWidth(), height, true);
		if (fold != null) draw.drawOpenCloseTriangle(fold.getToggled(), 6, 10, 7.5f, 7.5f, -1);

		int end = context.getWidth() - MARGIN;
		if (toggle != null) {
			end -= SWITCH_WIDTH + MARGIN;
			draw.pushMatrix();
			draw.translate(end + MARGIN, (height - SWITCH_HEIGHT) / 2f);
			toggle.render(toggleContext(context));
			draw.popMatrix();
		}
		for (Placed one : buttons(context.getWidth())) {
			end = one.x() - MARGIN;
			draw.pushMatrix();
			draw.translate(one.x(), (height - BUTTON_HEIGHT) / 2f);
			draw.drawTexturedRect(GuiTextures.BUTTON, 0, 0, one.width(), BUTTON_HEIGHT);
			draw.drawStringCenteredScaledMaxWidth(StructuredText.of(one.button().text()), font, one.width() / 2f, BUTTON_HEIGHT / 2f, false, one.width() - 6, 0xFF303030);
			draw.popMatrix();
		}

		int left = line.isBanner() ? BANNER_LEFT : TEXT_LEFT;
		int room = end - left;
		if (line.isBanner()) {
			draw.pushMatrix();
			draw.translate(left, 9);
			draw.scale(2);
			draw.drawStringScaledMaxWidth(StructuredText.of(line.bigText()), font, 0, 0, false, room / 2, NAME);
			draw.popMatrix();
		} else {
			draw.drawStringScaledMaxWidth(StructuredText.of(line.name()), font, left, 5, false, room, NAME);
		}
		String text = line.description();
		boolean cut = font.getStringWidth(text) > room;
		if (cut) text = font.trimStringToWidth(text, room - font.getStringWidth("...")).stripTrailing() + "...";
		draw.drawString(font, StructuredText.of(text), left, height - (line.isBanner() ? 15 : 12), TEXT, false);
		if (cut && isUnderMouse(context) && context.getMouseX() < end) drawTooltip(context, font.splitText(StructuredText.of(line.description()), TOOLTIP_WIDTH));
	}

	/**
	 * At the mouse. A tooltip wants a place on the screen, to know whether it still fits there. But MoulConfig also moves it by where this
	 * line is, so we take that off first.
	 */
	private static void drawTooltip(GuiImmediateContext context, List<StructuredText> text) {
		RenderContext draw = context.getRenderContext();
		draw.pushMatrix();
		draw.translate(context.getMouseX() - context.getAbsoluteMouseX(), context.getMouseY() - context.getAbsoluteMouseY());
		draw.scheduleDrawTooltip(context.getAbsoluteMouseX(), context.getAbsoluteMouseY(), text);
		draw.popMatrix();
	}

	private boolean isUnderMouse(GuiImmediateContext context) {
		return context.isHovered() && screen.get().isInView(context.getAbsoluteMouseX(), context.getAbsoluteMouseY());
	}

	@Override
	public boolean mouseEvent(MouseEvent event, GuiImmediateContext context) {
		if (!(event instanceof MouseEvent.Click click) || !click.getMouseState() || click.getMouseButton() != InputConstants.MOUSE_BUTTON_LEFT || !isUnderMouse(context)) return false;
		if (toggle != null && toggleContext(context).isHovered()) return toggle.mouseEvent(event, toggleContext(context));
		for (Placed one : buttons(context.getWidth())) {
			if (!context.translated(one.x(), (getHeight() - BUTTON_HEIGHT) / 2, one.width(), BUTTON_HEIGHT).isHovered()) continue;
			one.button().action().run();
			return true;
		}
		if (fold != null) fold.setToggled(!fold.getToggled());
		else if (line.shortcut() != null) screen.get().goTo(line.shortcut());
		else return false;
		return true;
	}
}
