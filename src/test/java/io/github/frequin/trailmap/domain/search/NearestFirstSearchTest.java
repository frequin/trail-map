package io.github.frequin.trailmap.domain.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.ChunkCoord;
import io.github.frequin.trailmap.domain.StructureKey;

class NearestFirstSearchTest {

	private static final String OVERWORLD = "minecraft:overworld";
	private static final long UNLIMITED = Long.MAX_VALUE;

	private static SearchResult runToEnd(NearestFirstSearch<?> search) {
		while (true) {
			var result = search.step(UNLIMITED);
			if (result.isPresent()) {
				return result.get();
			}
		}
	}

	private static NearestFirstSearch<FakeWorld.Placement> search(FakeWorld world, BlockXZ origin, int maxRadius, Set<String> structures) {
		return new NearestFirstSearch<>(world, new SearchRequest(OVERWORLD, origin, structures, maxRadius, 1, key -> false), new FakeClock(), new Random(0));
	}

	/** A search 1000 blocks around 0, 0; {@code lootedOrTargeted} may change while it runs. */
	private static NearestFirstSearch<FakeWorld.Placement> search(FakeWorld world, Set<String> structures, Set<StructureKey> lootedOrTargeted) {
		return new NearestFirstSearch<>(world, new SearchRequest(OVERWORLD, new BlockXZ(0, 0), structures, 1000, 1, lootedOrTargeted::contains), new FakeClock(), new Random(0));
	}

