package ollie.highblock.core;

/**
 * What an item was really sold for on the auction house lately.
 *
 * @param askedMs when we asked for it, in ms since 1970
 * @param median  the middle one of all sales, so one silly price doesn't change it. Null if there were too few sales
 * @param sales   how many there were
 */
public record SoldPrice(long askedMs, Double median, int sales) {
}
