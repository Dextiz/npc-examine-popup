package se.sandr.npcexamine;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.regex.Pattern;

final class NpcData
{
    static final String UNKNOWN_STAT = "\u2014";

    private static final Map<String, List<String>> HIGHLIGHTS = Map.of(
        "abyssal demon", List.of("Abyssal whip", "Abyssal dagger"),
        "greater abyssal demon", List.of("Abyssal whip", "Imbued heart", "Eternal gem"),
        "vorkath", List.of("Vorkath's head", "Draconic visage", "Skeletal visage", "Vorki"));
    private static final Pattern CHAMPION_SCROLL = Pattern.compile("\\bchampion(?:['’]s)?\\s+scroll\\b");
    private static final Pattern CLUE_DROP = Pattern.compile(
        "(?:clue\\s+scroll|scroll\\s+box)(?:\\s*\\((?:beginner|easy|medium|hard|elite|master)\\))?");
    private static final Pattern UNIQUE_SECTION = Pattern.compile("\\b(unique|uniques|signature)\\b");
    private static final Pattern WILDERNESS_SECTION = Pattern.compile("\\b(?:wilderness|wildy|krystilia)\\b");
    private static final Pattern OUTSIDE_WILDERNESS = Pattern.compile("\\b(?:non[- ]|outside (?:of )?(?:the )?)wilderness\\b");
    private static final Pattern MEMBERS_MARKER = Pattern.compile("(?i)\\s*\\(m\\)(?=\\s*(?:\\[[a-z0-9 ]+\\]\\s*)*$)");
    private static final Pattern MEMBERS_SECTION = Pattern.compile(
        "(?i)(?:^|\\s>\\s)members(?:[- ]only)?(?: drops)?(?=\\s>\\s|$)");
    final URI source;
    final String imagePath;
    final String chatheadPath;
    private final Map<String, WikiText> stats;
    private final Map<String, String> notes;
    final List<DropGroup> groups;
    final boolean ambiguousStats;
    private final Set<String> collectionItems;

    NpcData(URI source, Map<String, String> stats, List<DropGroup> groups, boolean ambiguousStats)
    {
        this(source, stats, groups, ambiguousStats, Set.of());
    }

    NpcData(URI source, Map<String, String> stats, List<DropGroup> groups, boolean ambiguousStats,
        Set<String> collectionItems)
    {
        this(source, plainStats(stats), groups, ambiguousStats, collectionItems, Map.of());
    }

    NpcData(URI source, Map<String, WikiText> stats, List<DropGroup> groups, boolean ambiguousStats,
        Set<String> collectionItems, Map<String, String> notes)
    {
        this(source, stats, groups, ambiguousStats, collectionItems, notes, "", "");
    }

    NpcData(URI source, Map<String, WikiText> stats, List<DropGroup> groups, boolean ambiguousStats,
        Set<String> collectionItems, Map<String, String> notes, String imagePath, String chatheadPath)
    {
        this.source = source;
        this.imagePath = imagePath;
        this.chatheadPath = chatheadPath;
        this.stats = Map.copyOf(stats);
        this.notes = Map.copyOf(notes);
        this.groups = List.copyOf(groups);
        this.ambiguousStats = ambiguousStats;
        this.collectionItems = Set.copyOf(collectionItems);
    }

    String stat(String... labels)
    {
        return statText(labels).text;
    }

    WikiText statText(String... labels)
    {
        for (String label : labels)
        {
            WikiText value = stats.get(label);
            if (value != null && !value.text.isBlank())
            {
                return value;
            }
        }
        return WikiText.UNKNOWN;
    }

    String tooltip(String fallback, WikiText value)
    {
        StringJoiner tooltip = new StringJoiner("<br>");
        if (fallback != null)
        {
            tooltip.add(escapeTooltip(fallback));
        }
        Set<String> shown = new java.util.HashSet<>();
        for (Reference reference : value.references)
        {
            String note = notes.get(reference.anchor);
            if (note != null && shown.add(reference.anchor))
            {
                String[] words = (reference.marker + " " + note).strip().split(" +");
                StringJoiner line = new StringJoiner(" ");
                for (String word : words)
                {
                    if (line.length() != 0 && line.length() + word.length() > 56)
                    {
                        tooltip.add(escapeTooltip(line.toString()));
                        line = new StringJoiner(" ");
                    }
                    line.add(word);
                }
                tooltip.add(escapeTooltip(line.toString()));
            }
        }
        return tooltip.length() == 0 ? null : tooltip.toString();
    }

    private static String escapeTooltip(String text)
    {
        return text.replace("<", "‹").replace(">", "›");
    }

    private static Map<String, WikiText> plainStats(Map<String, String> stats)
    {
        Map<String, WikiText> result = new LinkedHashMap<>();
        stats.forEach((key, value) -> result.put(key, new WikiText(value)));
        return result;
    }

    static final class WikiText
    {
        static final WikiText UNKNOWN = new WikiText(UNKNOWN_STAT);
        final String text;
        final List<Reference> references;