	@Test
	void findsTheOnlyStructureInRange() {
		var villages = new FakeWorld.Placement("villages", 34);
		var world = new FakeWorld().structure("minecraft:village_plains", villages, 10, -5);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("minecraft:village_plains")));

		assertEquals(new SearchResult.Found(new StructureKey(OVERWORLD, "minecraft:village_plains", new ChunkCoord(10, -5)), new BlockXZ(160, -80)), result);
	}

	@Test
	void findsTheNearestStructureAcrossPlacementsWithDifferentSpacings() {
		var small = new FakeWorld.Placement("small", 10);
		var large = new FakeWorld.Placement("large", 40);
		var world = new FakeWorld()
				// 400 blocks away, in the third ring of cells of the small placement
				.structure("mod:hut", small, 25, 0)
				// 800 blocks away, in the second ring of cells of the large placement
				.structure("mod:tower", large, 40, 30);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("mod:hut", "mod:tower")));

		assertEquals(new SearchResult.Found(new StructureKey(OVERWORLD, "mod:hut", new ChunkCoord(25, 0)), new BlockXZ(400, 0)), result);
	}

	@Test
	void prefersTheNearestStructureOverAnEarlierRingCorner() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				// ring 1, corner cell: about 430 blocks away
				.structure("mod:hut", huts, 19, 19)
				// ring 3, edge cell: 400 blocks away
				.structure("mod:hut", huts, -25, 0);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("mod:hut")));

		assertEquals(new SearchResult.Found(new StructureKey(OVERWORLD, "mod:hut", new ChunkCoord(-25, 0)), new BlockXZ(-400, 0)), result);
	}

	@Test
	void searchesEveryStructureThatSharesAPlacement() {
		var villages = new FakeWorld.Placement("villages", 34);
		var world = new FakeWorld()
				.structure("minecraft:village_plains", villages, 40, 40)
				.structure("minecraft:village_desert", villages, 5, 3);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("minecraft:village_plains", "minecraft:village_desert")));

		assertEquals(new SearchResult.Found(new StructureKey(OVERWORLD, "minecraft:village_desert", new ChunkCoord(5, 3)), new BlockXZ(80, 48)), result);
	}

	/** Both placements propose the same chunk, but only the second one generates the structure there. */
	@Test
	void findsAStructureOfTwoPlacementsWhenTheFirstOneRejectsItsChunk() {
		var rejecting = FakeWorld.Placement.rings("rejecting");
		var accepting = FakeWorld.Placement.rings("accepting");
		var world = new FakeWorld()
				.placement("mod:hut", rejecting)
				.decoy(rejecting, 10, 0)
				.structure("mod:hut", accepting, 10, 0);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("mod:hut")));

		assertEquals(new SearchResult.Found(key("mod:hut", 10, 0), new BlockXZ(160, 0)), result);
	}

	@Test
	void aStructureOfTwoPlacementsRepresentsOnlyOneType() {
		var first = FakeWorld.Placement.rings("first");
		var second = FakeWorld.Placement.rings("second");
		var world = new FakeWorld()
				.structure("mod:hut", first, 10, 0)
				.structure("mod:hut", second, 10, 0)
				.structure("mod:hut", second, 20, 0);

		assertEquals(Set.of(key("mod:hut", 10, 0), key("mod:hut", 20, 0)), drawnDestinations(world, Set.of("mod:hut"), 2, Set.of()));
	}

	@Test
	void measuresDistanceFromTheOrigin() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				.structure("mod:hut", huts, 2, 0)
				.structure("mod:hut", huts, 95, 0);

		var result = runToEnd(search(world, new BlockXZ(1500, 0), 1000, Set.of("mod:hut")));

		assertEquals(new SearchResult.Found(new StructureKey(OVERWORLD, "mod:hut", new ChunkCoord(95, 0)), new BlockXZ(1520, 0)), result);
	}

	@Test
	void ignoresStructuresBeyondTheMaxRadius() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld().structure("mod:hut", huts, 63, 0);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("mod:hut")));

		assertEquals(new SearchResult.NothingFound(), result);
	}

	@Test
	void findsAnStructureExactlyAtTheMaxRadius() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld().structure("mod:hut", huts, 0, 62);

		var result = runToEnd(search(world, new BlockXZ(0, 8), 984, Set.of("mod:hut")));

		assertEquals(new SearchResult.Found(new StructureKey(OVERWORLD, "mod:hut", new ChunkCoord(0, 62)), new BlockXZ(0, 992)), result);
	}

	@Test
	void findsNothingWhenNoSearchedStructureGeneratesInTheDimension() {
		var result = runToEnd(search(new FakeWorld(), new BlockXZ(0, 0), 1000, Set.of("minecraft:bastion_remnant")));

		assertEquals(new SearchResult.NothingFound(), result);
	}

	@Test
	void aLootedOrTargetedStructureIsNeverTheResultAndTheNextOneIs() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				.structure("mod:hut", huts, 5, 0)
				.structure("mod:hut", huts, 15, 0)
				.structure("mod:hut", huts, 45, 0);
		var lootedOrTargeted = Set.of(key("mod:hut", 5, 0), key("mod:hut", 15, 0));

		var result = runToEnd(search(world, Set.of("mod:hut"), lootedOrTargeted));

		assertEquals(new SearchResult.Found(key("mod:hut", 45, 0), new BlockXZ(720, 0)), result);
		// The others cost no chunk loading.
		assertEquals(Set.of(new ChunkCoord(45, 0)), world.testedStructureChunks());
	}

	@Test
	void findsNothingWhenEveryStructureInRangeIsLootedOrTargeted() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				.structure("mod:hut", huts, 5, 0)
				.structure("mod:hut", huts, 15, 0);

		var result = runToEnd(search(world, Set.of("mod:hut"), Set.of(key("mod:hut", 5, 0), key("mod:hut", 15, 0))));

		assertEquals(new SearchResult.NothingFound(), result);
	}

	@Test
	void aLootedStructureDoesNotSetAsideAnotherThatSharesItsStartChunk() {
		var shared = new FakeWorld.Placement("shared", 10);
		var world = new FakeWorld()
				.structure("mod:hut", shared, 25, 0)
				.structure("mod:tower", shared, 25, 0);

		var result = runToEnd(search(world, Set.of("mod:hut", "mod:tower"), Set.of(key("mod:hut", 25, 0))));

		assertEquals(new SearchResult.Found(key("mod:tower", 25, 0), new BlockXZ(400, 0)), result);
	}

	@Test
	void aStructureLootedOrTargetedWhileItsChunkLoadsGivesWayToTheNextOne() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				.structure("mod:hut", huts, 5, 0)
				.structure("mod:hut", huts, 15, 0)
				.loading(1);
		Set<StructureKey> lootedOrTargeted = new HashSet<>();
		var search = search(world, Set.of("mod:hut"), lootedOrTargeted);

		assertEquals(Optional.empty(), search.step(UNLIMITED));
		assertTrue(search.isWaiting());
		lootedOrTargeted.add(key("mod:hut", 5, 0));

		assertEquals(new SearchResult.Found(key("mod:hut", 15, 0), new BlockXZ(240, 0)), runToEnd(search));
	}

	@Test
	void aStructureLootedOrTargetedAfterItWasFoundGivesWayToTheNextOneOfItsType() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				.structure("mod:hut", huts, 5, 0)
				.structure("mod:hut", huts, 45, 0)
				.structure("mod:tower", new FakeWorld.Placement("towers", 34), 0, 20);
		Set<StructureKey> drawn = new HashSet<>();
		var random = new Random(0);
		for (int i = 0; i < 100; i++) {
			Set<StructureKey> lootedOrTargeted = new HashSet<>();
			var request = new SearchRequest(OVERWORLD, new BlockXZ(0, 0), Set.of("mod:hut", "mod:tower"), 1000, 2, lootedOrTargeted::contains);
			var search = new NearestFirstSearch<>(world.loading(1), request, new FakeClock(), random);
			// The nearest hut loads, then is found; the tower loads.
			assertEquals(Optional.empty(), search.step(UNLIMITED));
			assertEquals(Optional.empty(), search.step(UNLIMITED));
			lootedOrTargeted.add(key("mod:hut", 5, 0));
			if (runToEnd(search) instanceof SearchResult.Found found) {
				drawn.add(found.structure());
			}
		}

		assertEquals(Set.of(key("mod:hut", 45, 0), key("mod:tower", 0, 20)), drawn);
	}

	@Test
	void eachStepStopsOnceItsBudgetIsSpent() {
		var clock = new FakeClock();
		var huts = new FakeWorld.Placement("huts", 2);
		// Every presence test costs 1 ms; the only structure is far away.
		var world = new FakeWorld(clock, 1_000_000).structure("mod:hut", huts, 50, 0);
		var search = new NearestFirstSearch<>(world, new SearchRequest(OVERWORLD, new BlockXZ(0, 0), Set.of("mod:hut"), 1000, 1, key -> false), clock, new Random(0));

		int steps = 0;
		SearchResult result = null;
		while (result == null) {
			long before = clock.nanoTime();
			result = search.step(3_000_000).orElse(null);
			assertTrue(clock.nanoTime() - before <= 3_000_000, "a step overran its budget");
			steps++;
		}

		assertEquals(new SearchResult.Found(key("mod:hut", 50, 0), new BlockXZ(800, 0)), result);
		assertTrue(steps > 1, "the search should need several steps");
	}

	@Test
	void producingCandidatesCountsInTheBudget() {
		var clock = new FakeClock();
		// 40 structures of 40 placements, whose first batches cost 1 ms each.
		var world = new FakeWorld(clock, 0).batchCost(1_000_000);
		Set<String> structures = new HashSet<>();
		for (int i = 0; i < 40; i++) {
			structures.add("mod:hut_" + i);
			world.placement("mod:hut_" + i, new FakeWorld.Placement("huts_" + i, 100));
		}
		var search = new NearestFirstSearch<>(world, new SearchRequest(OVERWORLD, new BlockXZ(0, 0), structures, 1000, 1, key -> false), clock, new Random(0));

		SearchResult result = null;
		while (result == null) {
			long before = clock.nanoTime();
			result = search.step(3_000_000).orElse(null);
			assertTrue(clock.nanoTime() - before <= 3_000_000, "a step overran its budget");
		}

		assertEquals(new SearchResult.NothingFound(), result);
	}

	@Test
	void aStepEndsWithoutWaitingForAChunkThatLoads() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				.structure("mod:hut", huts, 5, 0)
				.structure("mod:hut", huts, 15, 0)
				.loading(2);
		var search = search(world, new BlockXZ(0, 0), 1000, Set.of("mod:hut"));

		assertEquals(Optional.empty(), search.step(UNLIMITED));
		assertTrue(search.isWaiting());
		assertEquals(Optional.empty(), search.step(UNLIMITED));
		assertTrue(search.isWaiting());

		// The nearest one still wins, although its chunk took time to load.
		assertEquals(Optional.of(new SearchResult.Found(key("mod:hut", 5, 0), new BlockXZ(80, 0))), search.step(UNLIMITED));
	}

	@Test
	void aCancelledSearchEndsAsCancelled() {
		var clock = new FakeClock();
		var huts = new FakeWorld.Placement("huts", 2);
		var world = new FakeWorld(clock, 1_000_000).structure("mod:hut", huts, 50, 0);
		var search = new NearestFirstSearch<>(world, new SearchRequest(OVERWORLD, new BlockXZ(0, 0), Set.of("mod:hut"), 1000, 1, key -> false), clock, new Random(0));

		assertEquals(Optional.empty(), search.step(3_000_000));
		search.cancel();

		assertEquals(Optional.of(new SearchResult.Cancelled()), search.step(3_000_000));
	}

	@Test
	void cancellingAnEndedSearchKeepsItsResult() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld().structure("mod:hut", huts, 5, 0);
		var search = search(world, new BlockXZ(0, 0), 1000, Set.of("mod:hut"));
		var found = runToEnd(search);

		search.cancel();

		assertEquals(Optional.of(found), search.step(UNLIMITED));
	}

	@Test
	void findsTheNearestStructureOfAConcentricRingsPlacement() {
		var strongholds = FakeWorld.Placement.rings("strongholds");
		var world = new FakeWorld()
				.decoy(strongholds, 1, 1)
				.structure("minecraft:stronghold", strongholds, 40, 40)
				.structure("minecraft:stronghold", strongholds, -30, 10)
				.structure("minecraft:stronghold", strongholds, 70, 0);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("minecraft:stronghold")));

		assertEquals(new SearchResult.Found(key("minecraft:stronghold", -30, 10), new BlockXZ(-480, 160)), result);
	}

	@Test
	void findsTheNearestStructureOfAPlacementWithoutAKnownLayout() {
		var odd = FakeWorld.Placement.everyChunk("odd");
		var huts = new FakeWorld.Placement("huts", 34);
		var world = new FakeWorld()
				.structure("mod:odd", odd, 12, -9)
				.structure("mod:odd", odd, 3, 20)
				.structure("mod:hut", huts, 30, 30);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("mod:odd", "mod:hut")));

		assertEquals(new SearchResult.Found(key("mod:odd", 12, -9), new BlockXZ(192, -144)), result);
	}

	@Test
	void findsNothingInAnEmptyPlacementWithoutAKnownLayout() {
		var odd = FakeWorld.Placement.everyChunk("odd");
		var world = new FakeWorld().placement("mod:odd", odd);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 200, Set.of("mod:odd")));

		assertEquals(new SearchResult.NothingFound(), result);
	}

	/** The Destinations of 100 searches that differ only by their random draw. */
	private static Set<StructureKey> drawnDestinations(FakeWorld world, Set<String> structures, int candidateTypes, Set<StructureKey> setAside) {
		Set<StructureKey> drawn = new HashSet<>();
		// Shared: the first draws of generators with neighbouring seeds are alike.
		var random = new Random(0);
		for (int i = 0; i < 100; i++) {
			var request = new SearchRequest(OVERWORLD, new BlockXZ(0, 0), structures, 1000, candidateTypes, setAside::contains);
			if (runToEnd(new NearestFirstSearch<>(world, request, new FakeClock(), random)) instanceof SearchResult.Found found) {
				assertEquals(found.structure().startChunk().minBlock(), found.pos());
				drawn.add(found.structure());
			}
		}
		return drawn;
	}

	@Test
	void drawsAnyOfTheThreeNearestTypesAndNoOther() {
		var world = new FakeWorld()
				.structure("mod:hut", new FakeWorld.Placement("huts", 10), 45, 0)
				.structure("mod:tower", new FakeWorld.Placement("towers", 34), 0, 20)
				.structure("mod:camp", new FakeWorld.Placement("camps", 20), -30, 0)
				.structure("mod:ruin", new FakeWorld.Placement("ruins", 40), 5, 5);

		assertEquals(Set.of(key("mod:ruin", 5, 5), key("mod:tower", 0, 20), key("mod:camp", -30, 0)),
				drawnDestinations(world, Set.of("mod:hut", "mod:tower", "mod:camp", "mod:ruin"), 3, Set.of()));
	}

	@Test
	void aTypeCountsOnceAndIsRepresentedByItsNearestStructure() {
		var villages = new FakeWorld.Placement("villages", 10);
		var world = new FakeWorld()
				.structure("minecraft:village_plains", villages, 5, 0)
				.structure("minecraft:village_desert", villages, 0, 12)
				.structure("minecraft:village_plains", villages, -15, 0)
				.structure("mod:tower", new FakeWorld.Placement("towers", 34), 0, 40);

		assertEquals(Set.of(key("minecraft:village_plains", 5, 0), key("mod:tower", 0, 40)),
				drawnDestinations(world, Set.of("minecraft:village_plains", "minecraft:village_desert", "mod:tower"), 2, Set.of()));
	}

	@Test
	void anotherStructureRepresentsTheTypeWhenTheNearestIsSetAside() {
		var villages = new FakeWorld.Placement("villages", 10);
		var world = new FakeWorld()
				.structure("minecraft:village_plains", villages, 5, 0)
				.structure("minecraft:village_desert", villages, 0, 12)
				.structure("mod:tower", new FakeWorld.Placement("towers", 34), 0, 40);

		assertEquals(Set.of(key("minecraft:village_desert", 0, 12), key("mod:tower", 0, 40)),
				drawnDestinations(world, Set.of("minecraft:village_plains", "minecraft:village_desert", "mod:tower"), 2, Set.of(key("minecraft:village_plains", 5, 0))));
	}

	@Test
	void anExcludedStructureLeavesItsTypeToTheOthersOfItsSet() {
		var villages = new FakeWorld.Placement("villages", 10);
		var world = new FakeWorld()
				.structure("minecraft:village_plains", villages, 5, 0)
				.structure("minecraft:village_desert", villages, 0, 12);

		// An excluded structure is not among those searched.
		assertEquals(Set.of(key("minecraft:village_desert", 0, 12)), drawnDestinations(world, Set.of("minecraft:village_desert"), 3, Set.of()));
	}

	@Test
	void drawsAmongTheTypesInRangeWhenThereAreFewerThanWanted() {
		var world = new FakeWorld()
				.structure("mod:hut", new FakeWorld.Placement("huts", 10), 5, 0)
				.structure("mod:tower", new FakeWorld.Placement("towers", 34), 0, 40)
				.structure("mod:ruin", new FakeWorld.Placement("ruins", 40), 63, 0);

		assertEquals(Set.of(key("mod:hut", 5, 0), key("mod:tower", 0, 40)),
				drawnDestinations(world, Set.of("mod:hut", "mod:tower", "mod:ruin"), 3, Set.of()));
	}

	@Test
	void stopsAsSoonAsEnoughTypesAreFound() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				.structure("mod:hut", huts, 5, 0)
				.structure("mod:hut", huts, 15, 0)
				.structure("mod:tower", new FakeWorld.Placement("towers", 34), 0, 20)
				.structure("mod:camp", new FakeWorld.Placement("camps", 20), -30, 0);

		drawnDestinations(world, Set.of("mod:hut", "mod:tower", "mod:camp"), 2, Set.of());

		// Neither the second hut, whose type is found, nor the camp, farther than both types.
		assertEquals(Set.of(new ChunkCoord(5, 0), new ChunkCoord(0, 20)), world.testedStructureChunks());
	}

	@Test
	void eachStepKeepsToItsBudgetWhileSeveralTypesAreSearched() {
		var clock = new FakeClock();
		var world = new FakeWorld(clock, 1_000_000).batchCost(1_000_000)
				.structure("mod:hut", new FakeWorld.Placement("huts", 2), 1, 0)
				.structure("mod:tower", new FakeWorld.Placement("towers", 3), 20, 0)
				.structure("mod:camp", new FakeWorld.Placement("camps", 4), 0, 40);
		var request = new SearchRequest(OVERWORLD, new BlockXZ(0, 0), Set.of("mod:hut", "mod:tower", "mod:camp"), 1000, 3, key -> false);
		var search = new NearestFirstSearch<>(world, request, clock, new Random(0));

		int steps = 0;
		Optional<SearchResult> result = Optional.empty();
		while (result.isEmpty()) {
			long before = clock.nanoTime();
			result = search.step(3_000_000);
			assertTrue(clock.nanoTime() - before <= 3_000_000, "a step overran its budget");
			steps++;
		}

		assertTrue(steps > 10, "the search should need many steps, took " + steps);
		assertEquals(Set.of(new ChunkCoord(1, 0), new ChunkCoord(20, 0), new ChunkCoord(0, 40)), world.testedStructureChunks());
	}

	private static StructureKey key(String structureId, int chunkX, int chunkZ) {
		return new StructureKey(OVERWORLD, structureId, new ChunkCoord(chunkX, chunkZ));
	}

}
