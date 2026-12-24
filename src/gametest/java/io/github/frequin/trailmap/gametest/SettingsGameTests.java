package io.github.frequin.trailmap.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.SharedConstants;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import io.github.frequin.trailmap.settings.TrailMapSettings;

/**
 * Settings: default values, then changes by datapack and {@code /reload}. Each reload test has its own environment,
 * hence its own batch: a reload changes the values for every test running at the same time.
 */
public class SettingsGameTests {

	private static final TrailMapSettings SPEC_DEFAULTS = new TrailMapSettings(0.1, 2500, 3);

	/** Each one is invalid for a single reason. */
	private static final List<String> INVALID_FILES = List.of(
			"{ \"chance\": 1.5 }",
			"{ \"chance\": -0.1 }",
			"{ \"chance\": \"high\" }",
			"{ \"search_radius\": 0 }",
			"{ \"search_radius\": 99.5 }",
			"{ \"search_radius\": 1e12 }",
			"{ \"candidate_types\": 0 }",
			"{ \"candidate_types\": 2.5 }",
			"[]",
			"{ oops");

	@GameTest
	public void defaultsAreTenPercent2500BlocksAnd3Types(GameTestHelper helper) {
		assertSettings(helper, SPEC_DEFAULTS);
		helper.succeed();
	}

	@GameTest(environment = "trail_map-gametest:reload_settings", maxTicks = 1200)
	public void aDatapackChangesTheSettingsOnReload(GameTestHelper helper) {
		Path pack = pack(helper, "trail_map_test_settings");
		helper.startSequence()
			.thenExecute(() -> {
				writeSettings(pack, "{ \"chance\": 0.5, \"search_radius\": 1000, \"candidate_types\": 5 }");
				reload(helper);
			})
			.thenWaitUntil(() -> assertSettings(helper, new TrailMapSettings(0.5, 1000, 5)))
			.thenExecute(() -> {
				writeSettings(pack, "{ \"candidate_types\": 1 }");
				reload(helper);
			})
			// Missing fields take the default value.
			.thenWaitUntil(() -> assertSettings(helper, new TrailMapSettings(0.1, 2500, 1)))
			.thenExecute(() -> {
				delete(pack);
				reload(helper);
			})
			.thenWaitUntil(() -> assertSettings(helper, SPEC_DEFAULTS))
			.thenSucceed();
	}

	@GameTest(environment = "trail_map-gametest:reload_invalid_settings", maxTicks = 6000)
	public void anInvalidFileIsLoggedAndKeepsThePreviousSettings(GameTestHelper helper) {
		TrailMapSettings previous = new TrailMapSettings(0.5, 1000, 5);
		Path pack = pack(helper, "trail_map_test_invalid_settings");
		ErrorLog errors = ErrorLog.open();
		GameTestSequence sequence = helper.startSequence()
			.thenExecute(() -> {
				writeSettings(pack, "{ \"chance\": 0.5, \"search_radius\": 1000, \"candidate_types\": 5 }");
				reload(helper);
			})
			.thenWaitUntil(() -> assertSettings(helper, previous));
		for (String invalid : INVALID_FILES) {
			sequence
				.thenExecute(() -> {
					errors.messages.clear();
					writeSettings(pack, invalid);
					reload(helper);
				})
				.thenWaitUntil(() -> helper.assertTrue(errors.messages.stream().anyMatch(message -> message.contains("trail_map:settings.json")),
						"no error logged for " + invalid))
				.thenExecute(() -> assertSettings(helper, previous));
		}
		sequence
			.thenExecute(() -> {
				errors.stop();
				delete(pack);
				reload(helper);
			})
			.thenWaitUntil(() -> assertSettings(helper, SPEC_DEFAULTS))
			.thenSucceed();
	}

	private static void assertSettings(GameTestHelper helper, TrailMapSettings expected) {
		helper.assertTrue(TrailMapSettings.current().equals(expected), "expected " + expected + ", got " + TrailMapSettings.current());
	}

	private static void reload(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		try {
			server.getCommands().getDispatcher().execute("reload", server.createCommandSourceStack().withSuppressedOutput());
		} catch (CommandSyntaxException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Creates an empty datapack in the world's datapacks folder, found by the next {@code /reload}. */
	private static Path pack(GameTestHelper helper, String name) {
		Path pack = helper.getLevel().getServer().getWorldPath(LevelResource.DATAPACK_DIR).resolve(name);
		delete(pack);
		int format = SharedConstants.DATA_PACK_FORMAT_MAJOR;
		write(pack.resolve("pack.mcmeta"), "{ \"pack\": { \"description\": \"" + name + "\", \"min_format\": " + format + ", \"max_format\": " + format + " } }");
		return pack;
	}

	private static void writeSettings(Path pack, String contents) {
		write(pack.resolve("data/trail_map/settings.json"), contents);
	}

	private static void write(Path file, String contents) {
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, contents);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void delete(Path directory) {
		if (!Files.exists(directory)) {
			return;
		}
		try (Stream<Path> paths = Files.walk(directory)) {
			for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
				Files.delete(path);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Collects the errors written to the game log. */
	private static final class ErrorLog extends AbstractAppender {

		final List<String> messages = new CopyOnWriteArrayList<>();

		private ErrorLog() {
			super("trail_map_test_errors", null, null, true, Property.EMPTY_ARRAY);
		}

		static ErrorLog open() {
			ErrorLog log = new ErrorLog();
			log.start();
			((Logger) LogManager.getRootLogger()).addAppender(log);
			return log;
		}

		@Override
		public void append(LogEvent event) {
			if (event.getLevel() == Level.ERROR) {
				messages.add(event.getMessage().getFormattedMessage());
			}
		}

		@Override
		public void stop() {
			((Logger) LogManager.getRootLogger()).removeAppender(this);
			super.stop();
		}
	}
}
