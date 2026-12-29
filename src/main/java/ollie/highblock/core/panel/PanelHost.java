package ollie.highblock.core.panel;

import com.mojang.blaze3d.platform.InputConstants;

import ollie.highblock.core.Guard;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.ChatVisiblity;

/** Shows the panels during play. While my inventory or the chat is open, the mouse works on them too. */
public class PanelHost {
	/** As in the game. */
	private static final int CHAT_ABOVE_BOTTOM = 40;

	private final Panels panels;
	private final Runnable save;
	private Panel dragged;
	private double grabX;
	private double grabY;
	/** On this screen the place of the panels is needed for something else. */
	private static Screen busy;

	/** @param save called after a panel was moved */
	public PanelHost(Panels panels, Runnable save) {
		this.panels = panels;
		this.save = save;
		panels.keepAbove(PanelHost::chatTop);
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("highblock", "panels"), (graphics, time) -> {
			Screen screen = Minecraft.getInstance().gui.screen();
			if (!mouseWorksOn(screen) && (screen == null || screen != busy) && !(screen instanceof LayoutEditor)) Guard.run("the panels", () -> drawAll(graphics, null));
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (mouseWorksOn(screen)) listenTo(screen);
		});
	}

	/** Whether a screen is open on which the panels react to the mouse. */
	public static boolean mouseWorks() {
		return mouseWorksOn(Minecraft.getInstance().gui.screen());
	}

	/** Call while this screen is open and draws text at the left. The panels are gone until it closes. */
	public static void makeRoom(Screen screen) {
		busy = screen;
	}

	/** Where the chat starts when I'm playing. While the mouse works I look at the panels, so then they may use the whole screen. */
	private static int chatTop() {
		Minecraft client = Minecraft.getInstance();
		if (mouseWorks() || client.options.chatVisibility().get() == ChatVisiblity.HIDDEN) return Integer.MAX_VALUE;
		double high = ChatComponent.getHeight(client.options.chatHeightUnfocused().get()) * client.options.chatScale().get();
		return client.getWindow().getGuiScaledHeight() - CHAT_ABOVE_BOTTOM - (int) Math.ceil(high);
	}

	private static boolean mouseWorksOn(Screen screen) {
		return screen instanceof InventoryScreen || screen instanceof ChatScreen;
	}

	private void drawAll(GuiGraphicsExtractor graphics, int[] mouse) {
		if (Minecraft.getInstance().gui.hud.isHidden()) return;
		Box screen = new Box(0, 0, graphics.guiWidth(), graphics.guiHeight());
		for (Panel panel : panels.all()) {
			if (!panel.isVisible()) continue;
			Box box = panels.box(panel, screen);
			float scale = panels.scale(panel, screen);
			draw(graphics, panel, box, scale, mouse == null ? null : new Panel.Mouse((mouse[0] - box.x()) / scale, (mouse[1] - box.y()) / scale, mouse[0], mouse[1]));
		}
	}

	/** Draws a panel at its place and size. */
	static void draw(GuiGraphicsExtractor graphics, Panel panel, Box box, float scale, Panel.Mouse mouse) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(box.x(), box.y());
		graphics.pose().scale(scale, scale);
		Guard.run("the panel " + panel.id(), () -> panel.draw(graphics, mouse));
		graphics.pose().popMatrix();
	}

	private double onPanel(double onScreen, int start, Panel panel, Screen screen) {
		return (onScreen - start) / panels.scale(panel, boxOf(screen));
	}

	// --- Mouse ---

	/** Answering false to an event keeps it from reaching the screen. */
	private void listenTo(Screen screen) {
		dragged = null;
		ScreenEvents.remove(screen).register(s -> panels.all().forEach(Panel::screenClosed));
		ScreenEvents.afterForeground(screen).register((s, graphics, mouseX, mouseY, time) -> Guard.run("the panels", () -> drawAll(graphics, new int[] {mouseX, mouseY})));
		ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> !Guard.ask("a click on a panel", false, () -> onClick(s, click.x(), click.y(), click.button())));
		ScreenMouseEvents.allowMouseDrag(screen).register((s, click, dx, dy) -> !onDrag(s, click.x(), click.y()));
		ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> !onRelease());
		ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, sideways, up) -> !Guard.ask("scrolling a panel", false, () -> onScroll(s, x, y, up)));
	}

	private static Box boxOf(Screen screen) {
		return new Box(0, 0, screen.width, screen.height);
	}

	private Panel panelAt(Screen screen, double x, double y) {
		if (Minecraft.getInstance().gui.hud.isHidden()) return null;
		return panels.all().reversed().stream()
				.filter(panel -> panel.isVisible() && panels.box(panel, boxOf(screen)).contains(x, y)).findFirst().orElse(null);
	}

	private boolean onClick(Screen screen, double x, double y, int button) {
		Panel panel = panelAt(screen, x, y);
		if (panel == null) return false;
		Box box = panels.box(panel, boxOf(screen));
		if (panel.click(onPanel(x, box.x(), panel, screen), onPanel(y, box.y(), panel, screen), button)) return true;
		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			dragged = panel;
			grabX = x - box.x();
			grabY = y - box.y();
		} else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			panel.openSettings();
		}
		return true;
	}

	private boolean onDrag(Screen screen, double x, double y) {
		if (dragged == null) return false;
		panels.moveTo(dragged, (int) Math.round(x - grabX), (int) Math.round(y - grabY), boxOf(screen));
		return true;
	}

	private boolean onRelease() {
		if (dragged == null) return false;
		dragged = null;
		save.run();
		return true;
	}

	private boolean onScroll(Screen screen, double x, double y, double up) {
		Panel panel = panelAt(screen, x, y);
		if (panel == null || up == 0) return false;
		Box box = panels.box(panel, boxOf(screen));
		panel.scroll(onPanel(x, box.x(), panel, screen), onPanel(y, box.y(), panel, screen), up);
		return true;
	}
}
