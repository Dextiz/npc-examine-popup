package se.sandr.npcexamine;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.io.ByteArrayOutputStream;
import java.awt.image.BufferedImage;
import java.net.URI;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JScrollBar;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import net.runelite.api.Client;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Point;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.ResizeableChanged;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

public final class PopupChecks
{
    private static final URI SOURCE = URI.create("https://oldschool.runescape.wiki/w/Abyssal_demon");
    private static final String WIKI_USER_AGENT = "NpcExaminePopup/0.1.0 (https://github.com/Dextiz/npc-examine-popup)";

    public static void main(String[] args) throws Exception
    {
        String article = box(415, 124, "8", "Melee (stab)") +
            "<div class='mw-heading mw-heading2'><h2>Drops<span class='mw-editsection'>edit</span></h2></div>" +
            "<h3>Standard and Catacombs of Kourend</h3>" +
            "<h4>Weapons and armour</h4>" +
            "<table class='wikitable sortable item-drops'><tbody>" +
            "<tr><th colspan='2'>Item</th><th>Quantity</th><th>Rarity</th><th>Price</th></tr>" +
            "<tr><td><a><img src='/images/Abyssal_whip.png' alt=''></a></td>" +
            "<td><a>Abyssal whip</a></td><td>1</td><td>1/512<sup>[3]</sup></td><td>696,703</td></tr>" +
            "<tr><td></td><td>Abyssal dagger</td><td>1</td><td>1/32,000</td><td>978,294</td></tr>" +
            "</tbody></table><h3>Wilderness Slayer Cave</h3><table class='item-drops'>" +
            "<tr><td></td><td>Abyssal whip</td><td>1</td><td>1/512</td></tr></table>";
        NpcData data = WikiArticleParser.parse(SOURCE, article, 415, 124);
        check(data.stat("max hit").equals("8"), "Max hit");
        check(data.stat("attack styles").equals("Melee (stab)"), "Attack style");
        check(data.stat("stab").equals("+20"), "Icon-header defence");
        check(data.groups.size() == 2, "Variant drop sections are kept separate");
        check(data.groups.get(0).title.equals("Standard and Catacombs of Kourend › Weapons and armour"), "Wiki section");
        check(data.groups.get(0).drops.get(0).iconPath.equals("/images/Abyssal_whip.png"), "Item icon");
        check(data.groups.get(0).drops.get(0).rate.equals("1/512[3]"), "Rate and reference");
        check(NpcPopup.wholeDropRate("1/2,730.7").equals("≈1/2,731"), "Round fractional denominators");
        check(NpcPopup.wholeDropRate("~2 × 1/17.5[3]").equals("~2 × 1/18[3]"), "Retain rolls and references");
        check(NpcPopup.wholeDropRate("1/2,730.0").equals("1/2,730"), "Remove decimal zero without rounding marker");
        check(NpcPopup.wholeDropRate("0.04%").equals("<1%"), "A small nonzero chance is not shown as zero");
        check(NpcPopup.dropRateColor("1/8").equals(new java.awt.Color(132, 212, 131)), "Green at 1/8");
        check(NpcPopup.dropRateColor("1/528").equals(new java.awt.Color(249, 118, 112)), "Red at 1/528");
        check(NpcPopup.dropRateColor("1/1,999").equals(NpcPopup.dropRateColor("1/528")), "Red up to 1/1,999");
        check(NpcPopup.dropRateColor("1/2,000").equals(new java.awt.Color(255, 215, 91)), "Gold starts at 1/2,000");
        check(NpcPopup.dropRateColor("0.05%").equals(NpcPopup.dropRateColor("1/2,000")), "Equivalent percent is gold");
        check(NpcPopup.dropRateColor("~2 × 1/1,999.7[3]").equals(NpcPopup.dropRateColor("1/528")),
            "Use the unrounded listed rate per roll");
        check(NpcPopup.dropRateColor("1/64").getRed() > NpcPopup.dropRateColor("1/8").getRed()
            && NpcPopup.dropRateColor("1/64").getGreen() > NpcPopup.dropRateColor("1/528").getGreen(),
            "Intermediate rates transition through warmer hues");
        check(NpcPopup.dropRateColor("Unknown").equals(new java.awt.Color(239, 225, 194)), "Unknown rate stays neutral");
        check(data.featured("Abyssal demon").get(0).item.equals("Abyssal whip"), "Featured whip");
        check(data.featured("Abyssal demon").size() == 2, "Featured whip and dagger");
        String notableArticle = article + "<h4>Tertiary</h4><table class='item-drops'>" +
            "<tr><td>Goblin champion scroll</td><td>1</td><td>1/5,000</td></tr>" +
            "<tr><td>Goblin champion scroll</td><td>1</td><td>1/5,000</td></tr>" +
            "<tr><td>Clue scroll (hard)</td><td>1</td><td>1/128</td></tr>" +
            "<tr><td>Clue scroll (hard)</td><td>1</td><td>1/128</td></tr>" +
            "<tr><td>Clue scroll (hard)</td><td>1</td><td>1/64</td></tr>" +
            "<tr><td>Scroll box (elite) (m)</td><td>1</td><td>1/1,200</td></tr>" +
            "<tr><td>Untradeable reward</td><td>1</td><td>1/16</td></tr></table>" +
            "<h4>Unique drops</h4><table class='item-drops'>" +
            "<tr><td>Unique reward</td><td>1</td><td>1/64</td></tr></table>" +
            "<h2>Collection log</h2><table class='wikitable'>" +
            "<tr><th>Item</th><th>Collections</th></tr>" +
            "<tr><td><img alt=''></td><td>Untradeable reward</td><td>Shared collection</td></tr>" +
            "<tr><td>Not dropped here</td><td>Shared collection</td></tr></table>";
        NpcData notableData = WikiArticleParser.parse(SOURCE, notableArticle, 415, 124);
        List<NpcData.Drop> notable = notableData.featured("Abyssal demon");
        check(notable.get(0).item.equals("Goblin champion scroll") && notable.get(0).rate.equals("1/5,000"),
            "Champion scroll is featured first with the Wiki rate");
        check(notable.stream().map(drop -> drop.item).collect(java.util.stream.Collectors.toList()).equals(
            List.of("Goblin champion scroll", "Clue scroll (hard)", "Clue scroll (hard)", "Scroll box (elite) (m)",
                "Abyssal whip", "Abyssal dagger", "Untradeable reward", "Unique reward")),
            "Keep different clue rates alongside champion scrolls and regular highlights without exact duplicates");

        String variants = box(99, 124, "21", "Magic") + box(415, 124, "8<br>10 (special)", "Melee");
        NpcData selected = WikiArticleParser.parse(SOURCE, variants, 415, 124);
        check(selected.stat("max hit").equals("8 · 10 (special)"), "Exact NPC ID and labelled special max hit");
        check(WikiArticleParser.parse(SOURCE, variants, 1000, 124).ambiguousStats, "An ambiguous variant drops its stats");
        String switchBox = "<table class='infobox infobox-switch'><caption><div class='infobox-buttons'>" +
            "<span data-switch-index='1'>Standard</span><span data-switch-index='2'>Catacombs</span>" +
            "</div></caption><tbody><tr><th>Combat level</th>" +
            "<td data-attr-param='combat'>124</td></tr><tr><th>Max hit</th><td data-attr-param='max_hit_fmt'>8</td></tr>" +
            "<tr><th data-attr-param='elementalweaknesstype'><img alt='Fire'></th></tr>" +
            "<tr><td data-attr-param='dmagic'>+240</td><td data-attr-param='elementalweaknesspercent'>40%</td></tr>" +
            "<tr><td data-attr-param='hitpoints'>150</td><td data-attr-param='id'>415,416</td></tr></tbody></table>" +
            "<div class='infobox-switch-resources infobox-resources-Infobox_Monster'>" +
            "<span data-attr-param='max_hit_fmt'><span data-attr-index='1'>8</span>" +
            "<span data-attr-index='2'>10 <span>(Magic)</span><br>21 (Ranged)</span></span>" +
            "<span data-attr-param='att'><span data-attr-index='1'>19</span>" +
            "<span data-attr-index='2'>74</span></span>" +
            "<span data-attr-param='mbns'><span data-attr-index='1'>+0</span>" +
            "<span data-attr-index='2'>+15</span></span>" +
            "<span data-attr-param='image'><span data-attr-index='1'><img src='/images/Abyssal_demon.png'></span>" +
            "<span data-attr-index='2'><img src='/images/Catacombs_demon.png'></span></span>" +
            "<span data-attr-param='id'><span data-attr-index='1'>415,416</span>" +
            "<span data-attr-index='2'>7241</span></span></div>" +
            "<img src='/images/thumb/Catacombs_demon_chathead.png/33px-Catacombs_demon_chathead.png?v1'>";
        NpcData switched = WikiArticleParser.parse(SOURCE, switchBox, 7241, 124);
        check(switched.stat("max hit").equals("10 (Magic) · 21 (Ranged)"), "Wiki's hidden variant values");
        check(switched.stat("magic defence").equals("+240"), "Wiki's exact defensive field");
        check(switched.stat("elemental weakness type").equals("Fire"), "Elemental icon alt text");
        check(switched.stat("elemental weakness percent").equals("40%"), "Elemental weakness percent");
        check(switched.stat("hitpoints").equals("150"), "Nested hitpoints field");
        check(switched.imagePath.equals("/images/Catacombs_demon.png")
            && switched.chatheadPath.contains("Catacombs_demon_chathead.png"),
            "Select the render and chathead for the examined Wiki variant");
        check(WikiArticleParser.parse(SOURCE, switchBox, 999, 124).imagePath.isEmpty(),
            "An unknown NPC variant does not borrow a different variant's image");
        check(switched.stat("attack level").equals("74") && switched.stat("magic damage").equals("+15"),
            "Use combat and attack stats for the exact Wiki variant");
        String guardPage = box(3254, 21, "3", "Stab") + box(11911, 21, "3", "Stab")
            + "<div class='infobox-switch-resources infobox-resources-Infobox_Monster'>"
            + "<span data-attr-param='id'><span data-attr-index='1'>11911,hist3010</span>"
            + "<span data-attr-index='2'>11917,hist3011</span></span>"
            + "<span data-attr-param='version'><span data-attr-index='1'>Varrock 1</span>"
            + "<span data-attr-index='2'>Varrock 7</span></span>"
            + "<span data-attr-param='max_hit_fmt'><span data-attr-index='1'>3</span>"
            + "<span data-attr-index='2'>4</span></span></div>"
            + "<h2>Drops</h2><table class='item-drops'><tr><td>Shared kill loot</td><td>1</td><td>Always</td></tr></table>"
            + "<h3>Varrock 1</h3><table class='item-drops'><tr><td>Other variant</td><td>1</td><td>Always</td></tr></table>"
            + "<h3>Varrock 7</h3><table class='item-drops'><tr><td>Exact variant loot</td><td>1</td><td>Always</td></tr></table>"
            + "<h2>Pickpocketing</h2><table class='item-drops'><tr><td>Rocky</td><td>1</td><td>1/1,000</td></tr></table>";
        NpcData exactGuard = WikiArticleParser.parse(SOURCE, guardPage, 11917, 21);
        check(exactGuard.stat("max hit").equals("4") && exactGuard.stat("wiki variant").equals("Varrock 7"),
            "Resolve the current Guard ID even when a historical ID shares its field");
        check(exactGuard.groups.size() == 2 && exactGuard.groups.get(0).drops.get(0).item.equals("Shared kill loot")
            && exactGuard.groups.get(1).drops.get(0).item.equals("Exact variant loot"),
            "Use exact variant and shared combat loot without another variant or pickpocketing");
        NpcData historical = WikiArticleParser.parse(SOURCE, guardPage, 3011, 21);
        check(historical.ambiguousStats && historical.groups.isEmpty(), "Never use historical IDs as current matches");
        check(WikiArticleParser.parse(SOURCE, box(1, 0, "—", "—"), 1, 0).groups.isEmpty(), "Noncombat NPC");
        check(WikiClient.lookupUrl(415, "Name & #").getRawQuery().contains("name=Name%20%26%20%23"), "Escaped lookup");

        NpcData marked = WikiArticleParser.parse(SOURCE,
            "<h2>Drops</h2><table class='item-drops'><tr><td>Blood rune<sup>(m)</sup></td>" +
            "<td>1</td><td>1/8</td></tr></table>", 415, 124);
        NpcData.Drop bloodRune = marked.groups.get(0).drops.get(0);
        check(bloodRune.displayName().equals("Blood rune") && bloodRune.membershipLabel().equals("Members only"),
            "Wiki markup retains membership without displaying the (m) suffix");
        NpcData annotated = WikiArticleParser.parse(SOURCE, annotatedArticle(), 415, 124);
        check(annotated.tooltip(null, annotated.statText("magic defence")).equals("[a] During the first phase."),
            "Defence values follow the wiki citation link and exclude backlinks");
        NpcData.Drop reward = annotated.groups.get(0).drops.get(0);
        NpcData.Drop other = annotated.groups.get(0).drops.get(1);
        check(annotated.tooltip(null, reward.rateText).equals("[d 1] Solo rate.")
            && annotated.tooltip(null, other.rateText).equals("[d 1] Separate drop condition."),
            "Identical rate text and note markers can point to different footnotes");
        SwingUtilities.invokeAndWait(() ->
        {
            verifyTabs(data);
            verifyClueRates(notableData);
            verifyNumberedDropTables();
            verifyOverviewLayout();
            verifyExamineSize();
        });
        verifyItemIcons(data);
        verifyWikiArticleFallback();
        verifyExpandedNpcPortrait();
        verifyExamineFlow();
        System.out.println("NPC Examine parsing, tabs, configuration, item images, portrait expansion and the Examine flow passed.");
    }

