package se.sandr.npcexamine;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

@ConfigGroup(NpcExamineConfig.GROUP)
public interface NpcExamineConfig extends Config
{
    String GROUP = "npcexaminepopup";
    int MIN_FONT_SIZE = 10;
    int MAX_FONT_SIZE = 18;
    int MIN_ITEM_ICON_SIZE = 12;
    int MAX_ITEM_ICON_SIZE = 32;

    @ConfigSection(name = "Appearance", description = "Customize the popup header, text and icons.", position = 0)
    String APPEARANCE = "appearance";

    @ConfigSection(name = "Overview", description = "Choose what appears on the Overview tab.", position = 1)
    String OVERVIEW = "overview";

    @ConfigSection(name = "Drop tables", description = "Customize the drop rows shown in the popup.", position = 2)
    String DROPS = "drops";

    @Range(min = MIN_FONT_SIZE, max = MAX_FONT_SIZE)
    @ConfigItem(keyName = "fontSize", name = "Text size", description = "Base text size in pixels.", section = APPEARANCE, position = 0)
    default int fontSize() { return 12; }

    @ConfigItem(keyName = "showItemIcons", name = "Item icons", description = "Show item images next to drop names.", section = APPEARANCE, position = 1)
    default boolean showItemIcons() { return true; }

    @Range(min = MIN_ITEM_ICON_SIZE, max = MAX_ITEM_ICON_SIZE)
    @ConfigItem(keyName = "itemIconSize", name = "Item icon size", description = "Maximum width of item icons in pixels.", section = APPEARANCE, position = 2)
    default int itemIconSize() { return 20; }

    @ConfigItem(keyName = "showStatIcons", name = "Combat icons", description = "Show icons for stats and weaknesses. Turning this off uses text.", section = APPEARANCE, position = 3)
    default boolean showStatIcons() { return true; }

    @ConfigItem(keyName = "showHealthBar", name = "Max HP bar", description = "Show the NPC's maximum hitpoints next to its name.", section = APPEARANCE, position = 4)
    default boolean showHealthBar() { return true; }

    @ConfigItem(keyName = "showCombatLevel", name = "Combat level", description = "Show the NPC's combat level in the header.", section = APPEARANCE, position = 5)
    default boolean showCombatLevel() { return true; }

    @ConfigItem(keyName = "overviewMaxHit", name = "Max hit", description = "Show the NPC's maximum hit in Overview.", section = OVERVIEW, position = 0)
    default boolean overviewMaxHit() { return true; }

    // Keep the key of the Overview tile this replaces so its visibility is preserved.
    @ConfigItem(keyName = "overviewPrayer", name = "Attack styles", description = "Show the Wiki's attack styles in Overview.", section = OVERVIEW, position = 1)
    default boolean overviewAttackStyles() { return true; }

    @ConfigItem(keyName = "overviewWeakness", name = "Weakness", description = "Show the NPC's weaknesses in Overview.", section = OVERVIEW, position = 2)
    default boolean overviewWeakness() { return true; }

    @ConfigItem(keyName = "overviewMainDrops", name = "Main drops", description = "Show highlighted drops beneath the combat stats.", section = OVERVIEW, position = 4)
    default boolean overviewMainDrops() { return true; }

    @Range(min = 0, max = 30)
    @ConfigItem(keyName = "overviewDropLimit", name = "Main drop limit", description = "Maximum highlighted drops besides clue scrolls. Use 0 for no limit.", section = OVERVIEW, position = 5)
    default int overviewDropLimit() { return 0; }

    @ConfigItem(keyName = "overviewQuantities", name = "Main drop quantities", description = "Show item quantities in Overview.", section = OVERVIEW, position = 6)
    default boolean overviewQuantities() { return false; }

    @ConfigItem(keyName = "showDropQuantities", name = "Quantities", description = "Show the quantity column in Drops.", section = DROPS, position = 0)
    default boolean showDropQuantities() { return true; }

    @ConfigItem(keyName = "showDropRates", name = "Drop rates", description = "Show drop rates in Overview and Drops. Clue rates are always shown in Main drops.", section = DROPS, position = 1)
    default boolean showDropRates() { return true; }

    @ConfigItem(keyName = "colorDropRates", name = "Rarity colors", description = "Color drop rates by rarity.", section = DROPS, position = 2)
    default boolean colorDropRates() { return true; }

    @ConfigItem(keyName = "showMembersBadge", name = "Members badge", description = "Mark members-only drops.", section = DROPS, position = 3)
    default boolean showMembersBadge() { return true; }

    @ConfigItem(keyName = "showWildernessBadge", name = "Wilderness badge", description = "Mark Wilderness drops with a skull.", section = DROPS, position = 4)
    default boolean showWildernessBadge() { return true; }
}
