package ollie.highblock.core.panel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntSupplier;

/** All panels, and the maths of where they are. It only calculates: drawing and the mouse are done by others. */
public class Panels {
	static final int GAP_WHEN_ATTACHED = 4;

	/** Smaller can't be read. */
	private static final float LEAST_SHRINK = 0.5f;
	/** Around the crosshair, and above the chat. */
	private static final int FREE_MIDDLE = 12, ABOVE_CHAT = 3;

	private final List<Panel> all = new ArrayList<>();
	private IntSupplier chatTop = () -> Integer.MAX_VALUE;

	/** @param chatTop where the chat starts, in GUI pixels from the top */
	void keepAbove(IntSupplier chatTop) {
		this.chatTop = chatTop;
	}

	public void add(Panel panel) {
		panel.position().repair();
		all.add(panel);
	}

	public List<Panel> all() {
		return all;
	}

	/** Where the panel is now. Always on the screen. */
	public Box box(Panel panel, Box screen) {
		return box(panel, screen, new HashSet<>());
	}

	/** @param visited stops two panels that hang from each other, which only a damaged file can have */
	private Box box(Panel panel, Box screen, Set<Panel> visited) {
		visited.add(panel);
		PanelPosition position = panel.position();
		Panel parent = parent(panel);
		Box from = parent == null || visited.contains(parent) ? screen : asParent(parent, box(parent, screen, visited));
		Box size = size(panel, screen);
		return new Box(position.on.xOn(from) + position.x - position.own.xOn(size),
				position.on.yOn(from) + position.y - position.own.yOn(size), size.width(), size.height()).inside(screen);
	}

	/** A hidden panel takes no room, so what hangs below it moves up. */
	private static Box asParent(Panel parent, Box box) {
		return parent.isVisible() || LayoutEditor.isOpen() ? box : new Box(box.x(), box.y(), box.width(), 0);
	}

	/** The room that the panels below this one need, in GUI pixels. */
	public int heightBelow(Panel panel) {
		return all.stream().filter(other -> other != panel && other.isVisible() && hangsFrom(other, panel)).mapToInt(other -> Math.round(other.height() * other.position().scale / 100f) + GAP_WHEN_ATTACHED).sum();
	}

	private Box size(Panel panel, Box screen) {
		float scale = scale(panel, screen);
		return new Box(0, 0, Math.round(panel.width() * scale), Math.round(panel.height() * scale));
	}

	/** How much bigger it is than its text normally is. 1 is normal. */
	public float scale(Panel panel, Box screen) {
		return panel.position().scale / 100f * shrink(panel, screen);
	}

	/** The panels that hang together with this one, from the one at the screen down. */
	private List<Panel> together(Panel panel) {
		Set<Panel> visited = new HashSet<>();
		Panel first = panel;
		for (Panel p = panel; p != null && visited.add(p); p = parent(p)) first = p;
		Panel top = first;
		return all.stream().filter(other -> hangsFrom(other, top)).toList();
	}

	/** Whether nobody has moved these panels. Where I put a panel myself, it stays, and as big as I made it. */
	private boolean untouched(Panel panel) {
		return together(panel).stream().allMatch(other -> other.position().equalTo(other.defaultPosition()));
	}

	/** From the top of the screen down to the chat, for panels that nobody has moved. Otherwise the whole screen. */
	public int roomFor(Panel panel, Box screen) {
		return untouched(panel) ? Math.min(screen.height(), chatTop.getAsInt() - ABOVE_CHAT) : screen.height();
	}

	/** With a big GUI scale the panels together can be higher than the room above the chat. Then all get smaller, by the same amount. */
	private float shrink(Panel panel, Box screen) {
		if (!untouched(panel)) return 1;
		List<Panel> shown = together(panel).stream().filter(other -> other.isVisible() || LayoutEditor.isOpen()).toList();
		if (shown.isEmpty()) return 1;
		PanelPosition top = together(panel).stream().filter(other -> parent(other) == null).findFirst().orElse(panel).position();
		float high = 0, wide = 1;
		for (Panel other : shown) {
			high += other.height() * other.position().scale / 100f;
			wide = Math.max(wide, other.width() * other.position().scale / 100f);
		}
		float room = roomFor(panel, screen) - top.y - (shown.size() - 1) * GAP_WHEN_ATTACHED;
		float beside = screen.width() / 2f - Math.max(FREE_MIDDLE, inTheMiddle(top)) - Math.abs(top.x);
		return Math.clamp(Math.min(room / Math.max(1, high), beside / wide), LEAST_SHRINK, 1);
	}

