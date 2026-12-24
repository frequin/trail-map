package io.github.frequin.trailmap.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** The Trail Map has its client-side item definition, model and 16x16 texture. */
class ItemAssetsTest {

	private static InputStream open(String path) {
		InputStream in = ItemAssetsTest.class.getResourceAsStream(path);
		assertNotNull(in, path + " is missing");
		return in;
	}

	private static JsonObject json(String path) throws Exception {
		try (InputStream in = open(path)) {
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	@Test
	void trailMapHasModelAndTexture() throws Exception {
		JsonObject definition = json("/assets/trail_map/items/trail_map.json");
		assertEquals("trail_map:item/trail_map", definition.getAsJsonObject("model").get("model").getAsString());

		JsonObject model = json("/assets/trail_map/models/item/trail_map.json");
		assertEquals("trail_map:item/trail_map", model.getAsJsonObject("textures").get("layer0").getAsString());

		try (InputStream in = open("/assets/trail_map/textures/item/trail_map.png")) {
			BufferedImage texture = ImageIO.read(in);
			assertNotNull(texture, "trail_map.png is not an image");
			assertEquals(16, texture.getWidth());
			assertEquals(16, texture.getHeight());
		}
	}

}
