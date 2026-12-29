package ollie.highblock.core.panel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Moves and scales the panels, with the game still visible behind it. The lines in the middle are about the selected
 * panel. All maths is in Panels; this class only draws, and turns the mouse and keys into calls to it.
 */
public class LayoutEditor extends Screen {
	private static final int SNAP_DISTANCE = 5;
	/** Panels stop this far from the edge, unless I drag on. */
	private static final int SNAP_MARGIN = 6;
	private static final int LINES_WIDTH = 160;

	private final Panels panels;
	private final Runnable save;
	private final ChoiceLines lines = new ChoiceLines(1);
	private Panel selected;
	private boolean dragging;
	private double grabX;
	private double grabY;

	/** @param save called when it closes */
	public LayoutEditor(Panels panels, Runnable save) {
		super(Component.literal("Panel layout"));
		this.panels = panels;
		this.save = save;
		this.selected = panels.all().isEmpty() ? null : panels.all().getFirst();
	}

	private Box screen() {
		return new Box(0, 0, width, height);
	}

	// --- The lines in the middle ---

	private List<Choice> choices() {
		List<Choice> choices = new ArrayList<>();
		if (selected != null) {
			PanelPosition position = selected.position();
			List<Panel> all = panels.all();
			choices.add(new Choice("Panel", all.stream().map(Panel::name).toList(), all.indexOf(selected), i -> selected = all.get(i)));
			if (panels.parent(selected) == null) {
				choices.add(new Choice("Anchor", Arrays.stream(Anchor.values()).map(Anchor::label).toList(), position.on.ordinal(),
						i -> panels.setAnchor(selected, Anchor.values()[i], screen())));
				choices.add(new Choice("Auto anchor", List.of("Off", "On"), position.autoAnchor ? 1 : 0,
						i -> panels.setAutoAnchor(selected, i == 1, screen())));
			}
			choices.add(scaleChoice(position));
			if (all.size() > 1) choices.add(attachChoice());
			choices.add(Choice.action("Open settings", () -> {
				save.run();
				selected.openSettings();
			}));
			choices.add(Choice.action("Reset", () -> panels.reset(selected)));
		}
		choices.add(Choice.action("Done", this::onClose));
		return choices;
	}

	private Choice scaleChoice(PanelPosition position) {
		int steps = (PanelPosition.MAX_SCALE - PanelPosition.MIN_SCALE) / PanelPosition.SCALE_STEP + 1;
		List<String> options = IntStream.range(0, steps).mapToObj(i -> scaleAt(i) + "%").toList();
		return new Choice("Scale", options, (position.scale - PanelPosition.MIN_SCALE) / PanelPosition.SCALE_STEP, i -> {
			// From here it scales around the point it hangs from.
			Box box = panels.box(selected, screen());
			panels.setScale(selected, scaleAt(i), position.own.xOn(box), position.own.yOn(box), screen());
		});
	}

	private static int scaleAt(int step) {
		return PanelPosition.MIN_SCALE + step * PanelPosition.SCALE_STEP;
	}

	private Choice attachChoice() {
		List<Panel> parents = new ArrayList<>();
		parents.add(null);
		parents.addAll(panels.possibleParents(selected));
		List<String> names = parents.stream().map(panel -> panel == null ? "Nothing" : panel.name()).toList();
		return new Choice("Attach to", names, Math.max(0, parents.indexOf(panels.parent(selected))),
				i -> panels.attach(selected, parents.get(i), screen()));
	}

	// --- Drawing ---

