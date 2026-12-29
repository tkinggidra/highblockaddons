package ollie.highblock.features.foraging.helpers;

import java.util.List;

import ollie.highblock.core.ChatText;
import ollie.highblock.core.Island;
import ollie.highblock.core.ModChat;
import ollie.highblock.core.TabList;
import ollie.highblock.core.panel.SideText;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.StainedGlassPaneBlock;

/** Says when the Moonglade Beacon can be tuned again, and shows in its menu what to change. */
class BeaconHelper {
	private static final String READY = "Cooldown: AVAILABLE";
	private static final String MENU = "Tune Frequency";
	private static final int LOOK_EVERY_TICKS = 20;
	/** Slots of the menu. */
	private static final int UPPER_ROW = 10, LOWER_ROW = 28, ROW = 7, COLOR = 46, SPEED = 48, PITCH = 50;
	private static final int GREEN = 0x6CFF6C;

	private final HelpersConfig config;
	private Boolean wasReady;
	private int ticks;
	private Screen screen;
	private BeaconTuner tuner;

	BeaconHelper(HelpersConfig config) {
		this.config = config;
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> client.getSoundManager().addListener((sound, events, range) -> {
			if (tuner != null && sound.getIdentifier().getPath().equals("block.note_block.bass")) tuner.onNote(sound.getPitch());
		}));
		ScreenEvents.AFTER_INIT.register((client, opened, width, height) -> {
			if (!(opened instanceof AbstractContainerScreen<?>) || !ChatText.plain(opened.getTitle()).equals(MENU)) return;
			ScreenEvents.afterForeground(opened).register((s, graphics, mouseX, mouseY, time) -> {
				if (tuner == null || s != screen) return;
				SideText.draw(graphics, s, tuner.lines().stream().map(line -> new SideText.Line(line, line.endsWith("OK") ? 0xFF000000 | GREEN : 0xFFFFFFFF)).toList());
			});
		});
	}

	void tick(Minecraft client, Island island) {
		watchMenu(client);
		if (ticks++ % LOOK_EVERY_TICKS != 0) return;
		if (island != Island.MOONGLADE_MARSH) {
			wasReady = null; // The tab list only has it there.
			return;
		}
		boolean ready = TabList.lines(client).stream().anyMatch(line -> line.strip().equals(READY));
		if (ready && Boolean.FALSE.equals(wasReady)) alert();
		wasReady = ready;
	}

	void alert() {
		if (!config.beaconAlert) return;
		config.beaconSound.play();
		Alert.show("Beacon ready", GREEN, Alert.BEACON);
		ModChat.show(ModChat.line("The Moonglade Beacon can be tuned again."));
	}

	private void watchMenu(Minecraft client) {
		boolean open = config.beaconTuning && client.gui.screen() instanceof AbstractContainerScreen<?> now && ChatText.plain(now.getTitle()).equals(MENU);
		if (!open) {
			screen = null;
			tuner = null;
			return;
		}
		if (client.gui.screen() != screen) {
			screen = client.gui.screen();
			tuner = new BeaconTuner();
		}
		List<Slot> slots = ((AbstractContainerScreen<?>) screen).getMenu().slots;
		if (slots.size() <= PITCH) return;
		int theirs = pane(slots, UPPER_ROW), mine = pane(slots, LOWER_ROW);
		tuner.look(new BeaconTuner.Look(theirs < 0 ? null : color(slots.get(theirs).getItem()), theirs, mine,
				BeaconTuner.find(BeaconTuner.COLOR, lore(slots.get(COLOR).getItem())), BeaconTuner.find(BeaconTuner.SPEED, lore(slots.get(SPEED).getItem())),
				BeaconTuner.find(BeaconTuner.PITCH, lore(slots.get(PITCH).getItem()))));
	}

	/** The slot with the coloured pane in this row, or -1. */
	private static int pane(List<Slot> slots, int row) {
		for (int i = row; i < row + ROW; i++) if (color(slots.get(i).getItem()) != null) return i;
		return -1;
	}

	/** Grey and black panes only fill the menu. */
	private static String color(ItemStack stack) {
		if (!(stack.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof StainedGlassPaneBlock pane)) return null;
		DyeColor color = pane.getColor();
		if (color == DyeColor.BLACK || color == DyeColor.GRAY || color == DyeColor.LIGHT_GRAY) return null;
		return color.getName().replace('_', ' ');
	}

	private static List<String> lore(ItemStack stack) {
		var lore = stack.get(DataComponents.LORE);
		return lore == null ? List.of() : lore.lines().stream().map(ChatText::plain).toList();
	}
}