	/** How far a panel at the top middle comes to this side, if it is as high as one that starts there. */
	private float inTheMiddle(PanelPosition start) {
		float most = 0;
		for (Panel panel : all) {
			PanelPosition other = panel.position();
			if (other == start || start.on == Anchor.TOP || other.on != Anchor.TOP || parent(panel) != null || !panel.isVisible() && !LayoutEditor.isOpen()) continue;
			if (start.y < other.y + panel.height() * other.scale / 100f) most = Math.max(most, panel.width() * other.scale / 200f + Math.abs(other.x) + GAP_WHEN_ATTACHED);
		}
		return most;
	}

	/** Call before I change a panel myself. From then on the panels keep the size they have now. */
	void settle(Panel panel, Box screen) {
		float shrink = shrink(panel, screen);
		if (shrink == 1) return;
		for (Panel other : together(panel)) {
			PanelPosition position = other.position();
			position.scale = Math.clamp(Math.round(position.scale * shrink), PanelPosition.MIN_SCALE, PanelPosition.MAX_SCALE);
		}
	}

	/** The panel it hangs from, or null if that is the screen. */
	public Panel parent(Panel panel) {
		String id = panel.position().parent;
		return all.stream().filter(other -> other != panel && other.id().equals(id)).findFirst().orElse(null);
	}

	/** Puts its top left corner there, or as close as fits on the screen. */
	public void moveTo(Panel panel, int x, int y, Box screen) {
		settle(panel, screen);
		Box size = size(panel, screen);
		Box target = new Box(x, y, size.width(), size.height()).inside(screen);
		PanelPosition position = panel.position();
		if (position.autoAnchor && parent(panel) == null) {
			position.on = Anchor.nearest(target, screen);
			position.own = position.on;
		}
		keepAt(panel, target, screen);
	}

	/** Changes only the distance to its anchor, so that it ends up at this place. */
	private void keepAt(Panel panel, Box target, Box screen) {
		PanelPosition position = panel.position();
		Panel parent = parent(panel);
		Box from = parent == null ? screen : asParent(parent, box(parent, screen));
		position.x = position.own.xOn(target) - position.on.xOn(from);
		position.y = position.own.yOn(target) - position.on.yOn(from);
	}

	/** The panel stays where it is. Choosing a point myself switches the automatic choice off. */
	public void setAnchor(Panel panel, Anchor anchor, Box screen) {
		settle(panel, screen);
		Box now = box(panel, screen);
		PanelPosition position = panel.position();
		position.autoAnchor = false;
		position.on = anchor;
		position.own = anchor;
		keepAt(panel, now, screen);
	}

	public void setAutoAnchor(Panel panel, boolean auto, Box screen) {
		settle(panel, screen);
		panel.position().autoAnchor = auto;
		Box now = box(panel, screen);
		if (auto) moveTo(panel, now.x(), now.y(), screen);
	}

	/** Grows or shrinks around this point, so that what is under the mouse stays there. */
	public void setScale(Panel panel, int scale, double aroundX, double aroundY, Box screen) {
		settle(panel, screen);
		Box before = box(panel, screen);
		int old = panel.position().scale;
		panel.position().scale = Math.clamp(scale, PanelPosition.MIN_SCALE, PanelPosition.MAX_SCALE);
		double times = panel.position().scale / (double) old;
		moveTo(panel, (int) Math.round(aroundX - (aroundX - before.x()) * times),
				(int) Math.round(aroundY - (aroundY - before.y()) * times), screen);
	}

	/** @param parent the panel to hang below, or null to hang from the screen again and stay in place */
	public void attach(Panel panel, Panel parent, Box screen) {
		settle(panel, screen);
		Box now = box(panel, screen);
		PanelPosition position = panel.position();
		if (parent == null) {
			position.parent = null;
			position.on = Anchor.nearest(now, screen);
			position.own = position.on;
			keepAt(panel, now, screen);
		} else {
			position.parent = parent.id();
			position.on = Anchor.BOTTOM_LEFT;
			position.own = Anchor.TOP_LEFT;
			position.x = 0;
			position.y = GAP_WHEN_ATTACHED;
		}
	}

	/** The panels it could hang from: not itself, nor any that already hang from it. */
	public List<Panel> possibleParents(Panel panel) {
		return all.stream().filter(other -> !hangsFrom(other, panel)).toList();
	}

	private boolean hangsFrom(Panel panel, Panel ancestor) {
		Set<Panel> visited = new HashSet<>();
		for (Panel p = panel; p != null && visited.add(p); p = parent(p)) {
			if (p == ancestor) return true;
		}
		return false;
	}

	public void reset(Panel panel) {
		panel.position().copyFrom(panel.defaultPosition());
	}
}
