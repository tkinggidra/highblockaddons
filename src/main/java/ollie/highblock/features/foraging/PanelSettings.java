package ollie.highblock.features.foraging;

import ollie.highblock.core.PriceSource;

/**
 * What PanelData needs to know from the settings.
 *
 * @param wood    the only wood to show, or null for all
 * @param session this session instead of the total
 * @param grouped one line per kind of item, instead of one per item
 * @param rows    more than this go together in "Everything else"
 */
public record PanelSettings(TreeType wood, boolean session, boolean grouped, PriceSource prices, int rows) {
}
