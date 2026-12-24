package io.github.frequin.trailmap.domain.search;

import java.util.Set;
import java.util.function.Predicate;

import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.StructureKey;

/**
 * What to search for.
 *
 * @param dimension        the dimension searched
 * @param origin           where the player stood when the search started
 * @param structureIds     registry ids of the structures searched
 * @param maxRadius        horizontal radius in blocks; farther structures are ignored
 * @param candidateTypes   number of nearest Structure Types the Destination is drawn from, at least 1
 * @param lootedOrTargeted whether a structure is a Looted or Targeted Structure; asked again during the search, so its answers may change
 */
public record SearchRequest(String dimension, BlockXZ origin, Set<String> structureIds, int maxRadius, int candidateTypes, Predicate<StructureKey> lootedOrTargeted) {

	public SearchRequest {
		if (candidateTypes < 1) {
			throw new IllegalArgumentException("candidateTypes must be positive: " + candidateTypes);
		}
		structureIds = Set.copyOf(structureIds);
	}

}
