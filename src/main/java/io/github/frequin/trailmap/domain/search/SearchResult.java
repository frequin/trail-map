package io.github.frequin.trailmap.domain.search;

import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.InstanceKey;

/** How a search ended. */
public sealed interface SearchResult {

	/** The Destination drawn: the nearest Instance of its Structure Type that is neither looted nor targeted. */
	record Found(InstanceKey instance, BlockXZ pos) implements SearchResult {
	}

	/** No Instance within the radius, apart from the looted and targeted ones. */
	record NothingFound(String dimension, int radius) implements SearchResult {
	}

	/** Cancelled before it ended. */
	record Cancelled() implements SearchResult {
	}

}
