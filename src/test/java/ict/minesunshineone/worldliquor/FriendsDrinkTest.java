package ict.minesunshineone.worldliquor;

import ict.minesunshineone.worldliquor.compat.FallbackProviders;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;

import static ict.minesunshineone.worldliquor.compat.YamlNodes.yaml;

/** Pack contract exercised by ItemLabelsOverlayTest, including resource-less builds. */
final class FriendsDrinkTest {
    private static final String CONFIG = "configuration/world_liquor/";
    private static final String ID = "smc:friends_drink";
    private static final String SHOW = "show:kaleidoscope_tavern/drink/smc/friends_drink/";
    private static final String GREEN = "kaleidoscope_tavern:cocktail_ingredient_dark_green";
    private static final String BOTTLE = "kaleidoscope_tavern:empty_bottle";
    private static final String DRINK = "kaleidoscope_tavern:drink";

    static void verify(ZipFile zip, Path providers) throws IOException {
        var drinks = config(zip, "drinks");
        var item = at(drinks, "items", ID);
        check(((List<?>) at(item, "settings").get("tags")).contains(GREEN), "empty dark green tag");
        var jerk = at(config(zip, "shaker_recipes"), "kaleidoscope_tavern:recipes", "kaleidoscope_world_liquor:shaker/jerk");
        check(List.of("#" + GREEN, "#" + GREEN, "#" + GREEN).equals(jerk.get("ingredients"))
                && "kaleidoscope_world_liquor:jerk".equals(jerk.get("result")), "original shaker recipe");
        check(at(config(zip, "cocktail_ingredients"), "kaleidoscope_tavern:cocktail_ingredients", ID)
                .equals(Map.of("container", BOTTLE, "minimum_quality", 4, "metadata_only", true)), "shaker quality and return");
        check(at(drinks, "kaleidoscope_tavern:barrel_recipes", "kaleidoscope_world_liquor:barrel/friends_drink")
                .equals(Map.of("fluid", "minecraft:water", "ingredients", List.of("minecraft:wheat", "minecraft:sugar_cane"),
                        "carriers", List.of(BOTTLE), "result", ID, "unit_time", 2400)), "barrel recipe");
        check(at(item, "behavior").equals(Map.of("type", DRINK, "block", ID, "drinkable", true)), "drink and place");
        check(BOTTLE.equals(at(item, "settings").get("craft_remainder"))
                && BOTTLE.equals(at(item, "data", "$$>=1.21.2", "use_remainder").get("id")), "empty bottle");
        check(at(drinks, "blocks", ID, "behavior").equals(Map.of("type", DRINK, "bottled", true, "max_count", 4)), "bottle quality");
        var components = at(item, "data", "components");
        check("drink".equals(at(components, "$$>=1.21.2", "minecraft:consumable").get("animation"))
                && Boolean.TRUE.equals(at(components, "$$<1.21.2", "minecraft:food").get("can_always_eat")), "versioned drinking");
        boolean resources = zip.getEntry("resourcepack/assets/smc/models/item/ice_tea.json") != null;
        if (resources) {
            for (String asset : List.of("models/item/friends_drink.json", "textures/item/friends_drink.png", "textures/block/friends_drink.png")) {
                check(zip.getEntry("resourcepack/assets/smc/" + asset) != null, asset);
            }
        }
        for (int i = 1; i <= 4; i++) {
            String model = "block/brew/drink/friends_drink/count" + i;
            check(("smc:" + model).equals(at(drinks, "items", SHOW + i).get("model")), "placed bottle " + i);
            if (resources) {
                check(zip.getEntry("resourcepack/assets/smc/models/" + model + ".json") != null, model);
            }
        }
        for (String kind : List.of("bar", "cellar")) {
            var cabinet = at(config(zip, kind + "_cabinets"), "kaleidoscope_tavern:cabinet_items", "kaleidoscope_world_liquor:" + kind + "_cabinet");
            check((SHOW + 1).equals(at(cabinet, "display_items").get(ID)), kind + " display");
            check(!(cabinet.get("blocked") instanceof List<?> blocked && blocked.contains(ID)), kind + " admission");
        }
        check(!((List<?>) at(config(zip, "cabinet_additions"), "kaleidoscope_tavern:cabinet_items",
                "kaleidoscope_world_liquor:cellar_cabinet_blocked").get("blocked")).contains(ID), "base cellar admission");
        var profile = at(drinks, "kaleidoscope_tavern:effects", ID);
        check("seconds".equals(profile.get("duration-unit")), "effect unit");
        var levels = at(profile, "levels");
        int[] seconds = {30, 45, 30, 30, 20, 10};
        for (int i = 1; i <= seconds.length; i++) {
            var primary = effect(i == 1 ? "minecraft:hunger" : "kaleidoscope_tavern:slightly_tipsy", seconds[i - 1]);
            var expected = i < 3 ? List.of(primary) : List.of(primary, effect("smc:ohh_ye_ye", 187 * (i - 2)));
            check(expected.equals(levels.get(String.valueOf(i))), "effects at quality " + i);
        }
        verifyProviders(zip, providers, drinks);
    }