        WikiText(String text)
        {
            this(text, List.of());
        }

        WikiText(String text, List<Reference> references)
        {
            this.text = text;
            this.references = List.copyOf(references);
        }

        WikiText withText(String newText)
        {
            return new WikiText(newText, references);
        }
    }

    static final class Reference
    {
        final String marker;
        final String anchor;

        Reference(String marker, String anchor)
        {
            this.marker = marker;
            this.anchor = anchor;
        }
    }

    List<Drop> featured(String npcName)
    {
        return featured(npcName, false);
    }

    List<Drop> featured(String npcName, boolean alternative)
    {
        List<String> names = HIGHLIGHTS.getOrDefault(npcName.toLowerCase(Locale.ROOT), List.of());
        Map<String, Drop> featured = new LinkedHashMap<>();
        Map<List<String>, Drop> clues = new LinkedHashMap<>();
        List<Drop> drops = new ArrayList<>();
        for (DropGroup group : groups)
        {
            if (group.alternative != alternative)
            {
                continue;
            }
            for (Drop drop : group.drops)
            {
                String key = itemKey(drop.item);
                if (CLUE_DROP.matcher(key).matches())
                {
                    List<String> clueKey = new ArrayList<>(List.of(key, drop.quantity, drop.rate, drop.section));
                    drop.rateText.references.forEach(reference -> clueKey.add(reference.anchor));
                    clues.putIfAbsent(clueKey, drop);
                    continue;
                }
                drops.add(drop);
                if (CHAMPION_SCROLL.matcher(key).find())
                {
                    featured.putIfAbsent(key, drop);
                }
            }
        }
        int championScrollCount = featured.size();
        for (String name : names)
        {
            String key = itemKey(name);
            drops.stream().filter(drop -> itemKey(drop.item).equals(key)).findFirst()
                .ifPresent(drop -> featured.putIfAbsent(key, drop));
        }
        for (Drop drop : drops)
        {
            String key = itemKey(drop.item);
            if (UNIQUE_SECTION.matcher(drop.section.toLowerCase(Locale.ROOT)).find() || collectionItems.contains(key))
            {
                featured.putIfAbsent(key, drop);
            }
        }
        if (featured.isEmpty())
        {
            drops.stream()
                .filter(drop -> drop.guidePrice > 0 && !drop.rate.equalsIgnoreCase("Always"))
                .sorted(Comparator.comparingLong((Drop drop) -> drop.guidePrice).reversed())
                .forEach(drop ->
                {
                    if (featured.size() < 3)
                    {
                        featured.putIfAbsent(itemKey(drop.item), drop);
                    }
                });
        }
        List<Drop> result = new ArrayList<>(featured.values());
        result.addAll(championScrollCount, clues.values());
        return List.copyOf(result);
    }

    static String itemKey(String item)
    {
        return item.toLowerCase(Locale.ROOT).replace('’', '\'')
            .replaceFirst("(?:\\s*\\[[a-z0-9 ]+\\])+$", "")
            .replaceFirst("\\s*\\(m\\)$", "").strip();
    }

    static final class DropGroup
    {
        final String title;
        final List<Drop> drops;
        final boolean alternative;

        DropGroup(String title, List<Drop> drops)
        {
            this(title, drops, false);
        }

        DropGroup(String title, List<Drop> drops, boolean alternative)
        {
            this.title = title;
            this.drops = List.copyOf(drops);
            this.alternative = alternative;
        }
    }

    static final class Drop
    {
        final String item;
        final String quantity;
        final String rate;
        final String iconPath;
        final String section;
        final long guidePrice;
        final WikiText itemText;
        final WikiText quantityText;
        final WikiText rateText;

        Drop(String item, String quantity, String rate, String iconPath, String section, long guidePrice)
        {
            this(new WikiText(item), new WikiText(quantity), new WikiText(rate), iconPath, section, guidePrice);
        }

        Drop(WikiText item, WikiText quantity, WikiText rate, String iconPath, String section, long guidePrice)
        {
            this.item = item.text;
            this.quantity = quantity.text;
            this.rate = rate.text;
            itemText = item;
            quantityText = quantity;
            rateText = rate;
            this.iconPath = iconPath;
            this.section = section;
            this.guidePrice = guidePrice;
        }

        boolean isWilderness()
        {
            String heading = section.toLowerCase(Locale.ROOT);
            return itemKey(item).equals("larran's key")
                || (WILDERNESS_SECTION.matcher(heading).find() && !OUTSIDE_WILDERNESS.matcher(heading).find());
        }

        boolean isClueDrop()
        {
            return CLUE_DROP.matcher(itemKey(item)).matches();
        }

        String displayName()
        {
            return MEMBERS_MARKER.matcher(item).replaceFirst("").strip();
        }

        String membershipLabel()
        {
            if (MEMBERS_SECTION.matcher(section).find())
            {
                return "Members-only drop";
            }
            return MEMBERS_MARKER.matcher(item).find() ? "Members only" : "";
        }
    }
}