    private static String annotatedArticle()
    {
        return box(415, 124, "8", "Melee").replace("<th>Hitpoints</th><td>150", "<th>Hitpoints</th><td>2,500")
            .replace("<td>-4</td>", "<td>-4<sup class='reference'><a href='#cite_note-phase-1'>[a]</a></sup></td>")
            + "<h2>Drops</h2><table class='item-drops'><tr><td>Rune reward</td>"
            + "<td>1<sup><a href='#cite_note-quantity-2'>[d]</a></sup></td>"
            + "<td>1/8<sup><a href='#cite_note-solo-3'>[d 1]</a></sup></td></tr>"
            + "<tr><td>Another reward</td><td>1</td><td>1/8<sup><a href='#cite_note-other-4'>[d 1]</a></sup></td></tr>"
            + "<tr><td>Rune reward</td><td>1</td><td>1/8</td></tr>".repeat(24) + "</table>"
            + "<ol class='references'><li id='cite_note-phase-1'><span class='mw-cite-backlink'>back</span>"
            + "<span class='reference-text'>During <span>the <a href='/w/Phase'>first phase</a></span>.</span></li>"
            + "<li id='cite_note-quantity-2'><span class='reference-text'>Quantity scales with contribution.</span></li>"
            + "<li id='cite_note-solo-3'><span class='reference-text'>Solo rate.</span></li>"
            + "<li id='cite_note-other-4'><span class='reference-text'>Separate drop condition.</span></li></ol>";
    }