    private static void verifyProviders(ZipFile zip, Path providers, Map<?, ?> original) throws IOException {
        Path pack = providers.resolve("local"), external = providers.resolve("smc");
        Path file = pack.resolve(CONFIG + "drinks.yml");
        Files.createDirectories(file.getParent());
        try (var input = zip.getInputStream(zip.getEntry(CONFIG + "drinks.yml"))) {
            Files.copy(input, file);
        }
        Path source = external.resolve("configuration/provider.yml");
        Files.createDirectories(source.getParent());
        Files.writeString(source, "items:\n  friends_drink: {enable: false}\n");
        check(FallbackProviders.apply(pack) == 0, "disabled external provider");
        Files.writeString(source, "items:\n  friends_drink: {material: paper}\n  " + SHOW + "2: {material: paper}\n");
        check(FallbackProviders.apply(pack) == 2, "external item and one display");
        Map<?, ?> selected = yaml().load(Files.readString(file));
        var active = at(selected, "items");
        check(!active.containsKey(ID) && !active.containsKey(SHOW + 2) && active.containsKey(SHOW + 1)
                && active.containsKey("smc:ice_tea") && at(selected, "blocks").containsKey(ID), "independent fallback IDs");
        check(FallbackProviders.apply(pack) == 0, "stable provider selection");
        Files.writeString(source, "blocks:\n  smc:friends_drink: {}\n");
        check(FallbackProviders.apply(pack) == 3, "switch to block-only provider");
        selected = yaml().load(Files.readString(file));
        check(!at(selected, "blocks").containsKey(ID) && at(selected, "items").containsKey(ID), "external block only");
        Files.delete(source);
        check(FallbackProviders.apply(pack) == 1 && original.equals(yaml().load(Files.readString(file))), "restore original definitions");

        String asset = "resourcepack/assets/smc/models/item/friends_drink.json";
        if (zip.getEntry(asset) == null) return;
        Path localModel = pack.resolve(asset), externalModel = external.resolve(asset);
        Files.createDirectories(localModel.getParent());
        Files.createDirectories(externalModel.getParent());
        Files.writeString(localModel, "{\"parent\":\"custom:bottle\"}");
        Files.writeString(externalModel, "{}");
        check(FallbackProviders.apply(pack) == 1 && !Files.exists(localModel)
                && FallbackProviders.parkedAsset(pack, asset), "park conflicting model");
        Files.delete(externalModel);
        check(FallbackProviders.apply(pack) == 1 && Files.readString(localModel).contains("custom:bottle"), "restore custom model");
    }

    private static Map<String, Object> effect(String id, int seconds) {
        return Map.of("effect", id, "duration", seconds, "amplifier", 0, "probability", 1.0);
    }

    private static Map<?, ?> config(ZipFile zip, String name) throws IOException {
        try (var input = zip.getInputStream(zip.getEntry(CONFIG + name + ".yml"))) {
            return yaml().load(input);
        }
    }

    private static Map<?, ?> at(Map<?, ?> map, String... keys) {
        for (String key : keys) {
            if (!(map.get(key) instanceof Map<?, ?> child)) throw new AssertionError("Missing " + key);
            map = child;
        }
        return map;
    }

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError("Friends drink: " + label);
    }
}
