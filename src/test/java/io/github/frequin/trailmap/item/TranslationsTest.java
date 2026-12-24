package io.github.frequin.trailmap.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** Texts of the mod, in fr_fr and en_us. */
class TranslationsTest {

	private static JsonObject lang(String code) throws Exception {
		String path = "/assets/trail_map/lang/" + code + ".json";
		try (InputStream in = TranslationsTest.class.getResourceAsStream(path)) {
			assertNotNull(in, path + " is missing");
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	private static void assertText(JsonObject lang, String key, String expected) {
		assertNotNull(lang.get(key), key + " is missing");
		assertEquals(expected, lang.get(key).getAsString(), key);
	}

	@Test
	void bothLanguagesHaveTheSameKeys() throws Exception {
		assertEquals(lang("en_us").keySet(), lang("fr_fr").keySet());
	}

	@Test
	void frenchNameAndTooltip() throws Exception {
		JsonObject fr = lang("fr_fr");
		assertText(fr, "item.trail_map.trail_map", "Carte de piste");
		assertText(fr, "item.trail_map.trail_map.tooltip", "Utiliser dans l'Overworld pour trouver une structure proche");
	}

	@Test
	void englishNameAndTooltip() throws Exception {
		JsonObject en = lang("en_us");
		assertText(en, "item.trail_map.trail_map", "Trail Map");
		assertText(en, "item.trail_map.trail_map.tooltip", "Use in the Overworld to find a nearby structure");
	}

	@Test
	void openingMessages() throws Exception {
		JsonObject fr = lang("fr_fr");
		assertText(fr, "trail_map.opening.searching", "La carte cherche une structure…");
		assertText(fr, "trail_map.opening.nothing_found", "La carte ne trouve aucune structure proche. Réessayez plus loin");
		assertText(fr, "trail_map.opening.wrong_dimension", "La carte ne fonctionne que dans l'Overworld");
		assertText(fr, "trail_map.opening.interrupted", "La carte doit rester en main pendant la recherche");
		JsonObject en = lang("en_us");
		assertText(en, "trail_map.opening.searching", "The map is searching for a structure…");
		assertText(en, "trail_map.opening.nothing_found", "The map finds no structure nearby. Try again farther away");
		assertText(en, "trail_map.opening.wrong_dimension", "The map only works in the Overworld");
		assertText(en, "trail_map.opening.interrupted", "The map must stay in your hand during the search");
	}

}