    private static String box(int id, int level, String hit, String style)
    {
        return "<table class='infobox infobox-monster'><tr><th>NPC ID</th><td>" + id + "</td></tr>" +
            "<tr><th>Combat level</th><td>" + level + "</td></tr><tr><th>Max hit</th><td>" + hit + "</td></tr>" +
            "<tr><th>Attack styles</th><td>" + style + "</td></tr>" +
            "<tr><th>Aggressive</th><td>No</td></tr><tr><th>Hitpoints</th><td>150</td></tr>" +
            "<tr><th colspan='6'>Combat stats</th></tr>" +
            "<tr><td>150</td><td>19</td><td>18</td><td>14</td><td>1</td><td>1</td></tr>" +
            "<tr><th colspan='6'>Aggressive stats</th></tr>" +
            "<tr><td>+4</td><td>+5</td><td>+0</td><td>+0</td><td>+0</td><td>+0</td></tr>" +
            "<tr><th>Defensive stats</th></tr><tr><th><img alt='Stab'></th><th><img alt='Slash'></th></tr>" +
            "<tr><td>+20</td><td>+20</td></tr>" +
            "<tr><th colspan='2'>Magic defence</th></tr><tr><td>-4</td><td>No elemental weakness</td></tr>" +
            "<tr><th colspan='3'>Ranged defence</th></tr><tr><td>+21</td><td>+22</td><td>+23</td></tr>" +
            "<tr><th colspan='2'>Immunities</th></tr><tr><th>Poison</th><td>0% resistance</td></tr>" +
            "<tr><th>Venom</th><td>100% resistance</td></tr><tr><th>Cannons</th><td>Not immune</td></tr></table>";
    }

    private static void verifyTabs(NpcData data)
    {
        NpcPopup popup = new NpcPopup(null, null, null, () -> {});
        popup.begin(415, "Abyssal demon", 124, () -> {});
        check(text(popup).contains("Loading from OSRS Wiki…"), "Loading state");
        popup.display(data);
        check(text(popup).contains("150 HP"), "Known max hitpoints appear in the header");
        check(text(popup).containsAll(List.of("8", "ATTACK STYLES", "Melee (stab)", "WEAKNESS", "Abyssal whip")), "Overview content");
        check(tooltips(popup).contains("Demonbane") && !text(popup).contains("Demonbane"),
            "Weakness names remain in icon tooltips");
        click(popup, "Drops");
        check(text(popup).containsAll(List.of("1/512[3]", "Abyssal dagger", "Drop rate")), "Drops content");
        check(click(popup, "Attack"), "Attack tab is available");
        check(text(popup).containsAll(List.of("Combat stats", "19", "Attack bonuses", "+4", "Behaviour",
            "Aggressive", "No", "Melee (stab)")), "Attack shows combat levels, attack bonuses and behaviour");
        check(click(popup, "Defence"), "Defence tab is available");
        check(text(popup).containsAll(List.of("Melee defence", "Stab", "+20", "Magic defence", "-4", "None",
            "Ranged defence", "+21", "+22", "+23", "Immunities", "0% resistance", "100% resistance", "Not immune")),
            "Defence groups the defensive stats and shows the Wiki's immunity values. Found " + text(popup));
        check(click(popup, "More"), "More tab is available");
        check(text(popup).containsAll(List.of("Monster details", "NPC ID", "Hitpoints", "150", "415", "Examine"))
            && !text(popup).contains("Slayer"), "More groups monster details and omits an empty Slayer section");
        popup.display(new NpcData(SOURCE, Map.of("wiki variant", "Standard", "required slayer level", "85",
            "slayer xp", "150", "examine", "A denizen of the Abyss!"), List.of(), false));
        check(text(popup).containsAll(List.of("Wiki variant", "Standard", "Slayer", "Level", "85", "XP", "150",
            "A denizen of the Abyss!")) && findButton(popup, "Open OSRS Wiki") != null,
            "More renders Slayer values, variant, Examine text and the Wiki link");
        popup.begin(500, "Reward chest", 0, () -> {});
        popup.display(new NpcData(SOURCE, Map.of("examine", "A heavy chest."), List.of(), false));
        check(click(popup, "More") && text(popup).containsAll(List.of("Object details", "Object ID", "500", "A heavy chest."))
            && !text(popup).contains("Hitpoints") && !text(popup).contains("Slayer"), "More groups object details for chests");
        popup.begin(99, "Another monster", 10, () -> {});
        check(!text(popup).contains("Abyssal whip"), "Remove previous monster's data");
        popup.display(null);
        check(text(popup).contains("Wiki data could not be loaded for this NPC."), "Fetch failure state");
        popup.display(new NpcData(SOURCE, java.util.Map.of("attack style", "Magic, Ranged and Crush",
            "crush defence", "+10", "stab defence", "+40", "light ranged defence", "+10",
            "elemental weakness type", "Fire", "elemental weakness percent", "40%"),
            List.of(), false));
        check(text(popup).contains("Magic, Ranged and Crush")
            && tooltips(popup).stream().noneMatch(value -> value.startsWith("Protect from")),
            "Overview displays Wiki attack styles as reference text");
        check(tooltips(popup).containsAll(List.of("Crush (lowest listed defence bonus: 10)",
            "Ranged (lowest listed defence bonus: 10)", "Fire 40%")),
            "Show tied lowest styles alongside a documented elemental weakness");
        JLabel crush = tooltipLabel(popup, "Crush (lowest listed defence bonus: 10)");
        check(crush != null && !text(popup).contains("Crush"), "Weakness name is available in the icon tooltip");
        popup.display(new NpcData(SOURCE, java.util.Map.of("crush defence", "+20", "stab defence", "+20"),
            List.of(), false));
        check(tooltips(popup).stream().noneMatch(value -> value.contains("lowest listed defence")),
            "Equal defences do not imply a weaker style");
        NpcData.Drop key = new NpcData.Drop("Larran’s key (m)", "1", "1/100", "", "Tertiary", 10);
        NpcData.Drop wildCoins = new NpcData.Drop("Coins", "1", "1/8", "", "Wilderness Slayer Cave > Coins", 1);
        NpcData.Drop safeCoins = new NpcData.Drop("Coins", "1", "1/8", "", "Outside the Wilderness > Coins", 1);
        check(key.isWilderness() && wildCoins.isWilderness() && !safeCoins.isWilderness(),
            "Identify Wilderness-only items and Wilderness sections");
        check(key.membershipLabel().equals("Members only") && key.displayName().equals("Larran’s key"),
            "Convert a Wiki membership suffix into a badge");
        check(safeCoins.membershipLabel().isEmpty(), "Unmarked item has no membership restriction");
        NpcData.Drop restricted = new NpcData.Drop("Coins", "1", "1/8", "", "Members-only drops > Coins", 1);
        check(restricted.membershipLabel().equals("Members-only drop"), "Identify a members-only drop section");
        popup.display(new NpcData(SOURCE, java.util.Map.of(), List.of(
            new NpcData.DropGroup("Tertiary", List.of(key, safeCoins))), false));
        check(tooltipLabel(popup, "Wilderness drop") != null, "Overview shows a Wilderness marker");
        check("★".equals(tooltipLabel(popup, "Members only").getText()), "Overview shows the membership star");
        click(popup, "Drops");
        check(tooltips(popup).stream().filter("Wilderness drop"::equals).count() == 1,
            "Drops marker is limited to the Wilderness item");
        check(tooltips(popup).stream().filter("Members only"::equals).count() == 1
            && text(popup).contains("Larran’s key"), "Drops shows the star and the clean item name alongside the skull");

        popup.setConfig(new NpcExamineConfig()
        {
            @Override public boolean showWildernessBadge() { return false; }
            @Override public boolean showMembersBadge() { return false; }
            @Override public boolean showDropQuantities() { return false; }
            @Override public boolean showDropRates() { return false; }
            @Override public boolean showHealthBar() { return false; }
            @Override public boolean overviewMaxHit() { return false; }
            @Override public boolean overviewWeakness() { return false; }
            @Override public boolean overviewAttackStyles() { return true; }
            @Override public boolean showStatIcons() { return false; }
            @Override public int overviewDropLimit() { return 1; }
        });
        check(text(popup).contains(key.displayName()) && !text(popup).contains("Qty") && !text(popup).contains("1/100"),
            "Configuration hides the drop columns without switching tabs. Found " + text(popup));
        check(!tooltips(popup).contains("Members only") && !tooltips(popup).contains("Wilderness drop"),
            "Configuration hides badges independently of other drop details");
        popup.begin(415, "Abyssal demon", 124, () -> {});
        popup.display(data);
        check(text(popup).containsAll(List.of("ATTACK STYLES", "Melee (stab)", "Abyssal whip"))
            && java.util.Collections.disjoint(text(popup), List.of("MAX HIT", "WEAKNESS", "150 HP", "Abyssal dagger")),
            "Overview applies enabled fields, text fallback, HP visibility and the featured drop limit");
    }

