package ollie.highblock.features.foraging.helpers;

import java.util.Locale;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ollie.highblock.core.ChatText;
import ollie.highblock.core.Moment;
import ollie.highblock.features.foraging.TreeType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/** "Fig 88%" above the crosshair, for the tree I am chopping. Hypixel writes it on an armor stand at the tree. */
class TreeProgress {
	record Progress(String tree, int percent) {
	}

	private static final Pattern STAND = Pattern.compile("(\\w+) TREE (\\d+)%.*");
	private static final long SHOW_MS = 4_000;
	/** Further to the side it belongs to another tree. The stand can hang high above the log I hit. */
	private static final double BESIDE = 12;
	private static final int LOOK_EVERY_TICKS = 2;
	/** Without the stand for this long, the tree is gone. */
	private static final long GONE_MS = 600;
	private static final long REGROWING_MS = 2_500;
	private static final int COLOR = 0xFF6CFF6C;

	private static final int TIP_COLOR = 0xFFFFD23C;

	private final StyleTip tip = new StyleTip();
	private final HelpersConfig config;
	private TreeType type;
	private BlockPos hit;
	private BlockPos aimed;
	private TreeType aimedType;
	private Moment hitAt;
	private Moment regrowingAt;
	private final Supplier<String> backIn;
	private Progress shown;
	private Moment foundAt;
	private int ticks;

	/** @param backIn when the tree I hit is back, or null if we don't know */
	TreeProgress(HelpersConfig config, Supplier<String> backIn) {
		this.backIn = backIn;
		this.config = config;
	}

	void onHit(TreeType tree, BlockPos pos) {
		if (tree != type || hit == null || beside(Vec3.atCenterOf(hit), pos) > BESIDE) {
			shown = null;
			tip.onNewTree();
		}
		type = tree;
		hit = pos.immutable();
		hitAt = Moment.now();
	}

	/** A tree fell. If it was another one than I'm chopping now, the number is back at the next look. */
	void onFelled() {
		shown = null;
	}

	static Progress read(String name) {
		Matcher stand = STAND.matcher(name.strip());
		return stand.matches() ? new Progress(stand.group(1), Integer.parseInt(stand.group(2))) : null;
	}

	private static double beside(Vec3 from, BlockPos to) {
		return Math.hypot(from.x - to.getX() - 0.5, from.z - to.getZ() - 0.5);
	}

	/** Forgets the tree a moment after my last hit. */
	void tick(ClientLevel level) {
		if (hit == null || level == null || !config.treeProgress || Moment.now().msSince(hitAt) > SHOW_MS) {
			shown = null;
			return;
		}
		if (ticks++ % LOOK_EVERY_TICKS != 0) return;
		double closest = BESIDE;
		Progress found = null;
		for (Entity entity : level.entitiesForRendering()) {
			if (!(entity instanceof ArmorStand) || entity.getCustomName() == null) continue;
			double distance = beside(entity.position(), hit);
			if (distance > closest) continue;
			Progress progress = read(ChatText.plain(entity.getCustomName()));
			if (progress == null || !progress.tree().equalsIgnoreCase(type.key())) continue;
			closest = distance;
			found = progress;
		}
		if (found != null) {
			shown = found;
			foundAt = Moment.now();
		} else if (foundAt == null || Moment.now().msSince(foundAt) > GONE_MS) {
			shown = null;
		}
	}

	/**
	 * I look at this log with an axe in my hand.
	 *
	 * @param order which part comes first, or null if we don't know
	 */
	void onAim(TreeType tree, BlockPos pos, String order) {
		boolean known = aimed != null && beside(Vec3.atCenterOf(aimed), pos) <= BESIDE || hit != null && beside(Vec3.atCenterOf(hit), pos) <= BESIDE;
		if (order == null || known && tree == aimedType) return;
		aimed = pos.immutable();
		aimedType = tree;
		tip.onAim(order, System.currentTimeMillis());
	}

	StyleTip tip() {
		return tip;
	}

	/** Hypixel says that the tree I hit is still growing. It says so on every click; here that is one text that stays. */
	void onRegrowing() {
		regrowingAt = Moment.now();
	}

	/** Such as "Growing back: 12s", or null. */
	String regrowing() {
		if (!config.regrowTip || regrowingAt == null || Moment.now().msSince(regrowingAt) > REGROWING_MS) return null;
		String left = backIn.get();
		return left == null ? "Growing back" : "Growing back: " + left;
	}

	void draw(GuiGraphicsExtractor graphics) {
		String regrowing = regrowing();
		String first = regrowing != null ? regrowing : config.styleTip ? tip.text(System.currentTimeMillis()) : null;
		if (first != null) graphics.centeredText(Minecraft.getInstance().font, first, graphics.guiWidth() / 2, graphics.guiHeight() / 2 + 12, TIP_COLOR);
		if (shown == null) return;
		String name = shown.tree().charAt(0) + shown.tree().substring(1).toLowerCase(Locale.ROOT);
		graphics.centeredText(Minecraft.getInstance().font, name + " " + shown.percent() + "%", graphics.guiWidth() / 2, graphics.guiHeight() / 2 - 20, COLOR);
	}

	/** For the game test. */
	Progress shown() {
		return shown;
	}
}