	/** Screens normally blur or darken the game here. This one leaves it as it is. */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float time) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float time) {
		super.extractRenderState(graphics, mouseX, mouseY, time);
		for (Panel panel : panels.all()) PanelHost.draw(graphics, panel, panels.box(panel, screen()), panels.scale(panel, screen()), null);
		if (selected != null) drawAnchor(graphics);

		lines.clear();
		if (dragging) return; // So the text is never in the way.
		List<Choice> choices = choices();
		lines.draw(graphics, font, choices, (width - LINES_WIDTH) / 2, (height - lines.height(choices.size())) / 2,
				LINES_WIDTH, new Panel.Mouse(mouseX, mouseY, mouseX, mouseY));
	}

	private void drawAnchor(GuiGraphicsExtractor graphics) {
		int color = 0xFF000000 | PanelStyle.CHOSEN;
		Box box = panels.box(selected, screen());
		graphics.outline(box.x() - 2, box.y() - 2, box.width() + 4, box.height() + 4, color);

		Panel parent = panels.parent(selected);
		Box from = parent == null ? screen() : panels.box(parent, screen());
		PanelPosition position = selected.position();
		int fromX = position.on.xOn(from);
		int fromY = position.on.yOn(from);
		// There is no way to draw a slanted line, so this is a flat one, turned.
		int toX = position.own.xOn(box) - fromX;
		int toY = position.own.yOn(box) - fromY;
		graphics.pose().pushMatrix();
		graphics.pose().translate(fromX, fromY);
		graphics.pose().rotate((float) Math.atan2(toY, toX));
		graphics.fill(0, 0, (int) Math.round(Math.hypot(toX, toY)), 1, color);
		graphics.pose().popMatrix();
		int dotX = Math.clamp(fromX, 2, width - 3);
		int dotY = Math.clamp(fromY, 2, height - 3);
		graphics.fill(dotX - 2, dotY - 2, dotX + 3, dotY + 3, color);
	}

	// --- Mouse and keys ---

	/** The panel on top there, or null. */
	private Panel panelAt(double x, double y) {
		return panels.all().reversed().stream().filter(panel -> panels.box(panel, screen()).contains(x, y)).findFirst().orElse(null);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		if (lines.click(click.x(), click.y(), click.button())) return true;
		Panel panel = panelAt(click.x(), click.y());
		if (panel == null) return false;
		selected = panel;
		if (click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			Box box = panels.box(panel, screen());
			dragging = true;
			grabX = click.x() - box.x();
			grabY = click.y() - box.y();
		} else if (click.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			save.run();
			panel.openSettings();
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent click, double dx, double dy) {
		if (!dragging) return false;
		int x = (int) Math.round(click.x() - grabX);
		int y = (int) Math.round(click.y() - grabY);
		if (!click.hasShiftDown()) {
			Box box = panels.box(selected, screen());
			x = snap(x, box.width(), width);
			y = snap(y, box.height(), height);
		}
		panels.moveTo(selected, x, y, screen());
		return true;
	}

	/** To a small margin at both edges, and to the middle. */
	static int snap(int start, int length, int screenLength) {
		for (int stop : new int[] {SNAP_MARGIN, (screenLength - length) / 2, screenLength - length - SNAP_MARGIN}) {
			if (Math.abs(start - stop) <= SNAP_DISTANCE) return stop;
		}
		return start;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent click) {
		dragging = false;
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double sideways, double up) {
		if (up == 0 || dragging) return false;
		if (lines.scroll(x, y, up)) return true;
		Panel panel = panelAt(x, y);
		if (panel == null) return false;
		selected = panel;
		panels.settle(panel, screen());
		panels.setScale(panel, panel.position().scale + (up > 0 ? 1 : -1) * PanelPosition.SCALE_STEP, x, y, screen());
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent key) {
		if (selected != null && (key.isLeft() || key.isRight() || key.isUp() || key.isDown())) {
			Box box = panels.box(selected, screen());
			panels.moveTo(selected, box.x() + (key.isRight() ? 1 : 0) - (key.isLeft() ? 1 : 0),
					box.y() + (key.isDown() ? 1 : 0) - (key.isUp() ? 1 : 0), screen());
			return true;
		}
		return super.keyPressed(key); // Escape closes it.
	}

	@Override
	public void removed() {
		save.run();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Where a line is, or null. For the game test. */
	public Box find(String label) {
		return lines.find(label);
	}

	/** Whether the editor is open, so the panels don't also have to draw themselves. */
	public static boolean isOpen() {
		return Minecraft.getInstance() != null && Minecraft.getInstance().gui.screen() instanceof LayoutEditor;
	}
}