    private static void verifyClueRates(NpcData data)
    {
        NpcPopup popup = new NpcPopup(null, null, null, () -> {});
        popup.setConfig(new NpcExamineConfig()
        {
            @Override public int overviewDropLimit() { return 1; }
            @Override public boolean showDropRates() { return false; }
        });
        popup.begin(415, "Abyssal demon", 124, () -> {});
        popup.display(data);
        check(text(popup).containsAll(List.of("Clue scroll (hard)", "Scroll box (elite)", "1/128", "1/64", "1/1,200",
            "Goblin champion scroll")) && !text(popup).contains("Abyssal whip") && !text(popup).contains("1/5,000"),
            "Overview keeps clue rates visible alongside the one allowed regular highlight");
        click(popup, "Drops");
        check(text(popup).contains("Clue scroll (hard)") && !text(popup).contains("1/128"),
            "The Drops tab still respects the drop rate visibility setting");
    }

    private static void verifyNumberedDropTables()
    {
        URI goblin = URI.create("https://oldschool.runescape.wiki/w/Goblin#Level_5");
        String article = box(3073, 5, "1", "Melee")
            + "<h2>Drop table 1</h2><h3>Tertiary</h3><table class='item-drops'>"
            + "<tr><td>Clue scroll (beginner)</td><td>1</td><td>1/64</td></tr></table>"
            + "<h2>Drop table 2</h2><h3>Tertiary</h3><table class='item-drops'>"
            + "<tr><td>Clue scroll (beginner)</td><td>1</td><td>1/80</td></tr></table>";
        NpcData data;
        try
        {
            data = WikiArticleParser.parse(goblin, article, 3073, 5);
            NpcData unresolved = WikiArticleParser.parse(SOURCE, article, 3073, 5);
            check(unresolved.groups.size() == 2 && unresolved.groups.stream().allMatch(group -> group.alternative),
                "Unmatched numbered tables remain explicitly marked alternatives");
        }
        catch (java.io.IOException error)
        {
            throw new AssertionError(error);
        }
        check(data.groups.size() == 1 && data.groups.get(0).title.startsWith("Drop table 2") && data.groups.get(0).alternative,
            "Level 5 goblins only retain the eligible table, marked possible until the exact table is known");
        NpcPopup popup = new NpcPopup(null, null, null, () -> {});
        popup.begin(3073, "Goblin", 5, () -> {});
        popup.display(data);
        check(text(popup).containsAll(List.of("Possible drops", "1/80")) && !text(popup).contains("1/64"),
            "Clue odds appear under possible drops for the unresolved goblin table");
        click(popup, "Drops");
        check(text(popup).stream().anyMatch(value -> value.startsWith("Possible: Drop table 2")) && !text(popup).contains("1/64"),
            "Drops identifies uncertain tables and omits the incompatible table");
    }

    private static void verifyOverviewLayout()
    {
        NpcPopup popup = new NpcPopup(null, null, null, () -> {});
        ExamineOverlay overlay = new ExamineOverlay(new NpcExaminePlugin(), () -> null,
            () -> new Dimension(750, 520), () -> false, text -> {});
        popup.begin(1, "Goblin", 5, () -> {});
        popup.display(new NpcData(SOURCE, java.util.Map.of("max hit", "1", "attack style", "Melee", "weakness", "Ranged"),
            List.of(), false));
        overlay.show(popup, true);
        checkTabLabelsFit(popup);
        JLabel weakness = tooltipLabel(popup, "Ranged");
        checkCenteredIcons(weakness.getParent(), 1);
        check(weakness.getParent().getParent().getParent().getParent().getHeight() <= 45,
            "The single-icon overview cards have a compact height in Fixed mode");

        popup.display(new NpcData(SOURCE, java.util.Map.of("max hit", "46 (Melee) · 80 (Shadow Stomp)",
            "attack style", "Melee, Ranged and Magic", "weakness", "Stab, Slash, Crush, Magic and Ranged"), List.of(), false));
        overlay.refresh();
        Container first = tooltipLabel(popup, "Stab, Slash, Crush, Magic and Ranged").getParent();
        checkCenteredIcons(first, 3);
        checkCenteredIcons((Container) first.getParent().getComponent(1), 2);
        overlay.show(popup, false);
        checkCenteredIcons(tooltipLabel(popup, "Stab, Slash, Crush, Magic and Ranged").getParent(), 5);
        popup.setConfig(new NpcExamineConfig() { @Override public int fontSize() { return MAX_FONT_SIZE; } });
        overlay.refresh();
        checkTabLabelsFit(popup);
        overlay.show(popup, true);
        checkTabLabelsFit(popup);
    }

    private static void verifyExamineSize()
    {
        Object previous = UIManager.get("TextArea.border");
        UIManager.put("TextArea.border", BorderFactory.createEmptyBorder(2, 2, 2, 2));
        try
        {
            NpcPopup popup = new NpcPopup(null, null, null, () -> {});
            ExamineOverlay overlay = new ExamineOverlay(new NpcExaminePlugin(), () -> null,
                () -> new Dimension(800, 800), () -> false, text -> {});
            popup.begin(3073, "Goblin", 5, () -> {});
            popup.display(new NpcData(SOURCE, Map.of("examine", "An ugly green creature.", "wiki variant", "Level 5",
                "hitpoints", "12", "slayer level", "None", "slayer xp", "12 xp"), List.of(), false));
            check(click(popup, "More"), "More opens for the Goblin");
            overlay.show(popup, false);
            overlay.setBounds(new Rectangle(0, 0, 384, 310));
            resizeOverlay(overlay, popup, 150, 425);
            JButton wiki = findButton(popup, "Open OSRS Wiki");
            int shortQuoteButtonY = SwingUtilities.convertPoint(wiki, 0, 0, popup).y;
            check(shortQuoteButtonY < 360, "A short Examine stays compact after resizing the popup taller");

            popup.display(new NpcData(SOURCE, Map.of("examine", "An ugly green creature. ".repeat(12),
                "wiki variant", "Level 5", "hitpoints", "12", "slayer level", "None", "slayer xp", "12 xp"), List.of(), false));
            overlay.refresh();
            wiki = findButton(popup, "Open OSRS Wiki");
            int longQuoteButtonY = SwingUtilities.convertPoint(wiki, 0, 0, popup).y;
            check(longQuoteButtonY > shortQuoteButtonY && longQuoteButtonY < shortQuoteButtonY + 140,
                "A long Examine wraps into extra lines without filling the popup");
        }
        finally
        {
            UIManager.put("TextArea.border", previous);
        }
    }

