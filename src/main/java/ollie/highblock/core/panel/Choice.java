package ollie.highblock.core.panel;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * One line like "Show [Total]" that I can click to go to the next option.
 *
 * @param options what there is to choose from. Empty for a line that just does something, like "Done"
 * @param choose  gets the number of the new option
 */
public record Choice(String label, List<String> options, int chosen, IntConsumer choose) {
	public static Choice action(String label, Runnable action) {
		return new Choice(label, List.of(), 0, i -> action.run());
	}

	/** @param by 1 for the next one, -1 for the one before. Goes round at the ends */
	public void step(int by) {
		choose.accept(options.isEmpty() ? 0 : Math.floorMod(chosen + by, options.size()));
	}
}
