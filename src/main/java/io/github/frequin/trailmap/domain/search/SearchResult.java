package io.github.frequin.trailmap.domain.search;

import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.InstanceKey;

/** How a search ended. */
public sealed interface SearchResult {

	/** The nearest Instance that is available. */
	record Found(InstanceKey instance, BlockXZ pos) implements SearchResult {
	}

	/** No available Instance within the radius. */
	record NothingFound(String dimension, int radius) implements SearchResult {
	}

	/** Cancelled before it ended. */
	record Cancelled() implements SearchResult {
	}

}
