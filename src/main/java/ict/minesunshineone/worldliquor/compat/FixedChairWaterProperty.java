package ict.minesunshineone.worldliquor.compat;

import net.momirealms.craftengine.bukkit.item.behavior.BlockItemBehavior;
import net.momirealms.craftengine.core.block.ImmutableBlockState;
import net.momirealms.craftengine.core.block.property.BooleanProperty;
import net.momirealms.craftengine.core.block.property.Properties;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.item.behavior.ItemBehaviors;
import net.momirealms.craftengine.core.util.Key;

/** Keep the saved waterlogged byte and both legacy state keys without subclassing CE properties. */
public final class FixedChairWaterProperty {
    public static final String TYPE = "kaleidoscope_world_liquor:legacy_chair_water";
    static final String ITEM_TYPE = "kaleidoscope_world_liquor:fixed_chair_item";
    private static final BooleanProperty DRY = BooleanProperty.create("waterlogged", false);
    private static final BooleanProperty WET = BooleanProperty.create("waterlogged", true);

    private FixedChairWaterProperty() { }

    public static boolean matches(ImmutableBlockState state) {
        var property = state.<Boolean>getProperty("waterlogged");
        return property == DRY || property == WET;
    }

    public static void register() {
        Properties.<Boolean>register(Key.of(TYPE), (name, config) -> {
            if (!name.equals("waterlogged")) throw new IllegalArgumentException("Expected chair waterlogged property");
            return switch (config.getString("default", "false")) {
                case "false" -> DRY;
                case "true" -> WET;
                default -> throw new IllegalArgumentException("Invalid fixed chair water property");
            };
        });
        ItemBehaviors.register(Key.of(ITEM_TYPE), (pack, path, id, section) ->
                new BlockItemBehavior(section.getNonNullIdentifier("block")) {
                    @Override protected ImmutableBlockState updateBlockStateProperties(ImmutableBlockState state, Item item) {
                        // Runs after CE's automatic waterlogging and the held item's state component.
                        return super.updateBlockStateProperties(state, item).with(state.<Boolean>getProperty("waterlogged"), false);
                    }
                });
    }
}
