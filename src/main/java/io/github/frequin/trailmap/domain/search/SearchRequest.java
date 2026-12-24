package io.github.frequin.trailmap.domain.search;

import java.util.Set;
import java.util.function.Predicate;

import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.InstanceKey;

/**
 * What to search for.
 *
 * @param dimension    the dimension searched
 * @param origin       where the player stood when the search started
 * @param structureIds the searchable Structures
 * @param maxRadius    horizontal radius in blocks; farther Instances are ignored
 * @param unavailable  Instances that cannot be the result; asked again during the search, so its answers may change
 */
public record SearchRequest(String dimension, BlockXZ origin, Set<String> structureIds, int maxRadius, Predicate<InstanceKey> unavailable) {

	public SearchRequest {
		structureIds = Set.copyOf(structureIds);
	}

}
