package io.github.frequin.trailmap.map;

import java.util.Arrays;
import java.util.stream.Collectors;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** Names of structures: Minecraft has none. */
final class StructureNames {

	private StructureNames() {
	}

	/** Translation of {@code structure.<namespace>.<path>}, or a name made from the path for a client that lacks it. */
	static Component of(Identifier structure) {
		return Component.translatableWithFallback(Util.makeDescriptionId("structure", structure), readable(structure.getPath()));
	}

	/** {@code old_ruins/sunken-library} gives "Old Ruins Sunken Library". */
	private static String readable(String path) {
		return Arrays.stream(path.split("[^a-z0-9]+"))
				.filter(word -> !word.isEmpty())
				.map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1))
				.collect(Collectors.joining(" "));
	}

}
