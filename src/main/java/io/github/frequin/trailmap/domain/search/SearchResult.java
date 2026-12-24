package io.github.frequin.trailmap.domain.search;

import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.StructureKey;

/** How a search ended. */
public sealed interface SearchResult {

	/** The Destination drawn: the nearest structure of its Structure Type that is neither looted nor targeted. */
	record Found(StructureKey structure, BlockXZ pos) implements SearchResult {
	}

	/** No structure within the radius, apart from the looted and targeted ones. */
	record NothingFound() implements SearchResult {
	}

	/** Cancelled before it ended. */
	record Cancelled() implements SearchResult {
	}

}