    private static void checkTabLabelsFit(NpcPopup popup)
    {
        for (String name : List.of("Overview", "Drops", "Attack", "Defence", "More"))
        {
            JButton tab = findButton(popup, name);
            check(tab != null && tab.getWidth() >= tab.getPreferredSize().width
                && tab.getX() >= 0 && tab.getX() + tab.getWidth() <= tab.getParent().getWidth(),
                "The entire label fits in the " + name + " tab");
        }
    }

    private static void checkCenteredIcons(Container row, int count)
    {
        check(row.getComponentCount() == count, "Overview wraps icons for the current popup width");
        Component first = row.getComponent(0);
        Component last = row.getComponent(count - 1);
        check(Math.abs(first.getX() - (row.getWidth() - last.getX() - last.getWidth())) <= 1,
            "The icons are centered as a group within the card");
    }

    private static void verifyItemIcons(NpcData data) throws Exception
    {
        int iconColor = 0xffe128df;
        BufferedImage icon = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < icon.getWidth(); x++)
        {
            for (int y = 0; y < icon.getHeight(); y++)
            {
                icon.setRGB(x, y, iconColor);
            }
        }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(icon, "png", png);
        AtomicReference<String> iconUserAgent = new AtomicReference<>();
        OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain ->
        {
            iconUserAgent.set(chain.request().header("User-Agent"));
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(ResponseBody.create(MediaType.parse("image/png"), png.toByteArray())).build();
        }).build();
        CountDownLatch loaded = new CountDownLatch(1);
        try
        {
            NpcPopup popup = new NpcPopup(new WikiClient(http), null, null, () -> {});
            ExamineOverlay overlay = new ExamineOverlay(new NpcExaminePlugin(), () -> null,
                () -> new Dimension(750, 520), () -> false, text -> {});
            SwingUtilities.invokeAndWait(() ->
            {
                popup.onAssetsChanged(() ->
                {
                    overlay.refresh();
                    if (iconPixels(overlay, iconColor) > 0)
                    {
                        loaded.countDown();
                    }
                });
                popup.begin(415, "Abyssal demon", 124, () -> {});
                popup.display(data);
                overlay.show(popup, false);
            });
            check(loaded.await(4, TimeUnit.SECONDS), "An asynchronous Wiki icon is painted into the game overlay");
            check(WIKI_USER_AGENT.equals(iconUserAgent.get()), "Wiki icon requests identify the plugin and its repository");
            SwingUtilities.invokeAndWait(() ->
            {
                long originalPixels = iconPixels(overlay, iconColor);
                popup.setConfig(new NpcExamineConfig() { @Override public int itemIconSize() { return 30; } });
                overlay.refresh();
                check(iconPixels(overlay, iconColor) > originalPixels, "The configured icon size changes the rendered pixels");
                popup.setConfig(new NpcExamineConfig() { @Override public boolean showItemIcons() { return false; } });
                overlay.refresh();
                check(iconPixels(overlay, iconColor) == 0, "Turning off item icons removes them from the open popup");
            });
        }
        finally
        {
            http.dispatcher().executorService().shutdownNow();
        }
    }

    private static long iconPixels(ExamineOverlay overlay, int color)
    {
        BufferedImage frame = new BufferedImage(384, 310, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = frame.createGraphics();
        overlay.render(graphics);
        graphics.dispose();
        return java.util.Arrays.stream(frame.getRGB(0, 0, frame.getWidth(), frame.getHeight(), null, 0, frame.getWidth()))
            .filter(pixel -> pixel == color).count();
    }

    private static void verifyExpandedNpcPortrait() throws Exception
    {
        String renderPath = "/images/Abyssal_demon.png";
        String chatheadPath = "/images/Abyssal_demon_chathead.png";
        String infobox = "<table class='infobox infobox-monster'>";
        String article = annotatedArticle().replace(infobox,
            infobox + "<tr><td data-attr-param='image'><img src='" + renderPath + "'></td></tr>")
            + "<img src='" + chatheadPath + "'>";
        NpcData data = WikiArticleParser.parse(SOURCE, article, 415, 124);
        int top = 0xffe128df;
        int bottom = 0xff13c955;
        int head = 0xff1188ee;
        byte[] render = portraitImage(80, 120, top, bottom);
        byte[] chathead = portraitImage(32, 32, head, head);
        OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain ->
        {
            String path = chain.request().url().encodedPath();
            check(path.equals(renderPath) || path.equals(chatheadPath), "Expected a request for the NPC artwork");
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK")
                .body(ResponseBody.create(MediaType.parse("image/png"), path.equals(renderPath) ? render : chathead)).build();
        }).build();
        try
        {
            CountDownLatch portraitReady = new CountDownLatch(1);
            NpcPopup popup = new NpcPopup(new WikiClient(http), null, null, () -> {});
            ExamineOverlay overlay = new ExamineOverlay(new NpcExaminePlugin(), () -> null,
                () -> new Dimension(750, 520), () -> false, text -> {});
            SwingUtilities.invokeAndWait(() ->
            {
                popup.onAssetsChanged(() ->
                {
                    overlay.refresh();
                    if (iconPixels(overlay, head) > 0)
                    {
                        portraitReady.countDown();
                    }
                });
                popup.begin(415, "Abyssal demon", 124, () -> {});
                popup.display(data);
                overlay.show(popup, true);
            });
            check(portraitReady.await(4, TimeUnit.SECONDS), "The header shows the available NPC chathead");
            SwingUtilities.invokeAndWait(() ->
            {
                overlay.setBounds(new Rectangle(overlaySize(overlay)));
                clickOverlay(overlay, popup, "Attack");
                wheel(overlay, popup, 80, 150, 2, true);
                int scroll = popup.scrollBar().getValue();
                check(scroll > 0, "The Attack tab is scrolled before opening the image");
                clickOverlay(overlay, popup, "");
                check(iconPixels(overlay, top) > 1_000 && iconPixels(overlay, bottom) > 1_000,
                    "Both ends of the full NPC image are visible in fixed mode");
                wheel(overlay, popup, 80, 150, 2, true);
                clickOverlayAt(overlay, popup, new java.awt.Point(142, 135));
                check(iconPixels(overlay, top) == 0 && popup.scrollBar().getValue() == scroll
                    && findButton(popup, "").getToolTipText().equals("Show full NPC image"),
                    "Clicking the image returns to the previous tab and scroll position");
                clickOverlay(overlay, popup, "");
                check(iconPixels(overlay, top) > 1_000, "The same image expands again");
                popup.begin(9, "Reward chest", 0, () -> {});
                overlay.refresh();
                check(!findButton(popup, "").isVisible() && iconPixels(overlay, top) == 0,
                    "Examining a chest clears the preceding monster's image");
            });
        }
        finally
        {
            http.dispatcher().executorService().shutdownNow();
        }
    }

    private static byte[] portraitImage(int width, int height, int top, int bottom) throws Exception
    {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(new java.awt.Color(top, true));
        graphics.fillRect(0, 0, width, height / 2);
        graphics.setColor(new java.awt.Color(bottom, true));
        graphics.fillRect(0, height / 2, width, height - height / 2);
        graphics.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        return bytes.toByteArray();
    }

    private static void verifyWikiArticleFallback() throws InterruptedException
    {
        AtomicInteger requests = new AtomicInteger();
        AtomicInteger identifiedRequests = new AtomicInteger();
        OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain ->
        {
            requests.incrementAndGet();
            if (WIKI_USER_AGENT.equals(chain.request().header("User-Agent")))
            {
                identifiedRequests.incrementAndGet();
            }
            Response.Builder response = new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1);
            switch (chain.request().url().encodedPath())
            {
                case "/w/Special:Lookup":
                    return response.code(302).message("Found").header("Location", "/w/Abyssal_demon#Standard")
                        .body(ResponseBody.create(null, "")).build();
                case "/api.php":
                    return response.code(200).message("OK").body(ResponseBody.create(MediaType.parse("application/json"),
                        "{\"error\":{\"code\":\"missingtitle\"}}")).build();
                case "/w/Abyssal_demon":
                    return response.code(200).message("OK").body(ResponseBody.create(MediaType.parse("text/html"),
                        annotatedArticle())).build();
                default:
                    throw new AssertionError("Unexpected Wiki request " + chain.request().url());
            }
        }).build();
        CountDownLatch completed = new CountDownLatch(1);
        NpcData[] fallback = new NpcData[1];
        try
        {
            new WikiClient(http).fetch(415, "Abyssal demon", 124, data ->
            {
                fallback[0] = data;
                completed.countDown();
            });
            check(completed.await(4, TimeUnit.SECONDS) && requests.get() == 3 && fallback[0] != null,
                "A failed API parse falls back to the original article once");
            check(identifiedRequests.get() == requests.get(), "Lookup, API and fallback requests identify the plugin and its repository");
            check(fallback[0].source.toString().equals(SOURCE + "#Standard") && fallback[0].stat("max hit").equals("8"),
                "Fallback preserves the Wiki source and monster data");
        }
        finally
        {
            http.dispatcher().executorService().shutdownNow();
        }
    }

    private static void verifyExamineFlow() throws Exception
    {
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        AtomicInteger requests = new AtomicInteger();
        CountDownLatch sawBank = new CountDownLatch(1);
        OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain ->
        {
            requests.incrementAndGet();
            var url = chain.request().url();
            if (url.encodedPath().equals("/api.php"))
            {
                check("Abyssal_demon".equals(url.queryParameter("page")) && "text".equals(url.queryParameter("prop"))
                    && "1".equals(url.queryParameter("disabletoc")) && "1".equals(url.queryParameter("disableeditsection")),
                    "Request compact content for the NPC ID's resolved Wiki page");
                String json = new Gson().toJson(Map.of("parse", Map.of("text", annotatedArticle())));
                return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ResponseBody.create(MediaType.parse("application/json"), json)).build();
            }
            String id = url.queryParameter("id");
            boolean object = "object".equals(url.queryParameter("type"));
            if (!object && "415".equals(id))
            {
                return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(302).message("Found")
                    .header("Location", "/w/Abyssal_demon#Standard").body(ResponseBody.create(null, "")).build();
            }
            if (!object && "99".equals(id))
            {
                firstStarted.countDown();
                try
                {
                    releaseFirst.await(4, TimeUnit.SECONDS);
                }
                catch (InterruptedException error)
                {
                    Thread.currentThread().interrupt();
                }
            }
            String html;
            if (object)
            {
                if ("415".equals(id))
                {
                    html = "<h2>Loot</h2><table class='item-drops'><tr><td>Chest reward</td>" +
                        "<td>1</td><td>1/8</td></tr></table>";
                }
                else
                {
                    html = "<p>A chest used to access your bank.</p>";
                    sawBank.countDown();
                }
            }
            else
            {
                html = box(99, 124, "99", "Magic");
            }
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(ResponseBody.create(MediaType.parse("text/html; charset=utf-8"), html))
                .build();
        }).build();
        NpcExaminePlugin plugin = new NpcExaminePlugin();
        ExamineOverlay overlay = (ExamineOverlay) field("overlay").get(plugin);
        Point[] mouse = {null};
        TooltipManager tooltips = new TooltipManager();
        inject(plugin, "tooltipManager", tooltips);
        inject(plugin, "http", http);
        int[] fontSize = {12};
        inject(plugin, "config", new NpcExamineConfig() { @Override public int fontSize() { return fontSize[0]; } });
        inject(plugin, "active", true);
        Client mock = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[] {Client.class},
            (ignore, method, parameters) ->
            {
                switch (method.getName())
                {
                    case "isResized":
                    case "isMenuOpen": return false;
                    case "getCanvasWidth": return 750;
                    case "getCanvasHeight": return 520;
                    case "getMouseCanvasPosition": return mouse[0];
                    case "getObjectDefinition":
                        int id = (int) parameters[0];
                        String name = id == 415 ? "Reward chest" : id == 8 ? "Bank chest" : "Tree";
                        return proxy(ObjectComposition.class, "getName", name, "getId", id);
                    default: return null;
                }
            });
        inject(plugin, "client", mock);
        try
        {
            MenuOptionClicked first = examination(99, "Other NPC");
            MenuOptionClicked second = examination(415, "Abyssal demon");
            MenuOptionClicked peaceful = npcExamination(1, "Ned", 0, "Talk-to");
            MenuOptionClicked peacefulWithLevel = npcExamination(2, "Wise Old Man", 123, "Talk-to");
            plugin.onMenuOptionClicked(peaceful);
            plugin.onMenuOptionClicked(peacefulWithLevel);
            plugin.onMenuOptionClicked(objectExamination(9));
            SwingUtilities.invokeAndWait(() ->
                check(overlaySize(overlay) == null,
                    "Peaceful NPCs and ordinary objects do not open a popup"));
            check(requests.get() == 0 && !peaceful.isConsumed() && !peacefulWithLevel.isConsumed(),
                "Ignore peaceful NPCs before looking up Wiki data and leave native Examine available");
            plugin.onMenuOptionClicked(first);
            check(firstStarted.await(4, TimeUnit.SECONDS), "Examine triggered a wiki request");
            NpcPopup panel = (NpcPopup) field("popup").get(plugin);
            plugin.onMenuOptionClicked(second);
            waitForText(panel, "8");
            releaseFirst.countDown();
            SwingUtilities.invokeAndWait(() ->
            {
                check(text(panel).contains("Abyssal demon"), "The current NPC stays visible");
                check(!text(panel).contains("99"), "The late response never replaces the current NPC");
            });
            check(!first.isConsumed() && !second.isConsumed(), "Native Examine event stays available");
            SwingUtilities.invokeAndWait(() ->
            {
                overlay.setBounds(new Rectangle(70, 30, 282, 218));
                clickOverlay(overlay, panel, "Defence");
            });
            SwingUtilities.invokeAndWait(() -> {});
            SwingUtilities.invokeAndWait(() ->
            {
                check(panel.scrollBar().getValue() == 0, "Defence opens at the top after Swing processes text layout");
                wheel(overlay, panel, 100, 140, 10, true);
                check(panel.scrollBar().getValue() > 0, "Defence can still be scrolled");
                clickOverlay(overlay, panel, "Attack");
            });
            SwingUtilities.invokeAndWait(() -> {});
            SwingUtilities.invokeAndWait(() ->
            {
                check(panel.scrollBar().getValue() == 0, "Attack starts at the top after scrolling Defence");
                clickOverlay(overlay, panel, "Overview");
            });
            SwingUtilities.invokeAndWait(() ->
            {
                Dimension preview = overlaySize(overlay);
                check(new Dimension(282, 218).equals(preview), "Compact Fixed overlay renders");
                check(overlay.isMovable(), "RuneLite can move the overlay");
                Rectangle bounds = new Rectangle(70, 30, preview.width, preview.height);
                overlay.setBounds(bounds);
                JLabel hp = tooltipLabel(panel, "Maximum hitpoints");
                check(hp != null && hp.isVisible()
                    && hp.getText().equals("2,500 HP") && hp.getBounds().width >= hp.getPreferredSize().width,
                    "Fixed-size header has room for the visible HP bar");
                Container stats = hp.getParent();
                JLabel[] labels = java.util.Arrays.stream(stats.getComponents()).filter(JLabel.class::isInstance)
                    .map(JLabel.class::cast).toArray(JLabel[]::new);
                JLabel name = labels[0];
                JLabel level = labels[1];
                JButton wiki = findButton(panel, "WIKI");
                JButton close = findButton(panel, "×");
                check("Abyssal demon".equals(name.getText()) && "LVL 124".equals(level.getText())
                    && wiki != null && "Open OSRS Wiki".equals(wiki.getToolTipText()) && close != null,
                    "Header shows the name, combat level and both actions");
                int right = 0;
                for (Component entry : List.of(name, level, hp, wiki, close))
                {
                    Rectangle position = SwingUtilities.convertRectangle(entry.getParent(), entry.getBounds(), panel);
                    check(position.x >= right && position.width >= entry.getPreferredSize().width,
                        "Name, LVL, HP, Wiki and close fit in order in the compact header");
                    right = position.x + position.width;
                }
                check(right <= preview.width, "Close is within the compact popup");
                check(text(panel).containsAll(List.of("STYLES", "Melee")), "Fixed Overview shows attack styles");
                JLabel weakness = tooltipLabel(panel, "Demonbane");
                java.awt.Point weaknessPoint = SwingUtilities.convertPoint(weakness, 8, 8, panel);
                mouse[0] = new Point(bounds.x + weaknessPoint.x, bounds.y + weaknessPoint.y);
                overlay.onMouseOver();
                check(tooltips.getTooltips().stream().anyMatch(tooltip -> "Demonbane".equals(tooltip.getText())),
                    "Hover on a weakness icon identifies it without an extra row in the card");

                clickOverlay(overlay, panel, "Drops");
                check(text(panel).contains("Rune reward"), "Drops opens the full table in the overlay");
                JLabel rate = tooltipLabel(panel, "[d 1] Solo rate.");
                check(rate != null, "The note is attached to the drop rate cell");
                java.awt.Point ratePoint = SwingUtilities.convertPoint(rate, rate.getWidth() / 2, rate.getHeight() / 2, panel);
                mouse[0] = new Point(bounds.x + ratePoint.x, bounds.y + ratePoint.y);
                overlay.onMouseOver();
                check(tooltips.getTooltips().stream().anyMatch(tooltip -> "[d 1] Solo rate.".equals(tooltip.getText())),
                    "Hover on the drop rate shows its Wiki footnote");
                int tooltipCount = tooltips.getTooltips().size();
                mouse[0] = new Point(bounds.x + ratePoint.x - 75, bounds.y + ratePoint.y);
                overlay.onMouseOver();
                check(tooltips.getTooltips().size() == tooltipCount, "Hover on the plain item cell has no redundant tooltip");
                wheel(overlay, panel, bounds.x + 30, bounds.y + 110, 1, true);
                JScrollBar scrollbar = panel.scrollBar();
                check(scrollbar.getValue() > 0, "Mouse wheel scrolls the complete loot list");
                int scrolled = scrollbar.getValue();
                Rectangle thumb = panel.scrollThumb();
                java.awt.Point scroll = SwingUtilities.convertPoint(scrollbar, thumb.x + thumb.width / 2,
                    thumb.y + thumb.height / 2, panel);
                int x = bounds.x + scroll.x;
                int y = bounds.y + scroll.y;
                MouseEvent press = new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, 0,
                    InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1);
                MouseEvent drag = new MouseEvent(panel, MouseEvent.MOUSE_DRAGGED, 0,
                    InputEvent.BUTTON1_DOWN_MASK, x, bounds.y + bounds.height - 4, 0, false, MouseEvent.NOBUTTON);
                MouseEvent release = new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, 0, 0, x,
                    bounds.y + bounds.height - 4, 1, false, MouseEvent.BUTTON1);
                overlay.mouseListener().mousePressed(press);
                overlay.mouseListener().mouseDragged(drag);
                overlay.mouseListener().mouseReleased(release);
                check(press.isConsumed() && drag.isConsumed() && release.isConsumed()
                    && scrollbar.getValue() > scrolled, "The scrollbar thumb is draggable");
                wheel(overlay, panel, bounds.x - 1, bounds.y + 30, 1, false);
                check(new Dimension(386, 290).equals(resizeOverlay(overlay, panel, 104, 72)),
                    "Dragging the corner grows both dimensions");
                check(text(panel).contains("Rune reward") && scrollbar.getValue() > 0,
                    "Resizing retains the selected tab and scroll position");
                check(new Dimension(270, 155).equals(resizeOverlay(overlay, panel, -250, -250)),
                    "Dragging the corner inward respects the minimum size");
                check(new Dimension(680, 490).equals(resizeOverlay(overlay, panel, 800, 800)),
                    "Dragging beyond the window stops at the canvas edge");
                check(new Dimension(350, 260).equals(resizeOverlay(overlay, panel, -330, -230)),
                    "Resize back to a comfortable size in Fixed mode");
                clickOverlay(overlay, panel, "Overview");
                ResizeableChanged mode = new ResizeableChanged();
                mode.setResized(true);
                plugin.onResizeableChanged(mode);
            });
            SwingUtilities.invokeAndWait(() ->
            {
                check(new Dimension(384, 310).equals(overlaySize(overlay)), "Resizable restores the wider overlay");
                click(panel, "Drops");
                overlay.refresh();
                wheel(overlay, panel, 100, 140, 1, true);
                fontSize[0] = 18;
                ConfigChanged event = new ConfigChanged();
                event.setGroup(NpcExamineConfig.GROUP);
                event.setKey("fontSize");
                plugin.onConfigChanged(event);
            });
            SwingUtilities.invokeAndWait(() ->
            {
                check(findButton(panel, "Drops").getFont().getSize() == 18 && text(panel).contains("Rune reward"),
                    "RuneLite config changes update the font on the selected tab");
                check(panel.scrollBar().getValue() > 0, "Changing settings retains the open tab's scroll position");
                fontSize[0] = 12;
                ConfigChanged event = new ConfigChanged();
                event.setGroup(NpcExamineConfig.GROUP);
                plugin.onConfigChanged(event);
            });
            plugin.onMenuOptionClicked(second);
            SwingUtilities.invokeAndWait(() ->
            {
                check(text(panel).contains("8"), "Cached lookup renders immediately");
                check(requests.get() == 3, "The first lookup uses the API, and a cached lookup skips both Wiki requests");
                check(new Dimension(350, 260).equals(overlaySize(overlay)), "Re-examine restores the Fixed size");
                check(click(panel, "×"), "Close button");
                check(overlaySize(overlay) == null, "Close clears the overlay");
            });
            plugin.onMenuOptionClicked(objectExamination(8));
            check(sawBank.await(4, TimeUnit.SECONDS), "Evaluate a chest candidate's Wiki article");
            SwingUtilities.invokeAndWait(() -> check(!text(panel).contains("Bank chest") && overlaySize(overlay) == null,
                "Bank chests do not show a loot popup"));
            MenuOptionClicked reward = objectExamination(415);
            plugin.onMenuOptionClicked(reward);
            waitForText(panel, "Chest reward");
            SwingUtilities.invokeAndWait(() ->
            {
                check(text(panel).contains("Reward chest") && !text(panel).contains("Abyssal demon"),
                    "Object lookups are distinct from NPCs with the same ID");
                check(overlaySize(overlay) != null, "Loot chests render an overlay");
                check(!text(panel).contains("2,500 HP"), "The previous monster's HP bar is cleared for loot chests");
                check(findButton(panel, "WIKI") != null && !text(panel).contains("LVL 124"),
                    "Loot chests retain the Wiki action without the previous monster's level");
                check(!reward.isConsumed(), "Chest keeps native Examine available");
            });
        }
        finally
        {
            releaseFirst.countDown();
            http.dispatcher().executorService().shutdownNow();
        }
    }

    private static void clickOverlay(ExamineOverlay overlay, NpcPopup popup, String name)
    {
        JButton button = findButton(popup, name);
        check(button != null, "Overlay has a " + name + " button");
        java.awt.Point point = SwingUtilities.convertPoint(button, button.getWidth() / 2, button.getHeight() / 2, popup);
        clickOverlayAt(overlay, popup, point);
    }

    private static void clickOverlayAt(ExamineOverlay overlay, NpcPopup popup, java.awt.Point point)
    {
        Rectangle bounds = overlay.getBounds();
        int x = bounds.x + point.x;
        int y = bounds.y + point.y;
        MouseEvent press = new MouseEvent(popup, MouseEvent.MOUSE_PRESSED, 0,
            InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1);
        MouseEvent release = new MouseEvent(popup, MouseEvent.MOUSE_RELEASED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1);
        MouseEvent click = new MouseEvent(popup, MouseEvent.MOUSE_CLICKED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1);
        overlay.mouseListener().mousePressed(press);
        overlay.mouseListener().mouseReleased(release);
        overlay.mouseListener().mouseClicked(click);
        check(press.isConsumed() && release.isConsumed() && click.isConsumed(), "Click is handled by the overlay");
    }

    private static Dimension resizeOverlay(ExamineOverlay overlay, NpcPopup popup, int deltaX, int deltaY)
    {
        Rectangle bounds = overlay.getBounds();
        int x = bounds.x + bounds.width - 4;
        int y = bounds.y + bounds.height - 4;
        MouseEvent press = new MouseEvent(popup, MouseEvent.MOUSE_PRESSED, 0,
            InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1);
        MouseEvent drag = new MouseEvent(popup, MouseEvent.MOUSE_DRAGGED, 0,
            InputEvent.BUTTON1_DOWN_MASK, x + deltaX, y + deltaY, 0, false, MouseEvent.NOBUTTON);
        MouseEvent release = new MouseEvent(popup, MouseEvent.MOUSE_RELEASED, 0, 0,
            x + deltaX, y + deltaY, 1, false, MouseEvent.BUTTON1);
        overlay.mouseListener().mousePressed(press);
        overlay.mouseListener().mouseDragged(drag);
        overlay.mouseListener().mouseReleased(release);
        check(press.isConsumed() && drag.isConsumed() && release.isConsumed(), "The resize handle captures a left drag");
        Dimension size = overlaySize(overlay);
        bounds.setSize(size);
        return size;
    }

    private static void wheel(ExamineOverlay overlay, NpcPopup popup, int x, int y, int rotation, boolean consumed)
    {
        MouseWheelEvent wheel = new MouseWheelEvent(popup, MouseEvent.MOUSE_WHEEL, 0, 0, x, y, 0, false,
            MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, rotation);
        overlay.mouseWheelMoved(wheel);
        check(wheel.isConsumed() == consumed, "Scrolling is captured only when pointing at the overlay");
    }

    private static Dimension overlaySize(ExamineOverlay overlay)
    {
        Graphics2D graphics = new BufferedImage(400, 350, BufferedImage.TYPE_INT_ARGB).createGraphics();
        try
        {
            return overlay.render(graphics);
        }
        finally
        {
            graphics.dispose();
        }
    }

    private static void waitForText(Container view, String value) throws Exception
    {
        for (int attempt = 0; attempt < 100; attempt++)
        {
            boolean[] found = {false};
            SwingUtilities.invokeAndWait(() -> found[0] = text(view).contains(value));
            if (found[0])
            {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Popup did not display " + value);
    }

    private static MenuOptionClicked examination(int id, String name)
    {
        return npcExamination(id, name, 124, "Attack");
    }

    private static MenuOptionClicked npcExamination(int id, String name, int level, String action)
    {
        NPCComposition composition = proxy(NPCComposition.class, "getActions", new String[] {action, null});
        NPC npc = proxy(NPC.class, "getId", id, "getName", name, "getCombatLevel", level,
            "getComposition", composition);
        MenuEntry entry = proxy(MenuEntry.class, "getNpc", npc, "getType", MenuAction.EXAMINE_NPC);
        return new MenuOptionClicked(entry);
    }

    private static MenuOptionClicked objectExamination(int id)
    {
        return new MenuOptionClicked(proxy(MenuEntry.class, "getType", MenuAction.EXAMINE_OBJECT, "getIdentifier", id));
    }

    private static <T> T proxy(Class<T> type, Object... methodsAndValues)
    {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (ignore, method, args) ->
        {
            for (int i = 0; i < methodsAndValues.length; i += 2)
            {
                if (method.getName().equals(methodsAndValues[i])) return methodsAndValues[i + 1];
            }
            return null;
        }));
    }

    private static void inject(NpcExaminePlugin plugin, String name, Object value) throws ReflectiveOperationException
    {
        field(name).set(plugin, value);
    }

    private static Field field(String name) throws ReflectiveOperationException
    {
        Field field = NpcExaminePlugin.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static List<String> text(Component component)
    {
        List<String> values = new ArrayList<>();
        collect(component, values);
        return values;
    }

    private static List<String> tooltips(Component component)
    {
        List<String> values = new ArrayList<>();
        collectTooltips(component, values);
        return values;
    }

    private static JLabel tooltipLabel(Component component, String tooltip)
    {
        if (component instanceof JLabel && tooltip.equals(((JLabel) component).getToolTipText()))
        {
            return (JLabel) component;
        }
        if (component instanceof Container)
        {
            for (Component child : ((Container) component).getComponents())
            {
                JLabel found = tooltipLabel(child, tooltip);
                if (found != null)
                {
                    return found;
                }
            }
        }
        return null;
    }

    private static void collectTooltips(Component component, List<String> values)
    {
        if (component instanceof JLabel && ((JLabel) component).getToolTipText() != null)
        {
            values.add(((JLabel) component).getToolTipText());
        }
        if (component instanceof Container)
        {
            for (Component child : ((Container) component).getComponents())
            {
                collectTooltips(child, values);
            }
        }
    }

    private static void collect(Component component, List<String> values)
    {
        if (component instanceof JLabel) values.add(((JLabel) component).getText());
        if (component instanceof JTextArea) values.add(((JTextArea) component).getText());
        if (component instanceof Container)
        {
            for (Component child : ((Container) component).getComponents())
            {
                collect(child, values);
            }
        }
    }

    private static boolean click(Component component, String name)
    {
        JButton button = findButton(component, name);
        if (button == null)
        {
            return false;
        }
        button.doClick(0);
        return true;
    }

    private static JButton findButton(Component component, String name)
    {
        if (component instanceof JButton && ((JButton) component).getText().equals(name))
        {
            return (JButton) component;
        }
        if (component instanceof Container)
        {
            for (Component child : ((Container) component).getComponents())
            {
                JButton found = findButton(child, name);
                if (found != null)
                {
                    return found;
                }
            }
        }
        return null;
    }

    private static void check(boolean condition, String reason)
    {
        if (!condition)
        {
            throw new AssertionError(reason);
        }
    }
}
