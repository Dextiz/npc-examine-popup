package se.sandr.npcexamine;

import java.io.IOException;
import java.io.StringReader;
import java.net.URI;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.text.MutableAttributeSet;
import javax.swing.text.html.HTML;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.parser.ParserDelegator;
import se.sandr.npcexamine.NpcData.Reference;
import se.sandr.npcexamine.NpcData.WikiText;

final class WikiArticleParser extends HTMLEditorKit.ParserCallback
{
    private static final Pattern PRICE = Pattern.compile("^([0-9][0-9,]*)");
    private static final Pattern NPC_ID = Pattern.compile("(?<![a-zA-Z0-9])[0-9]+(?![a-zA-Z0-9])");
    private static final Pattern DROP_LEVEL = Pattern.compile("\\blevel\\s+(\\d+)\\b");
    private static final String SECTION_SEPARATOR = " › ";
    private static final Pattern NUMBERED_DROP_TABLE = Pattern.compile(
        "^Drop table (\\d+)(?:$|" + Pattern.quote(SECTION_SEPARATOR) + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEADING_STAT = Pattern.compile("^[+\\-\u2212]?[0-9]");
    private static final String NPC_IMAGE = "npc image";
    private static final String CHATHEAD_SUFFIX = "_chathead.png";
    private static final Pattern OTHER_LOOT = Pattern.compile(
        "\\b(?:pickpocket(?:ing)?|thieving|stealing|shop stock)\\b", Pattern.CASE_INSENSITIVE);
    private static final Map<String, String> WIKI_FIELDS = Map.ofEntries(
        Map.entry("image", NPC_IMAGE),
        Map.entry("id", "npc id"), Map.entry("combat", "combat level"), Map.entry("version", "wiki variant"),
        Map.entry("max_hit_fmt", "max hit"), Map.entry("attack style", "attack style"),
        Map.entry("attack speed", "attack speed"), Map.entry("aggressive", "aggressive"),
        Map.entry("attributes", "attribute"), Map.entry("hitpoints", "hitpoints"),
        Map.entry("att", "attack level"), Map.entry("str", "strength level"), Map.entry("def", "defence level"),
        Map.entry("mage", "magic level"), Map.entry("range", "ranged level"),
        Map.entry("attbns", "melee accuracy"), Map.entry("strbns", "melee strength"),
        Map.entry("amagic", "magic accuracy"), Map.entry("mbns", "magic damage"),
        Map.entry("arange", "ranged accuracy"), Map.entry("rngbns", "ranged strength"),
        Map.entry("slaylvl", "slayer level"), Map.entry("slayxp", "slayer xp"),
        Map.entry("examine", "examine"), Map.entry("dstab", "stab defence"),
        Map.entry("dslash", "slash defence"), Map.entry("dcrush", "crush defence"),
        Map.entry("dmagic", "magic defence"), Map.entry("drange", "ranged defence"),
        Map.entry("dlight", "light ranged defence"),
        Map.entry("dstandard", "standard ranged defence"), Map.entry("dheavy", "heavy ranged defence"),
        Map.entry("elementalweaknesstype", "elemental weakness type"),
        Map.entry("elementalweaknesspercent", "elemental weakness percent"));
    private static final Map<String, List<String>> STAT_SECTIONS = Map.of(
        "combat stats", List.of("hitpoints", "attack level", "strength level", "defence level", "magic level", "ranged level"),
        "aggressive stats", List.of("melee accuracy", "melee strength", "magic accuracy", "magic damage",
            "ranged accuracy", "ranged strength"),
        "melee defence", List.of("stab defence", "slash defence", "crush defence"),
        "magic defence", List.of("magic defence", "elemental defence note"),
        "ranged defence", List.of("light ranged defence", "standard ranged defence", "heavy ranged defence"));
    private final Deque<Table> tables = new ArrayDeque<>();
    private final List<Map<String, WikiText>> infoboxes = new ArrayList<>();
    private final List<NpcData.DropGroup> groups = new ArrayList<>();
    private final Set<String> collectionItems = new LinkedHashSet<>();
    private final Map<String, String> notes = new LinkedHashMap<>();
    private final Map<String, String> chatheads = new LinkedHashMap<>();
    private String noteAnchor;
    private int noteDepth;
    private HTML.Tag noteTextTag;
    private int noteTextDepth;
    private final StringBuilder noteText = new StringBuilder();
    private final String[] headings = {"", "", "", ""};
    private int heading = -1;
    private final StringBuilder headingText = new StringBuilder();
    private int editDepth;
    private Map<String, Map<Integer, WikiText>> resources;
    private int resourceDivDepth;
    private int resourceSpanDepth;
    private int fieldDepth;
    private int valueDepth;
    private int resourceIndex;
    private String resourceField;
    private Cell resourceValue;

    static NpcData parse(URI source, String html, int npcId, int level) throws IOException
    {
        WikiArticleParser parser = new WikiArticleParser();
        new ParserDelegator().parse(new StringReader(html), parser, true);
        if (parser.infoboxes.isEmpty() && parser.groups.isEmpty())
        {
            throw new IOException("No supported NPC data found on the Wiki page.");
        }
        Map<String, WikiText> stats = parser.pickInfobox(npcId, level);
        boolean ambiguous = stats.isEmpty() && !parser.infoboxes.isEmpty();
        List<NpcData.DropGroup> selected = level == 0 ? parser.groups
            : ambiguous ? List.of() : parser.selectDrops(source, stats, level);
        String image = level == 0 ? "" : stat(stats, NPC_IMAGE);
        return new NpcData(source, stats, selected, ambiguous,
            parser.collectionItems, parser.notes, image, parser.chatheadFor(source, image));
    }

    private Map<String, WikiText> pickInfobox(int npcId, int level)
    {
        List<Map<String, WikiText>> unique = new ArrayList<>();
        for (Map<String, WikiText> box : infoboxes)
        {
            if (unique.stream().noneMatch(other -> sameStats(other, box)))
            {
                unique.add(box);
            }
        }
        if (level == 0)
        {
            return unique.size() == 1 ? unique.get(0) : Map.of();
        }
        List<Map<String, WikiText>> matches = matching(unique,
            box -> hasNpcId(stat(box, "npc id", "id"), npcId));
        if (matches.size() == 1)
        {
            return matches.get(0);
        }
        if (matches.isEmpty() && unique.stream().noneMatch(box ->
            NPC_ID.matcher(stat(box, "npc id", "id")).find()))
        {
            matches = unique;
        }
        List<Map<String, WikiText>> levels = matching(matches,
            box -> hasNumber(stat(box, "combat level"), level));
        if (levels.size() == 1)
        {
            return levels.get(0);
        }
        return matches.size() == 1 ? matches.get(0) : Map.of();
    }

    private static boolean sameStats(Map<String, WikiText> first, Map<String, WikiText> second)
    {
        return first.entrySet().stream().filter(entry -> !NPC_IMAGE.equals(entry.getKey()))
            .allMatch(entry -> entry.getValue().text.equals(stat(second, entry.getKey())))
            && second.keySet().stream().allMatch(key -> NPC_IMAGE.equals(key) || first.containsKey(key));
    }

    private String chatheadFor(URI source, String image)
    {
        if (image.isEmpty())
        {
            return "";
        }
        String renderName = fileName(image).replaceFirst("\\.[^.]+$", "");
        String pageName = fileName(source.getRawPath());
        return chatheads.getOrDefault(renderName + CHATHEAD_SUFFIX, chatheads.getOrDefault(pageName + CHATHEAD_SUFFIX, ""));
    }

    private static String fileName(String path)
    {
        int queryStart = path.indexOf('?');
        String cleanPath = queryStart < 0 ? path : path.substring(0, queryStart);
        return cleanPath.substring(cleanPath.lastIndexOf('/') + 1).replaceFirst("^\\d+px-", "").toLowerCase(Locale.ROOT);
    }

    private static String stat(Map<String, WikiText> values, String... keys)
    {
        for (String key : keys)
        {
            WikiText value = values.get(key);
            if (value != null)
            {
                return value.text;
            }
        }
        return "";
    }

    private List<NpcData.DropGroup> selectDrops(URI source, Map<String, WikiText> selected, int level)
    {
        Set<String> variants = new LinkedHashSet<>();
        for (Map<String, WikiText> box : infoboxes)
        {
            String variant = words(stat(box, "wiki variant"));
            if (!variant.isEmpty())
            {
                variants.add(variant);
            }
        }
        String current = words(stat(selected, "wiki variant"));
        List<NpcData.DropGroup> result = new ArrayList<>();
        for (NpcData.DropGroup group : groups)
        {
            Matcher numbered = NUMBERED_DROP_TABLE.matcher(group.title);
            boolean numberedTable = numbered.find();
            if (numberedTable && level == 5 && "1".equals(numbered.group(1))
                && ("/w/Goblin".equalsIgnoreCase(source.getPath()) || "/w/Goblins".equalsIgnoreCase(source.getPath())))
            {
                // The Goblin article scopes table 1 to levels 2 and 13.
                continue;
            }
            String heading = words(group.title);
            if (OTHER_LOOT.matcher(heading).find())
            {
                continue;
            }
            Matcher levels = DROP_LEVEL.matcher(heading);
            boolean scopedByLevel = false;
            boolean levelMatches = false;
            while (levels.find())
            {
                scopedByLevel = true;
                levelMatches |= levels.group(1).equals(Integer.toString(level));
            }
            if (scopedByLevel && !levelMatches)
            {
                continue;
            }
            List<String> scoped = new ArrayList<>();
            for (String variant : variants)
            {
                if (containsWords(heading, variant))
                {
                    scoped.add(variant);
                }
            }
            if (scoped.isEmpty() || scoped.contains(current))
            {
                result.add(numberedTable && scoped.isEmpty() && !scopedByLevel
                    ? new NpcData.DropGroup(group.title, group.drops, true) : group);
            }
        }
        return result;
    }

    private static String words(String value)
    {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").strip();
    }

    private static boolean containsWords(String value, String phrase)
    {
        return (" " + value + " ").contains(" " + phrase + " ");
    }

    private static boolean hasNpcId(String value, int npcId)
    {
        Matcher listed = NPC_ID.matcher(value);
        String wanted = Integer.toString(npcId);
        while (listed.find())
        {
            if (wanted.equals(listed.group()))
            {
                return true;
            }
        }
        return false;
    }

    private static List<Map<String, WikiText>> matching(List<Map<String, WikiText>> boxes,
        Predicate<Map<String, WikiText>> filter)
    {
        List<Map<String, WikiText>> matches = new ArrayList<>();
        for (Map<String, WikiText> box : boxes)
        {
            if (filter.test(box))
            {
                matches.add(box);
            }
        }
        return matches;
    }

    private static boolean hasNumber(String text, int number)
    {
        return number > 0 && Pattern.compile("(?<![0-9])" + number + "(?![0-9])").matcher(text).find();
    }

    @Override
    public void handleStartTag(HTML.Tag tag, MutableAttributeSet attributes, int position)
    {
        startNote(tag, attributes);
        if (tag == HTML.Tag.A)
        {
            Cell cell = resources == null ? currentCell() : resourceValue;
            String href = attr(attributes, HTML.Attribute.HREF);
            int fragment = href.lastIndexOf('#');
            if (cell != null && fragment >= 0 && href.startsWith("cite_note-", fragment + 1))
            {
                cell.referenceAnchor = href.substring(fragment + 1);
                cell.referenceStart = cell.text.length();
            }
        }
        if (tag == HTML.Tag.DIV && attr(attributes, HTML.Attribute.CLASS).contains("infobox-switch-resources")
            && resources == null && !infoboxes.isEmpty())
        {
            resources = new LinkedHashMap<>();
        }
        if (resources != null)
        {
            startResource(tag, attributes);
            return;
        }
        int newHeading = headingIndex(tag);
        if (newHeading >= 0)
        {
            heading = newHeading;
            headingText.setLength(0);
        }
        if (tag == HTML.Tag.TABLE)
        {
            String classes = attr(attributes, HTML.Attribute.CLASS);
            tables.push(new Table(classes, section()));
        }
        Table table = tables.peek();
        if (table != null)
        {
            if (tag == HTML.Tag.TR)
            {
                table.row = new ArrayList<>();
            }
            if ((tag == HTML.Tag.TD || tag == HTML.Tag.TH) && table.row != null)
            {
                table.cell = new Cell(tag == HTML.Tag.TH, attr(attributes, "data-attr-param"));
                table.row.add(table.cell);
            }
            if (tag == HTML.Tag.A && table.cell != null && table.cell.alt.isEmpty())
            {
                table.cell.alt = attr(attributes, HTML.Attribute.TITLE);
            }
        }
        if (tag == HTML.Tag.SPAN && (editDepth > 0 || attr(attributes, HTML.Attribute.CLASS).contains("mw-editsection")))
        {
            editDepth++;
        }
    }

    @Override
    public void handleEndTag(HTML.Tag tag, int position)
    {
        endNote(tag);
        if (tag == HTML.Tag.A)
        {
            Cell cell = resources == null ? currentCell() : resourceValue;
            if (cell != null && cell.referenceAnchor != null)
            {
                cell.references.add(new Reference(clean(cell.text.substring(cell.referenceStart)), cell.referenceAnchor));
                cell.referenceAnchor = null;
            }
        }
        if (resources != null)
        {
            endResource(tag);
            return;
        }
        int finishedHeading = headingIndex(tag);
        if (finishedHeading >= 0)
        {
            headings[finishedHeading] = clean(headingText);
            for (int i = finishedHeading + 1; i < headings.length; i++)
            {
                headings[i] = "";
            }
            heading = -1;
        }
        if (tag == HTML.Tag.SPAN && editDepth > 0)
        {
            editDepth--;
        }
        Table table = tables.peek();
        if (table == null)
        {
            return;
        }
        if (tag == HTML.Tag.TD || tag == HTML.Tag.TH)
        {
            table.cell = null;
        }
        if (tag == HTML.Tag.TR && table.row != null)
        {
            table.rows.add(table.row);
            table.row = null;
        }
        if (tag == HTML.Tag.TABLE)
        {
            tables.pop();
            readTable(table);
        }
    }

    @Override
    public void handleSimpleTag(HTML.Tag tag, MutableAttributeSet attributes, int position)
    {
        if (tag == HTML.Tag.BR && noteTextTag != null)
        {
            noteText.append(' ');
        }
        String image = tag == HTML.Tag.IMG ? imageSource(attributes) : "";
        if (image.toLowerCase(Locale.ROOT).contains(CHATHEAD_SUFFIX))
        {
            chatheads.putIfAbsent(fileName(image), image);
        }
        Cell cell = resources == null ? currentCell() : resourceValue;
        if (cell == null)
        {
            return;
        }
        if (tag == HTML.Tag.BR)
        {
            cell.text.append(" · ");
        }
        if (tag == HTML.Tag.IMG && cell.icon.isEmpty())
        {
            cell.icon = image;
            String alt = attr(attributes, HTML.Attribute.ALT);
            if (!alt.isBlank() && cell.alt.isBlank())
            {
                cell.alt = alt;
            }
        }
    }

    private static String imageSource(MutableAttributeSet attributes)
    {
        String source = attr(attributes, HTML.Attribute.SRC).strip();
        String lazySource = attr(attributes, "data-src").strip();
        return !lazySource.isEmpty() && (source.isEmpty() || source.startsWith("data:")) ? lazySource : source;
    }

    @Override
    public void handleText(char[] data, int position)
    {
        if (noteTextTag != null)
        {
            noteText.append(data);
        }
        if (resources != null)
        {
            if (resourceValue != null)
            {
                resourceValue.text.append(data);
            }
            return;
        }
        if (editDepth > 0)
        {
            return;
        }
        if (heading >= 0)
        {
            headingText.append(data);
        }
        Cell cell = currentCell();
        if (cell != null)
        {
            cell.text.append(data);
        }
    }

    private void startNote(HTML.Tag tag, MutableAttributeSet attributes)
    {
        if (tag == HTML.Tag.LI)
        {
            String id = attr(attributes, HTML.Attribute.ID);
            if (noteAnchor == null && id.startsWith("cite_note-"))
            {
                noteAnchor = id;
            }
            if (noteAnchor != null)
            {
                noteDepth++;
            }
        }
        if (noteTextTag == tag)
        {
            noteTextDepth++;
        }
        else if (noteAnchor != null && noteTextTag == null && (tag == HTML.Tag.SPAN || tag == HTML.Tag.DIV)
            && List.of(attr(attributes, HTML.Attribute.CLASS).split("\\s+")).stream()
                .anyMatch(css -> css.equals("reference-text") || css.equals("mw-reference-text")))
        {
            noteTextTag = tag;
            noteTextDepth = 1;
            noteText.setLength(0);
        }
    }

    private void endNote(HTML.Tag tag)
    {
        if (noteTextTag == tag && --noteTextDepth == 0)
        {
            String text = clean(noteText);
            if (!text.isEmpty())
            {
                notes.putIfAbsent(noteAnchor, text);
            }
            noteTextTag = null;
        }
        if (tag == HTML.Tag.LI && noteAnchor != null && --noteDepth == 0)
        {
            noteAnchor = null;
        }
    }

    private void startResource(HTML.Tag tag, MutableAttributeSet attributes)
    {
        if (tag == HTML.Tag.DIV)
        {
            resourceDivDepth++;
        }
        if (tag != HTML.Tag.SPAN)
        {
            return;
        }
        resourceSpanDepth++;
        String field = WIKI_FIELDS.get(attr(attributes, "data-attr-param"));
        if (field != null && resourceField == null)
        {
            resourceField = field;
            fieldDepth = resourceSpanDepth;
        }
        String index = attr(attributes, "data-attr-index");
        if (resourceField != null && resourceValue == null && index.matches("[0-9]{1,3}"))
        {
            resourceIndex = Integer.parseInt(index);
            valueDepth = resourceSpanDepth;
            resourceValue = new Cell(false, "");
        }
    }

    private void endResource(HTML.Tag tag)
    {
        if (tag == HTML.Tag.SPAN)
        {
            if (resourceValue != null && valueDepth == resourceSpanDepth)
            {
                resources.computeIfAbsent(resourceField, key -> new LinkedHashMap<>())
                    .put(resourceIndex, resourceValue.infoboxValue(resourceField));
                resourceValue = null;
            }
            if (resourceField != null && fieldDepth == resourceSpanDepth)
            {
                resourceField = null;
            }
            resourceSpanDepth--;
        }
        if (tag == HTML.Tag.DIV && --resourceDivDepth == 0)
        {
            applyResources();
            resources = null;
        }
    }

    private void applyResources()
    {
        Map<Integer, WikiText> ids = resources.getOrDefault("npc id", Map.of());
        List<Integer> indexes = new ArrayList<>();
        ids.forEach((index, value) ->
        {
            if (index > 0 && NPC_ID.matcher(value.text).find())
            {
                indexes.add(index);
            }
        });
        if (indexes.isEmpty())
        {
            return;
        }
        Map<String, WikiText> base = infoboxes.remove(infoboxes.size() - 1);
        for (int index : indexes)
        {
            Map<String, WikiText> variant = new LinkedHashMap<>(base);
            resources.forEach((field, values) ->
            {
                WikiText value = values.getOrDefault(index, values.get(0));
                if (value != null && !value.text.isBlank() && !value.text.equals("? (edit)"))
                {
                    WikiText visible = base.get(field);
                    variant.put(field, visible != null && value.references.isEmpty() && visible.text.equals(value.text)
                        ? visible : value);
                }
                else
                {
                    variant.remove(field);
                }
            });
            infoboxes.add(variant);
        }
    }

    private Cell currentCell()
    {
        Table table = tables.peek();
        return table == null ? null : table.cell;
    }

    private void readTable(Table table)
    {
        if (table.section.toLowerCase(Locale.ROOT).startsWith("collection log")
            && table.rows.stream().flatMap(List::stream)
                .anyMatch(cell -> cell.header && cell.value().equalsIgnoreCase("Item")))
        {
            for (List<Cell> row : table.rows)
            {
                row.stream().filter(cell -> !cell.header && !cell.value().isBlank()).findFirst()
                    .ifPresent(cell -> collectionItems.add(NpcData.itemKey(cell.value())));
            }
        }
        if (table.hasClass("infobox"))
        {
            Map<String, WikiText> stats = new LinkedHashMap<>();
            for (List<Cell> row : table.rows)
            {
                for (Cell cell : row)
                {
                    String field = WIKI_FIELDS.get(cell.wikiParam);
                    if (field != null)
                    {
                        WikiText value = cell.infoboxValue(field);
                        if (!value.text.isBlank())
                        {
                            stats.putIfAbsent(field, value);
                        }
                    }
                }
                if (row.size() < 2)
                {
                    if (!row.isEmpty() && row.get(0).header)
                    {
                        table.statSection = row.get(0).label().toLowerCase(Locale.ROOT);
                        table.defenceLabels = null;
                    }
                    continue;
                }
                String key = row.get(0).label().toLowerCase(Locale.ROOT);
                StringBuilder value = new StringBuilder();
                List<Reference> references = new ArrayList<>();
                for (Cell cell : row.subList(1, row.size()))
                {
                    if (!cell.label().isEmpty())
                    {
                        if (value.length() > 0)
                        {
                            value.append(" · ");
                        }
                        value.append(cell.label());
                        references.addAll(cell.references);
                    }
                }
                if (!key.isBlank() && value.length() > 0 && !row.get(1).header)
                {
                    stats.putIfAbsent(key, new WikiText(value.toString(), references));
                }
                List<String> fields = STAT_SECTIONS.get(table.statSection);
                if (fields != null && fields.size() == row.size() && row.stream().noneMatch(cell -> cell.header)
                    && LEADING_STAT.matcher(row.get(0).label()).find())
                {
                    for (int i = 0; i < fields.size(); i++)
                    {
                        if (!row.get(i).label().isBlank())
                        {
                            stats.putIfAbsent(fields.get(i), row.get(i).wikiText());
                        }
                    }
                }
                if (row.stream().allMatch(cell -> cell.header))
                {
                    table.defenceLabels = row.stream().map(Cell::label).toArray(String[]::new);
                }
                else if (table.defenceLabels != null && row.size() == table.defenceLabels.length
                    && row.stream().noneMatch(cell -> cell.header))
                {
                    for (int i = 0; i < row.size(); i++)
                    {
                        String label = table.defenceLabels[i].toLowerCase(Locale.ROOT)
                            .replaceFirst("\\s+bonus$", "");
                        if (!label.isBlank())
                        {
                            if (table.statSection.contains("defen"))
                            {
                                stats.putIfAbsent(label, row.get(i).wikiText());
                                stats.putIfAbsent(label + " defence", row.get(i).wikiText());
                            }
                            else if (label.contains("defen"))
                            {
                                stats.putIfAbsent(label, row.get(i).wikiText());
                            }
                        }
                    }
                    table.defenceLabels = null;
                }
            }
            if (stats.containsKey("combat level") || stats.containsKey("max hit")
                || stats.containsKey("examine") || stats.containsKey("npc id"))
            {
                infoboxes.add(stats);
            }
        }
        if (table.hasClass("item-drops"))
        {
            List<NpcData.Drop> drops = new ArrayList<>();
            for (List<Cell> row : table.rows)
            {
                List<Cell> values = new ArrayList<>();
                String icon = "";
                for (Cell cell : row)
                {
                    if (!cell.header)
                    {
                        if (icon.isEmpty() && !cell.icon.isEmpty())
                        {
                            icon = cell.icon;
                        }
                        if (!cell.value().isBlank())
                        {
                            values.add(cell);
                        }
                    }
                }
                if (values.size() >= 3)
                {
                    drops.add(new NpcData.Drop(values.get(0).wikiText(), values.get(1).wikiText(),
                        values.get(2).wikiText(), icon, table.section,
                        values.size() > 3 ? price(values.get(3).value()) : 0));
                }
            }
            if (!drops.isEmpty())
            {
                groups.add(new NpcData.DropGroup(table.section, drops));
            }
        }
    }

    private static long price(String text)
    {
        Matcher match = PRICE.matcher(text);
        if (!match.find())
        {
            return 0;
        }
        try
        {
            return Long.parseLong(match.group(1).replace(",", ""));
        }
        catch (NumberFormatException ignored)
        {
            return 0;
        }
    }

    private String section()
    {
        List<String> parts = new ArrayList<>();
        for (String part : headings)
        {
            if (!part.isEmpty() && !part.equalsIgnoreCase("Drops"))
            {
                parts.add(part);
            }
        }
        return parts.isEmpty() ? "Drops" : String.join(SECTION_SEPARATOR, parts);
    }

    private static int headingIndex(HTML.Tag tag)
    {
        if (tag == HTML.Tag.H2) return 0;
        if (tag == HTML.Tag.H3) return 1;
        if (tag == HTML.Tag.H4) return 2;
        if (tag == HTML.Tag.H5) return 3;
        return -1;
    }

    private static String attr(MutableAttributeSet attrs, Object key)
    {
        Object value = attrs.getAttribute(key);
        return value == null ? "" : value.toString();
    }

    private static String clean(CharSequence text)
    {
        return text.toString().replace('\u00a0', ' ').replaceAll("\\s+", " ").strip();
    }

    private static final class Table
    {
        final List<String> classes;
        final String section;
        final List<List<Cell>> rows = new ArrayList<>();
        List<Cell> row;
        Cell cell;
        String[] defenceLabels;
        String statSection = "";

        Table(String classes, String section)
        {
            this.classes = List.of(classes.split("\\s+"));
            this.section = section;
        }

        boolean hasClass(String cssClass)
        {
            return classes.contains(cssClass);
        }
    }

    private static final class Cell
    {
        final boolean header;
        final String wikiParam;
        final StringBuilder text = new StringBuilder();
        final List<Reference> references = new ArrayList<>();
        String referenceAnchor;
        int referenceStart;
        String icon = "";
        String alt = "";

        Cell(boolean header, String wikiParam)
        {
            this.header = header;
            this.wikiParam = wikiParam;
        }

        String value()
        {
            return clean(text);
        }

        String label()
        {
            String value = value();
            return value.isEmpty() ? alt : value;
        }

        WikiText wikiText()
        {
            return new WikiText(label(), references);
        }

        WikiText infoboxValue(String field)
        {
            return NPC_IMAGE.equals(field) ? new WikiText(icon, List.of()) : wikiText();
        }
    }
}
