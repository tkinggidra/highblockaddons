package ollie.highblock.core.highlight;

import java.util.List;

/**
 * Something to highlight. A layer is drawn over the ones before it, and gives each pixel at most one tint.
 *
 * @param key    as long as this stays equal, the shapes are the same. Then they don't have to be sent to the graphics card again
 * @param shapes each gets one outline around all of its sides together
 */
public record HighlightLayer(Object key, List<List<BlockFace>> shapes, HighlightStyle style) {
}
