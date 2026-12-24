package io.github.frequin.trailmap.memory;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import io.github.frequin.trailmap.TrailMap;
import io.github.frequin.trailmap.domain.ChunkCoord;
import io.github.frequin.trailmap.domain.StructureKey;

/**
 * The looted and targeted structures of a world, in every dimension, shared by all its players and saved with it. A
 * structure never stops being looted or targeted. Server thread only.
 */
public final class StructureMemory extends SavedData {

	private static final Codec<StructureKey> STRUCTURE = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("dimension").forGetter(StructureKey::dimension),
			Codec.STRING.fieldOf("structure").forGetter(StructureKey::structureId),
			ChunkPos.CODEC.fieldOf("start_chunk").forGetter(key -> new ChunkPos(key.startChunk().x(), key.startChunk().z()))
	).apply(instance, (dimension, structure, chunk) -> new StructureKey(dimension, structure, new ChunkCoord(chunk.x(), chunk.z()))));

	private static final Codec<Set<StructureKey>> STRUCTURES = STRUCTURE.listOf().xmap(LinkedHashSet::new, List::copyOf);

	private static final Codec<StructureMemory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			STRUCTURES.fieldOf("looted").forGetter(memory -> memory.looted),
			STRUCTURES.fieldOf("targeted").forGetter(memory -> memory.targeted)
	).apply(instance, StructureMemory::new));

	/** No data fixer: the content is the mod's own. */
	public static final SavedDataType<StructureMemory> TYPE = new SavedDataType<>(TrailMap.id("structures"), StructureMemory::new, CODEC, null);

	private final Set<StructureKey> looted;
	private final Set<StructureKey> targeted;

	private StructureMemory() {
		this(new LinkedHashSet<>(), new LinkedHashSet<>());
	}

	private StructureMemory(Set<StructureKey> looted, Set<StructureKey> targeted) {
		this.looted = looted;
		this.targeted = targeted;
	}

	/** The memory of the server's world. */
	public static StructureMemory of(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	/** Whether the structure is looted or targeted: it can no longer be a Destination. */
	public boolean isLootedOrTargeted(StructureKey structure) {
		return looted.contains(structure) || targeted.contains(structure);
	}

	public void markLooted(StructureKey structure) {
		if (looted.add(structure)) {
			setDirty();
		}
	}

	public void markTargeted(StructureKey structure) {
		if (targeted.add(structure)) {
			setDirty();
		}
	}

}
