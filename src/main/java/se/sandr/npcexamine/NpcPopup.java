package se.sandr.npcexamine;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.text.DefaultCaret;
import net.runelite.api.SpriteID;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.LinkBrowser;
import net.runelite.http.api.item.ItemPrice;
import se.sandr.npcexamine.NpcData.Reference;
import se.sandr.npcexamine.NpcData.WikiText;

final class NpcPopup extends JPanel
{
    private static final Dimension RESIZABLE_SIZE = new Dimension(384, 310);
    private static final Dimension FIXED_SIZE = new Dimension(282, 218);
    private static final Color BG = new Color(40, 35, 29);
    private static final Color ROW = new Color(52, 45, 37);
    private static final Color STAT_HEADER = new Color(64, 51, 36);
    private static final Color LINE = new Color(101, 83, 55);
    private static final Color TEXT = new Color(239, 225, 194);
    private static final Color MUTED = new Color(194, 179, 150);
    private static final Color GOLD = new Color(238, 188, 95);
    private static final Color ACTIVE = new Color(101, 69, 29);
    private static final Color HEALTH_FILL = new Color(119, 49, 40);
    private static final Color HEALTH_EDGE = new Color(181, 101, 79);
    private static final Font FONT = new Font(Font.DIALOG, Font.PLAIN, 12);
    private static final int OVERVIEW_ICON_SIZE = 16;
    private static final int HEADER_GAP = 5;
    private static final int TAB_GAP = 2;
    private static final int NPC_PORTRAIT_SIZE = 24;
    private static final String DETAILS_CARD = "details";
    private static final String IMAGE_CARD = "image";
    private static final String SHOW_NPC_IMAGE = "Show full NPC image";
    private static final String BACK_TO_DETAILS = "Back to NPC details";
    private static final String[] TABS = {"Overview", "Drops", "Attack", "Defence", "More"};
    private static final Pattern RATE_DECIMAL = Pattern.compile("([0-9][0-9,]*\\.[0-9]+)(%)?");
    private static final Pattern RATE_FRACTION = Pattern.compile("([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*/\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)");
    private static final Pattern RATE_PERCENT = Pattern.compile("([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*%");
    private static final Pattern MAX_HP = Pattern.compile("([0-9]+(?:,[0-9]{3})*)(?:\\s*\\[[^\\]]+\\])*\\s*");
    private static final Color COMMON_RATE = new Color(132, 212, 131);
    private static final Color MID_RATE = new Color(227, 188, 96);
    private static final Color RARE_RATE = new Color(249, 118, 112);
    private static final Color GOLD_RATE = new Color(255, 215, 91);
    private static final long ICON_RETRY_DELAY = TimeUnit.SECONDS.toNanos(30);

    private NpcExamineConfig config = new NpcExamineConfig() {};
    private int fontSize = config.fontSize();
    private final JLabel title = label("", TEXT, true);
    private final JLabel healthBar = label("", TEXT, true);
    private final JLabel level = label("", MUTED, true);
    private final JPanel headerActions = new JPanel(new BorderLayout(HEADER_GAP, 0));
    private final Component portraitGap = Box.createHorizontalStrut(HEADER_GAP);
    private final JButton portraitButton;
    private final JButton wikiButton;
    private final JButton dismiss;
    private final JButton[] tabs = new JButton[TABS.length];
    private final JScrollPane scroll = new JScrollPane();
    private final CardLayout contentLayout = new CardLayout();
    private final JPanel content = new JPanel(contentLayout);
    private final NpcImageView fullNpcImage = new NpcImageView();
    private final Map<String, IconState> icons = new LinkedHashMap<>(64, 0.75f, true);
    private final WikiClient wiki;
    private final ItemManager itemManager;
    private final SpriteManager spriteManager;
    private String npcName;
    private int npcId;
    private URI lookup;
    private Runnable retry;
    private int selected;
    private boolean loading;
    private boolean compact;
    private boolean lootChest;
    private Runnable assetsChanged = () -> {};
    private NpcData data;

    NpcPopup(WikiClient wiki, ItemManager itemManager, SpriteManager spriteManager, Runnable close)
    {
        super(new BorderLayout());
        this.wiki = wiki;
        this.itemManager = itemManager;
        this.spriteManager = spriteManager;
        setBackground(BG);
        setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE, 2),
            BorderFactory.createEmptyBorder(5, 6, 12, 6)));
        setPreferredSize(RESIZABLE_SIZE);

        JPanel top = new JPanel(new BorderLayout(6, 6));
        top.setOpaque(false);
        JPanel heading = new JPanel(new BorderLayout(HEADER_GAP, 0));
        heading.setOpaque(false);
        JPanel nameAndStats = new JPanel();
        nameAndStats.setLayout(new BoxLayout(nameAndStats, BoxLayout.X_AXIS));
        nameAndStats.setOpaque(false);
        level.setBorder(BorderFactory.createEmptyBorder(0, HEADER_GAP, 0, 0));
        healthBar.setHorizontalAlignment(SwingConstants.CENTER);
        healthBar.setOpaque(true);
        healthBar.setBackground(HEALTH_FILL);
        healthBar.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(HEALTH_EDGE),
            BorderFactory.createEmptyBorder(1, 4, 1, 4)));
        healthBar.setVisible(false);
        portraitButton = button("", this::toggleNpcImage);
        portraitButton.setBorder(BorderFactory.createLineBorder(LINE));
        Dimension portraitSize = new Dimension(NPC_PORTRAIT_SIZE, NPC_PORTRAIT_SIZE);
        portraitButton.setPreferredSize(portraitSize);
        portraitButton.setMinimumSize(portraitSize);
        portraitButton.setMaximumSize(portraitSize);
        portraitButton.setVisible(false);
        portraitGap.setVisible(false);
        nameAndStats.add(portraitButton);
        nameAndStats.add(portraitGap);
        nameAndStats.add(title);
        nameAndStats.add(level);
        nameAndStats.add(Box.createHorizontalStrut(HEADER_GAP));
        nameAndStats.add(healthBar);
        nameAndStats.add(Box.createHorizontalGlue());
        heading.add(nameAndStats, BorderLayout.CENTER);

        headerActions.setOpaque(false);
        wikiButton = button("WIKI", this::openWiki);
        wikiButton.setBorder(buttonBorder(3));
        wikiButton.setForeground(GOLD);
        wikiButton.setToolTipText("Open OSRS Wiki");
        wikiButton.getAccessibleContext().setAccessibleName("Open OSRS Wiki");
        headerActions.add(wikiButton, BorderLayout.CENTER);
        dismiss = button("×", close);
        dismiss.setToolTipText("Close Examine popup");
        dismiss.getAccessibleContext().setAccessibleName("Close Examine popup");
        headerActions.add(dismiss, BorderLayout.EAST);
        heading.add(headerActions, BorderLayout.EAST);
        top.add(heading, BorderLayout.NORTH);

        JPanel tabBar = new JPanel(new GridBagLayout());
        tabBar.setOpaque(false);
        GridBagConstraints tabPosition = new GridBagConstraints();
        tabPosition.gridy = 0;
        tabPosition.weightx = 1;
        tabPosition.fill = GridBagConstraints.HORIZONTAL;
        for (int i = 0; i < TABS.length; i++)
        {
            final int index = i;
            tabs[i] = button(TABS[i], () ->
            {
                showNpcImage(false);
                select(index);
            });
            tabs[i].setBorder(buttonBorder(4));
            tabPosition.gridx = i;
            tabPosition.insets = new Insets(0, i == 0 ? 0 : TAB_GAP, 0, 0);
            tabBar.add(tabs[i], tabPosition);
        }
        top.add(tabBar, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        updateHeaderFonts();

        scroll.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        scroll.setBackground(BG);
        scroll.getViewport().setBackground(BG);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        JScrollBar vertical = scrollBar();
        vertical.setUI(new PopupScrollBar());
        vertical.setBorder(BorderFactory.createEmptyBorder());
        vertical.setUnitIncrement(22);
        content.setOpaque(false);
        content.add(scroll, DETAILS_CARD);
        content.add(fullNpcImage, IMAGE_CARD);
        add(content, BorderLayout.CENTER);
    }

    void setConfig(NpcExamineConfig config)
    {
        this.config = config;
        fontSize = Math.max(NpcExamineConfig.MIN_FONT_SIZE, Math.min(NpcExamineConfig.MAX_FONT_SIZE, config.fontSize()));
        updateHeaderFonts();
        level.setVisible(config.showCombatLevel() && !lootChest);
        if (npcName != null)
        {
            updateHealthBar();
            select(selected);
        }
    }

    private void updateHeaderFonts()
    {
        healthBar.setFont(font(true, -1));
        level.setFont(font(true, compact ? -1 : 0));
        wikiButton.setFont(font(true, compact ? -2 : -1));
        dismiss.setFont(font(true, 0));
    }

    @Override
    public void doLayout()
    {
        Insets insets = getInsets();
        int available = getWidth() - insets.left - insets.right;
        fitTitle(available);
        int sizeOffset = compact ? -1 : 0;
        Font tabFont = font(true, sizeOffset);
        while (tabFont.getSize() > NpcExamineConfig.MIN_FONT_SIZE && tabWidth(tabFont) > available)
        {
            tabFont = font(true, --sizeOffset);
        }
        for (JButton tab : tabs)
        {
            tab.setFont(tabFont);
        }
        super.doLayout();
    }

    private void fitTitle(int available)
    {
        int width = available - headerActions.getPreferredSize().width - 2 * HEADER_GAP;
        width -= level.isVisible() ? level.getPreferredSize().width : 0;
        width -= healthBar.isVisible() ? healthBar.getPreferredSize().width : 0;
        width -= portraitButton.isVisible() ? NPC_PORTRAIT_SIZE + HEADER_GAP : 0;
        int offset = 3;
        Font nameFont = font(true, offset);
        while (nameFont.getSize() > NpcExamineConfig.MIN_FONT_SIZE
            && getFontMetrics(nameFont).stringWidth(title.getText()) > width)
        {
            nameFont = font(true, --offset);
        }
        title.setFont(nameFont);
        title.setMinimumSize(new Dimension(0, title.getPreferredSize().height));
    }

    private int tabWidth(Font font)
    {
        FontMetrics metrics = getFontMetrics(font);
        int width = 0;
        for (int i = 0; i < tabs.length; i++)
        {
            JButton tab = tabs[i];
            if (tab.isVisible())
            {
                Insets insets = tab.getInsets();
                width += metrics.stringWidth(tab.getText()) + insets.left + insets.right + (i == 0 ? 0 : TAB_GAP);
            }
        }
        return width;
    }

    void setCompact(boolean compact)
    {
        if (this.compact == compact)
        {
            return;
        }
        this.compact = compact;
        setPreferredSize(defaultSize(compact));
        updateHeaderFonts();
        select(selected);
    }

    static Dimension defaultSize(boolean fixed)
    {
        return new Dimension(fixed ? FIXED_SIZE : RESIZABLE_SIZE);
    }

    JScrollBar scrollBar()
    {
        return scroll.getVerticalScrollBar();
    }

    Rectangle scrollThumb()
    {
        return ((PopupScrollBar) scrollBar().getUI()).thumbBounds();
    }

    void onAssetsChanged(Runnable assetsChanged)
    {
        this.assetsChanged = assetsChanged;
    }

    void begin(int id, String name, int combatLevel, Runnable retry)
    {
        npcName = name;
        npcId = id;
        this.retry = retry;
        lootChest = combatLevel == 0;
        lookup = WikiClient.lookupUrl(id, name, lootChest);
        tabs[0].setVisible(!lootChest);
        tabs[2].setVisible(!lootChest);
        tabs[3].setVisible(!lootChest);
        title.setText(plain(name));
        level.setText(combatLevel > 0 ? "LVL " + combatLevel : "");
        level.setVisible(config.showCombatLevel() && !lootChest);
        loading = true;
        data = null;
        fullNpcImage.image = null;
        portraitButton.setIcon(null);
        portraitButton.setVisible(false);
        portraitGap.setVisible(false);
        showNpcImage(false);
        updateHealthBar();
        select(lootChest ? 1 : 0);
    }

    boolean isLoading()
    {
        return loading;
    }

    void display(NpcData data)
    {
        loading = false;
        this.data = data;
        updateHealthBar();
        select(selected);
        if (!lootChest && data != null && !data.imagePath.isEmpty() && wiki != null)
        {
            loadNpcImage(data);
        }
    }

    private void loadNpcImage(NpcData target)
    {
        wiki.fetchNpcImage(target.imagePath, image -> SwingUtilities.invokeLater(() ->
        {
            if (data != target || image == null)
            {
                return;
            }
            fullNpcImage.image = image;
            setPortraitIcon(image);
            portraitButton.setVisible(true);
            portraitGap.setVisible(true);
            assetsChanged.run();
            if (!target.chatheadPath.isEmpty())
            {
                wiki.fetchIcon(target.chatheadPath, chathead -> SwingUtilities.invokeLater(() ->
                {
                    if (data == target && chathead != null)
                    {
                        setPortraitIcon(chathead);
                        assetsChanged.run();
                    }
                }));
            }
        }));
    }

    private void setPortraitIcon(BufferedImage image)
    {
        double scale = (double) (NPC_PORTRAIT_SIZE - 2) / Math.max(image.getWidth(), image.getHeight());
        int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
        portraitButton.setIcon(new ImageIcon(image.getScaledInstance(width, height, java.awt.Image.SCALE_SMOOTH)));
    }

    private void toggleNpcImage()
    {
        showNpcImage(!isShowingNpcImage());
    }

    boolean isShowingNpcImage()
    {
        return fullNpcImage.isVisible();
    }

    private void showNpcImage(boolean show)
    {
        String action = show ? BACK_TO_DETAILS : SHOW_NPC_IMAGE;
        portraitButton.setToolTipText(action);
        portraitButton.getAccessibleContext().setAccessibleName(action);
        portraitButton.setBackground(show ? ACTIVE : ROW);
        contentLayout.show(content, show ? IMAGE_CARD : DETAILS_CARD);
    }

    private void openWiki()
    {
        URI target = data == null ? lookup : data.source;
        LinkBrowser.browse(target.toString());
    }

    private void updateHealthBar()
    {
        WikiText hitpoints = !config.showHealthBar() || data == null || lootChest || data.ambiguousStats ? WikiText.UNKNOWN
            : data.statText("hitpoints", "health");
        Matcher number = MAX_HP.matcher(hitpoints.text);
        if (number.matches())
        {
            String maximum = number.group(1);
            healthBar.setText(maximum + " HP");
            healthBar.setToolTipText(data.tooltip("Maximum hitpoints", hitpoints));
            healthBar.setVisible(true);
        }
        else
        {
            healthBar.setVisible(false);
            healthBar.setText("");
            healthBar.setToolTipText(null);
        }
    }

    private void select(int index)
    {
        selected = index;
        for (int i = 0; i < tabs.length; i++)
        {
            tabs[i].setBackground(i == selected ? ACTIVE : ROW);
            tabs[i].setForeground(i == selected ? GOLD : TEXT);
        }
        JPanel view = new ScrollColumn();
        if (loading)
        {
            add(view, label("Loading from OSRS Wiki…", MUTED, false));
        }
        else if (data == null)
        {
            add(view, paragraph("Wiki data could not be loaded for this NPC."));
            add(view, button("Retry", retry));
            add(view, button("Open OSRS Wiki", this::openWiki));
        }
        else
        {
            switch (selected)
            {
                case 0: overview(view); break;
                case 1: drops(view); break;
                case 2: attack(view); break;
                case 3: defence(view); break;
                case 4: more(view); break;
                default: throw new IllegalStateException("Unknown tab: " + selected);
            }
        }
        view.add(Box.createVerticalGlue());
        scroll.setViewportView(view);
        scroll.getVerticalScrollBar().setValue(0);
    }

    private void overview(JPanel view)
    {
        List<JPanel> metrics = new ArrayList<>(3);
        if (config.overviewMaxHit())
        {
            metrics.add(metric("MAX HIT", data.statText("max hit", "max hits")));
        }
        if (config.overviewAttackStyles())
        {
            metrics.add(metric(compact ? "STYLES" : "ATTACK STYLES", attackStyleText()));
        }
        if (config.overviewWeakness())
        {
            metrics.add(weaknessMetric());
        }
        if (!metrics.isEmpty())
        {
            int columns = compact && fontSize > 14 && metrics.size() == 3 ? 2 : metrics.size();
            JPanel summary = new JPanel(new GridLayout(0, columns, 5, 4));
            summary.setOpaque(false);
            metrics.forEach(summary::add);
            add(view, summary);
        }
        if (config.overviewMainDrops())
        {
            mainDrops(view);
        }
        if (data.ambiguousStats)
        {
            add(view, paragraph("No exact Wiki match for NPC ID " + npcId + "."));
        }
        if (view.getComponentCount() == 0)
        {
            add(view, paragraph("Choose what to show in the NPC Examine Popup settings."));
        }
    }

    private void mainDrops(JPanel view)
    {
        List<NpcData.Drop> featured = data.featured(npcName);
        List<NpcData.Drop> alternatives = data.featured(npcName, true);
        if (!featured.isEmpty() || alternatives.isEmpty())
        {
            add(view, label("Main drops", GOLD, true));
            if (featured.isEmpty())
            {
                add(view, label(data.groups.isEmpty() ? "No drop table found" : "See all items in Drops", MUTED, false));
            }
            featuredDrops(view, featured);
        }
        if (!alternatives.isEmpty())
        {
            JLabel title = label("Possible drops", GOLD, true);
            title.setToolTipText("The Wiki does not identify an exact drop table for this variant.");
            add(view, title);
            featuredDrops(view, alternatives);
        }
    }

    private void featuredDrops(JPanel view, List<NpcData.Drop> featured)
    {
        int limit = config.overviewDropLimit();
        int remaining = limit > 0 ? limit : featured.size();
        for (NpcData.Drop drop : featured)
        {
            boolean clue = drop.isClueDrop();
            if (clue || remaining > 0)
            {
                add(view, dropRow(drop, config.overviewQuantities(), clue || config.showDropRates()));
                if (!clue)
                {
                    remaining--;
                }
            }
        }
    }

    private void drops(JPanel view)
    {
        if (data.groups.isEmpty())
        {
            add(view, paragraph("No drop table was found on the Wiki page."));
            return;
        }
        add(view, row("Item", config.showDropQuantities() ? "Qty" : "", config.showDropRates() ? "Drop rate" : "",
            TEXT, true, null));
        for (NpcData.DropGroup group : data.groups)
        {
            JLabel heading = label(group.alternative ? "Possible: " + group.title : group.title, GOLD, true);
            if (group.alternative)
            {
                heading.setToolTipText("The Wiki does not identify an exact drop table for this variant.");
            }
            add(view, heading);
            for (NpcData.Drop drop : group.drops)
            {
                add(view, dropRow(drop, config.showDropQuantities(), config.showDropRates()));
            }
        }
        add(view, button("Drop notes on OSRS Wiki", () -> LinkBrowser.browse(data.source.toString())));
    }

    private void attack(JPanel view)
    {
        statBand(view, "Combat stats", SpriteID.MULTI_COMBAT_ZONE_CROSSED_SWORDS,
            statTile("HP", "Hitpoints", SpriteID.SKILL_HITPOINTS, data.statText("hitpoints", "health")),
            statTile("Atk", "Attack level", SpriteID.SKILL_ATTACK, data.statText("attack level")),
            statTile("Str", "Strength level", SpriteID.SKILL_STRENGTH, data.statText("strength level")),
            statTile("Def", "Defence level", SpriteID.SKILL_DEFENCE, data.statText("defence level")),
            statTile("Mag", "Magic level", SpriteID.SKILL_MAGIC, data.statText("magic level")),
            statTile("Rng", "Ranged level", SpriteID.SKILL_RANGED, data.statText("ranged level")));
        statBand(view, "Attack bonuses", SpriteID.SKILL_ATTACK,
            statTile("M. Atk", "Melee accuracy", SpriteID.SKILL_ATTACK, data.statText("melee accuracy")),
            statTile("M. Str", "Melee strength", SpriteID.SKILL_STRENGTH, data.statText("melee strength")),
            statTile("Mag. Atk", "Magic accuracy", SpriteID.SKILL_MAGIC, data.statText("magic accuracy")),
            statTile("Mag. Dmg", "Magic damage", SpriteID.COMBAT_STYLE_MAGIC_ACCURATE, data.statText("magic damage")),
            statTile("Rng. Atk", "Ranged accuracy", SpriteID.SKILL_RANGED, data.statText("ranged accuracy")),
            statTile("Rng. Str", "Ranged strength", SpriteID.COMBAT_STYLE_BOW_ACCURATE, data.statText("ranged strength")));

        JPanel behavior = column();
        behavior.add(detail("Aggressive", data.statText("aggressive", "aggression")));
        behavior.add(detail("Aggression range", data.statText("aggression range", "aggro range")));
        behavior.add(detail("Attack styles", attackStyleText()));
        behavior.add(detail("Attack speed", data.statText("attack speed")));
        add(view, statSection("Behaviour", SpriteID.SKILL_ATTACK, behavior));
    }

    private void defence(JPanel view)
    {
        statBand(view, "Melee defence", SpriteID.SKILL_DEFENCE,
            defenceTile(WeaknessIcon.STAB), defenceTile(WeaknessIcon.SLASH), defenceTile(WeaknessIcon.CRUSH));
        WikiText element = elementalDefence();
        statBand(view, "Magic defence", SpriteID.SKILL_MAGIC,
            defenceTile(WeaknessIcon.MAGIC),
            statTile("Elemental", "Elemental weakness", elementalSprite(element.text), element));

        WikiText light = data.statText("light ranged defence", "ranged defence (light)", "light");
        WikiText standard = data.statText("standard ranged defence", "ranged defence (standard)", "standard");
        WikiText heavy = data.statText("heavy ranged defence", "ranged defence (heavy)", "heavy");
        WikiText generic = data.statText("ranged defence", "ranged defense");
        if (light.text.equals(NpcData.UNKNOWN_STAT) && standard.text.equals(NpcData.UNKNOWN_STAT) && heavy.text.equals(NpcData.UNKNOWN_STAT) && !generic.text.equals(NpcData.UNKNOWN_STAT))
        {
            statBand(view, "Ranged defence", SpriteID.SKILL_RANGED,
                statTile("Ranged", "Ranged defence", SpriteID.SKILL_RANGED, generic));
        }
        else
        {
            statBand(view, "Ranged defence", SpriteID.SKILL_RANGED,
                statTile("Light", "Light ranged defence", SpriteID.COMBAT_STYLE_CHINCHOMPA_SHORT_FUSE, light),
                statTile("Standard", "Standard ranged defence", SpriteID.COMBAT_STYLE_BOW_ACCURATE, standard),
                statTile("Heavy", "Heavy ranged defence", SpriteID.COMBAT_STYLE_CROSSBOW_ACCURATE, heavy));
        }

        JPanel immunities = column();
        immunities.add(detail("Poison", data.statText("poison", "poison immunity", "poison resistance")));
        immunities.add(detail("Venom", data.statText("venom", "venom immunity", "venom resistance")));
        immunities.add(detail("Cannons", data.statText("cannons", "cannon", "cannon immunity")));
        immunities.add(detail("Thralls", data.statText("thralls", "thrall", "thrall immunity")));
        add(view, statSection("Immunities", SpriteID.SKILL_DEFENCE, immunities));

        WikiText otherWeakness = data.statText("weakness", "weaknesses");
        if (otherWeakness.text.equals(NpcData.UNKNOWN_STAT) && weakness().equals("Demonbane"))
        {
            otherWeakness = new WikiText("Demonbane");
        }
        if (!otherWeakness.text.equals(NpcData.UNKNOWN_STAT) && !element.text.equals(otherWeakness.text))
        {
            add(view, detail("Weakness", otherWeakness));
        }
    }

    private JPanel defenceTile(WeaknessIcon icon)
    {
        return statTile(icon.label, icon.label + " defence", icon.sprite, data.statText(icon.defenceFields));
    }

    private WikiText elementalDefence()
    {
        WikiText percent = data.statText("elemental weakness percent");
        WikiText type = data.statText("elemental weakness type");
        if (percent.text.equals("0%") || type.text.equalsIgnoreCase("No elemental weakness"))
        {
            return new WikiText("None");
        }
        if (!type.text.equals(NpcData.UNKNOWN_STAT) && !percent.text.equals(NpcData.UNKNOWN_STAT))
        {
            return combinedElementalDefence(type, percent);
        }
        WikiText note = data.statText("elemental defence note", "elemental weakness", "elemental weaknesses");
        return note.text.equalsIgnoreCase("No elemental weakness") ? note.withText("None") : note.text.equals(NpcData.UNKNOWN_STAT) ? percent : note;
    }

    private static WikiText combinedElementalDefence(WikiText type, WikiText percent)
    {
        List<Reference> references = new ArrayList<>(type.references);
        references.addAll(percent.references);
        return new WikiText(type.text.replaceFirst("(?i)\\s+weakness$", "") + " " + percent.text, references);
    }

    private static int elementalSprite(String value)
    {
        for (WeaknessIcon icon : List.of(WeaknessIcon.AIR, WeaknessIcon.WATER, WeaknessIcon.EARTH, WeaknessIcon.FIRE))
        {
            if (icon.words.matcher(value).find())
            {
                return icon.sprite;
            }
        }
        return SpriteID.SKILL_MAGIC;
    }

    private void statBand(JPanel view, String title, int sprite, JPanel... tiles)
    {
        int columns = tiles.length == 6 && compact && fontSize > 14 ? 3 : tiles.length;
        JPanel grid = new JPanel(new GridLayout(0, columns, 1, 1));
        grid.setBackground(LINE);
        for (JPanel tile : tiles)
        {
            grid.add(tile);
        }
        add(view, statSection(title, sprite, grid));
    }

    private JPanel statSection(String title, int sprite, JPanel body)
    {
        JPanel section = new JPanel(new BorderLayout());
        section.setBorder(BorderFactory.createLineBorder(LINE));
        JLabel heading = label(title, GOLD, true);
        heading.setHorizontalAlignment(SwingConstants.CENTER);
        heading.setOpaque(true);
        heading.setBackground(STAT_HEADER);
        heading.setPreferredSize(new Dimension(0, Math.max(22, heading.getPreferredSize().height + 4)));
        if (config.showStatIcons())
        {
            applySprite(heading, sprite, 15);
        }
        section.add(heading, BorderLayout.NORTH);
        section.add(body, BorderLayout.CENTER);
        return section;
    }

    private JPanel statTile(String caption, String name, int sprite, WikiText value)
    {
        JPanel tile = new JPanel(new BorderLayout());
        tile.setBackground(ROW);
        tile.setBorder(BorderFactory.createEmptyBorder(3, 1, 3, 1));
        tile.getAccessibleContext().setAccessibleName(name);
        tile.setToolTipText(data.tooltip(null, value));
        if (config.showStatIcons())
        {
            JLabel icon = label("", TEXT, false);
            icon.setHorizontalAlignment(SwingConstants.CENTER);
            icon.setPreferredSize(new Dimension(0, 20));
            applySprite(icon, sprite, 19);
            tile.add(icon, BorderLayout.NORTH);
        }
        JLabel captionLabel = label(caption, MUTED, false);
        captionLabel.setFont(font(false, -2));
        captionLabel.setHorizontalAlignment(SwingConstants.CENTER);
        JLabel number = label(value.text, value.text.equals(NpcData.UNKNOWN_STAT) ? MUTED : TEXT, true);
        number.setHorizontalAlignment(SwingConstants.CENTER);
        tile.add(captionLabel, BorderLayout.CENTER);
        tile.add(number, BorderLayout.SOUTH);
        return tile;
    }

    private JPanel detail(String name, WikiText value)
    {
        JPanel line = new JPanel(new BorderLayout(8, 0));
        line.setBackground(ROW);
        line.setToolTipText(data.tooltip(null, value));
        line.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
        JLabel key = label(name, GOLD, false);
        Dimension keySize = key.getPreferredSize();
        key.setPreferredSize(new Dimension(Math.max(104, keySize.width), keySize.height));
        line.add(key, BorderLayout.WEST);
        line.add(paragraph(value.text), BorderLayout.CENTER);
        return line;
    }

    private void more(JPanel view)
    {
        JPanel details = column();
        details.add(detail(lootChest ? "Object ID" : "NPC ID", new WikiText(Integer.toString(npcId))));
        if (!lootChest)
        {
            WikiText variant = data.statText("wiki variant");
            if (variant != WikiText.UNKNOWN)
            {
                details.add(detail("Wiki variant", variant));
            }
            details.add(detail("Hitpoints", data.statText("hitpoints", "health")));
        }
        add(view, statSection(lootChest ? "Object details" : "Monster details",
            SpriteID.TAB_QUESTS_BROWN_CHARACTER_SUMMARY, details));

        WikiText slayerLevel = data.statText("slayer level", "required slayer level");
        WikiText slayerXp = data.statText("slayer xp");
        if (!lootChest && (slayerLevel != WikiText.UNKNOWN || slayerXp != WikiText.UNKNOWN))
        {
            statBand(view, "Slayer", SpriteID.SKILL_SLAYER,
                statTile("Level", "Slayer level", SpriteID.SKILL_SLAYER, slayerLevel),
                statTile("XP", "Slayer XP", SpriteID.TAB_STATS, slayerXp));
        }

        JPanel examine = new JPanel(new BorderLayout());
        examine.setBackground(ROW);
        examine.setBorder(BorderFactory.createEmptyBorder(5, 7, 5, 7));
        WikiText description = data.statText("examine");
        JTextArea text = paragraph(description.text);
        text.setFont(font(false, 0).deriveFont(Font.ITALIC));
        text.setForeground(MUTED);
        sizeWrappedText(text, compact ? 220 : 290);
        text.setToolTipText(data.tooltip(null, description));
        examine.add(text, BorderLayout.CENTER);
        add(view, statSection("Examine", SpriteID.TAB_FRIENDS_CHAT, examine));

        JButton wikiLink = button("Open OSRS Wiki", this::openWiki);
        wikiLink.setForeground(GOLD);
        add(view, wikiLink);
    }

    private String weakness()
    {
        String percent = data.stat("elemental weakness percent");
        if (percent.contains("%"))
        {
            String type = data.stat("elemental weakness type");
            return type.equals(NpcData.UNKNOWN_STAT) ? percent : type.replaceFirst("(?i)\\s+weakness$", "") + " " + percent;
        }
        String result = data.stat("elemental weakness", "elemental weaknesses", "weakness", "weaknesses");
        if (result.equals(NpcData.UNKNOWN_STAT) && (data.stat("attribute").equalsIgnoreCase("Demon")
            || npcName.equalsIgnoreCase("Abyssal demon")
            || npcName.equalsIgnoreCase("Greater abyssal demon")))
        {
            return "Demonbane";
        }
        return result.equals(NpcData.UNKNOWN_STAT) ? percent : result;
    }

    private WikiText attackStyleText()
    {
        WikiText value = data.statText("attack styles", "attack style", "attack type");
        String style = value.text;
        switch (style.toLowerCase(Locale.ROOT))
        {
            case "stab": return value.withText("Melee (stab)");
            case "slash": return value.withText("Melee (slash)");
            case "crush": return value.withText("Melee (crush)");
            default: return value;
        }
    }

    private JPanel weaknessMetric()
    {
        Map<Integer, String> icons = new LinkedHashMap<>();
        String explicit = weakness();
        for (WeaknessIcon icon : WeaknessIcon.values())
        {
            if (icon.words.matcher(explicit).find())
            {
                icons.put(icon.sprite, explicit);
            }
        }
        Map<WeaknessIcon, Integer> bonuses = new LinkedHashMap<>();
        for (WeaknessIcon icon : WeaknessIcon.values())
        {
            Integer bonus = null;
            for (String field : icon.defenceFields)
            {
                String value = data.stat(field).replace('−', '-');
                if (value.matches("[+-]?\\d{1,5}"))
                {
                    int parsed = Integer.parseInt(value);
                    bonus = bonus == null ? parsed : Math.min(bonus, parsed);
                }
            }
            if (bonus != null)
            {
                bonuses.put(icon, bonus);
            }
        }
        int lowest = bonuses.values().stream().mapToInt(Integer::intValue).min().orElse(0);
        if (bonuses.values().stream().anyMatch(bonus -> bonus > lowest))
        {
            bonuses.forEach((icon, bonus) ->
            {
                if (bonus == lowest)
                {
                    icons.putIfAbsent(icon.sprite, icon.label + " (lowest listed defence bonus: " + bonus + ")");
                }
            });
        }
        return iconMetric("WEAKNESS", icons);
    }

    private JPanel iconMetric(String title, Map<Integer, String> icons)
    {
        if (icons.isEmpty())
        {
            return overviewCard(title, label(NpcData.UNKNOWN_STAT, MUTED, false));
        }
        if (!config.showStatIcons())
        {
            JPanel names = column();
            names.setOpaque(false);
            for (String description : new java.util.LinkedHashSet<>(icons.values()))
            {
                String[] parts = description.split(" \\(lowest listed defence bonus:", 2);
                JTextArea name = overviewText(parts[0]);
                if (parts.length > 1)
                {
                    name.setToolTipText(description);
                }
                names.add(name);
            }
            return overviewCard(title, names);
        }
        JPanel rows = new JPanel(new GridLayout(0, 1, 0, 2));
        rows.setOpaque(false);
        int iconsPerRow = compact ? 3 : 5;
        JPanel row = null;
        for (Map.Entry<Integer, String> icon : icons.entrySet())
        {
            if (row == null || row.getComponentCount() == iconsPerRow)
            {
                row = new JPanel(new FlowLayout(FlowLayout.CENTER, 2, 0));
                row.setOpaque(false);
                rows.add(row);
            }
            JLabel imageLabel = label("", TEXT, false);
            imageLabel.setHorizontalAlignment(SwingConstants.CENTER);
            imageLabel.setPreferredSize(new Dimension(OVERVIEW_ICON_SIZE, OVERVIEW_ICON_SIZE));
            imageLabel.setToolTipText(icon.getValue());
            imageLabel.getAccessibleContext().setAccessibleName(icon.getValue());
            applySprite(imageLabel, icon.getKey(), OVERVIEW_ICON_SIZE);
            row.add(imageLabel);
        }
        return overviewCard(title, rows);
    }

    private void applySprite(JLabel label, int id, int size)
    {
        if (spriteManager != null)
        {
            spriteManager.getSpriteAsync(id, 0, image -> SwingUtilities.invokeLater(() ->
            {
                if (image != null)
                {
                    double scale = Math.min((double) size / image.getWidth(), (double) size / image.getHeight());
                    label.setIcon(new ImageIcon(image.getScaledInstance(
                        Math.max(1, (int) Math.round(image.getWidth() * scale)),
                        Math.max(1, (int) Math.round(image.getHeight() * scale)), java.awt.Image.SCALE_SMOOTH)));
                    assetsChanged.run();
                }
            }));
        }
    }

    private enum WeaknessIcon
    {
        STAB("Stab", SpriteID.COMBAT_STYLE_SWORD_STAB, "stab", "stab defence", "stab defense", "defence stab", "stab"),
        SLASH("Slash", SpriteID.COMBAT_STYLE_SWORD_SLASH, "slash", "slash defence", "slash defense", "defence slash", "slash"),
        CRUSH("Crush", SpriteID.COMBAT_STYLE_MACE_PUMMEL, "crush", "crush defence", "crush defense", "defence crush", "crush"),
        MAGIC("Magic", SpriteID.SKILL_MAGIC, "magic", "magic defence", "magic defense", "defence magic"),
        RANGED("Ranged", SpriteID.SKILL_RANGED, "ranged?|missiles|arrow",
            "ranged defence", "ranged defense", "light ranged defence", "ranged defence (light)", "light",
            "standard ranged defence", "ranged defence (standard)", "standard",
            "heavy ranged defence", "ranged defence (heavy)", "heavy"),
        AIR("Air", SpriteID.SPELL_WIND_STRIKE, "air|wind"),
        WATER("Water", SpriteID.SPELL_WATER_STRIKE, "water"),
        EARTH("Earth", SpriteID.SPELL_EARTH_STRIKE, "earth"),
        FIRE("Fire", SpriteID.SPELL_FIRE_STRIKE, "fire"),
        DEMONBANE("Demonbane", SpriteID.SPELL_DARK_DEMONBANE, "demonbane");

        final String label;
        final int sprite;
        final Pattern words;
        final String[] defenceFields;

        WeaknessIcon(String label, int sprite, String words, String... defenceFields)
        {
            this.label = label;
            this.sprite = sprite;
            this.words = Pattern.compile("\\b(?:" + words + ")\\b", Pattern.CASE_INSENSITIVE);
            this.defenceFields = defenceFields;
        }
    }

    private JPanel dropRow(NpcData.Drop drop, boolean showQuantity, boolean showRate)
    {
        String rate = showRate ? wholeDropRate(drop.rate) : "";
        Color rateColor = config.colorDropRates() ? dropRateColor(drop.rate) : TEXT;
        String quantity = showQuantity ? drop.quantity : "";
        return row(drop.displayName(), quantity, rate, rateColor, false, drop);
    }

    static Color dropRateColor(String rate)
    {
        String value = rate.stripLeading();
        if (value.matches("(?i)always(?:\\b.*)?"))
        {
            return COMMON_RATE;
        }
        Matcher fraction = RATE_FRACTION.matcher(value);
        Matcher percent = RATE_PERCENT.matcher(value);
        double oneIn;
        if (fraction.find())
        {
            oneIn = readRateNumber(fraction.group(2)) / readRateNumber(fraction.group(1));
        }
        else if (!value.startsWith("<") && percent.find())
        {
            oneIn = 100.0 / readRateNumber(percent.group(1));
        }
        else
        {
            return TEXT;
        }
        if (!Double.isFinite(oneIn) || oneIn < 1)
        {
            return TEXT;
        }
        if (oneIn >= 2_000)
        {
            return GOLD_RATE;
        }
        if (oneIn >= 528)
        {
            return RARE_RATE;
        }
        if (oneIn <= 8)
        {
            return COMMON_RATE;
        }
        double position = Math.log(oneIn / 8.0) / Math.log(528.0 / 8.0);
        return position < 0.5
            ? mix(COMMON_RATE, MID_RATE, position * 2)
            : mix(MID_RATE, RARE_RATE, (position - 0.5) * 2);
    }

    private static double readRateNumber(String number)
    {
        return Double.parseDouble(number.replace(",", ""));
    }

    private static Color mix(Color from, Color to, double amount)
    {
        return new Color(
            (int) Math.round(from.getRed() + (to.getRed() - from.getRed()) * amount),
            (int) Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * amount),
            (int) Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * amount));
    }

    static String wholeDropRate(String rate)
    {
        Matcher decimals = RATE_DECIMAL.matcher(rate);
        StringBuilder result = new StringBuilder();
        boolean rounded = false;
        while (decimals.find())
        {
            BigDecimal exact = new BigDecimal(decimals.group(1).replace(",", ""));
            boolean percent = decimals.group(2) != null;
            if (percent && exact.signum() > 0 && exact.compareTo(BigDecimal.ONE) < 0)
            {
                decimals.appendReplacement(result, "<1%");
                continue;
            }
            BigDecimal whole = exact.setScale(0, RoundingMode.HALF_UP);
            rounded |= exact.compareTo(whole) != 0;
            String formatted = String.format(Locale.ROOT, "%,d", whole.toBigIntegerExact());
            decimals.appendReplacement(result, formatted + (percent ? "%" : ""));
        }
        decimals.appendTail(result);
        return rounded && !rate.stripLeading().startsWith("~") && !rate.stripLeading().startsWith("≈")
            ? "≈" + result : result.toString();
    }

    private JPanel row(String item, String quantity, String rate, Color rateColor, boolean header, NpcData.Drop drop)
    {
        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.setBackground(ROW);
        row.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
        if (drop != null && config.showItemIcons())
        {
            row.add(new ItemIcon(drop), BorderLayout.WEST);
        }
        JLabel itemLabel = label(item, TEXT, header);
        if (drop != null)
        {
            itemLabel.setToolTipText(data.tooltip(null, drop.itemText));
        }
        if (compact)
        {
            itemLabel.setFont(font(header, -1));
        }
        JPanel itemCell = new JPanel(new BorderLayout(3, 0));
        itemCell.setOpaque(false);
        itemCell.add(itemLabel, BorderLayout.CENTER);
        boolean wilderness = drop != null && config.showWildernessBadge() && drop.isWilderness();
        String membership = drop != null && config.showMembersBadge() ? drop.membershipLabel() : "";
        if (wilderness || !membership.isEmpty())
        {
            JPanel badges = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 2, 0));
            badges.setOpaque(false);
            if (!membership.isEmpty())
            {
                badges.add(dropBadge("★", GOLD_RATE, membership));
            }
            if (wilderness)
            {
                JLabel skull = dropBadge("", TEXT, "Wilderness drop");
                applySprite(skull, SpriteID.PLAYER_KILLER_SKULL, 13);
                badges.add(skull);
            }
            itemCell.add(badges, BorderLayout.EAST);
        }
        row.add(itemCell, BorderLayout.CENTER);
        if (!quantity.isEmpty() || !rate.isEmpty())
        {
            JPanel numbers = new JPanel(new BorderLayout(6, 0));
            numbers.setOpaque(false);
            if (!quantity.isEmpty())
            {
                JLabel amount = label(quantity, MUTED, header);
                if (drop != null)
                {
                    amount.setToolTipText(data.tooltip(null, drop.quantityText));
                }
                sizeColumn(amount, compact ? 25 : 76);
                numbers.add(amount, BorderLayout.WEST);
            }
            if (!rate.isEmpty())
            {
                JLabel odds = label(rate, rateColor, header);
                odds.setHorizontalAlignment(SwingConstants.RIGHT);
                if (drop != null)
                {
                    odds.setToolTipText(data.tooltip(null, drop.rateText));
                }
                if (!quantity.isEmpty())
                {
                    sizeColumn(odds, compact ? 56 : 96);
                }
                numbers.add(odds, BorderLayout.EAST);
            }
            row.add(numbers, BorderLayout.EAST);
        }
        return row;
    }

    private void sizeColumn(JLabel label, int baseWidth)
    {
        label.setPreferredSize(new Dimension(Math.round(baseWidth * fontSize / 12f),
            Math.max(19, label.getPreferredSize().height)));
    }

    private JLabel dropBadge(String mark, Color color, String description)
    {
        JLabel badge = label(mark, color, false);
        Dimension size = badge.getPreferredSize();
        badge.setPreferredSize(new Dimension(Math.max(13, size.width), Math.max(17, size.height)));
        badge.setHorizontalAlignment(SwingConstants.CENTER);
        badge.setToolTipText(description);
        badge.getAccessibleContext().setAccessibleName(description);
        return badge;
    }

    private JPanel metric(String title, WikiText value)
    {
        boolean maxHit = title.equals("MAX HIT");
        JComponent content;
        if (maxHit && value.text.length() < 5)
        {
            JLabel number = label(value.text, TEXT, true);
            number.setHorizontalAlignment(SwingConstants.CENTER);
            number.setFont(font(true, 4));
            content = number;
        }
        else
        {
            content = overviewText(maxHit ? value.text.replace(" · ", "\n") : value.text);
        }
        content.setToolTipText(data.tooltip(null, value));
        return overviewCard(title, content);
    }

    private JTextArea overviewText(String value)
    {
        JTextArea text = paragraph(value);
        sizeWrappedText(text, compact && fontSize <= 14 ? 68 : 88);
        return text;
    }

    private static void sizeWrappedText(JTextArea text, int width)
    {
        text.setColumns(0);
        Insets insets = text.getInsets();
        int lineHeight = text.getFontMetrics(text.getFont()).getHeight();
        text.setSize(width, insets.top + lineHeight + insets.bottom);
    }

    private JPanel overviewCard(String title, JComponent content)
    {
        JPanel card = new JPanel(new BorderLayout(0, 2));
        card.setBackground(ROW);
        card.setBorder(BorderFactory.createEmptyBorder(3, 4, 3, 4));
        JLabel heading = label(title, GOLD, true);
        heading.setFont(font(true, -1));
        heading.setHorizontalAlignment(SwingConstants.CENTER);
        card.add(heading, BorderLayout.NORTH);

        JPanel body = new JPanel(new GridBagLayout());
        body.setOpaque(false);
        GridBagConstraints position = new GridBagConstraints();
        position.weightx = 1;
        position.fill = GridBagConstraints.HORIZONTAL;
        body.add(content, position);
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private static JPanel column()
    {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(BG);
        return panel;
    }

    private static final class PopupScrollBar extends BasicScrollBarUI
    {
        private static final Color TRACK = new Color(31, 26, 21);
        private static final Color THUMB = new Color(148, 112, 62);
        private static final Color THUMB_EDGE = new Color(180, 143, 83);

        Rectangle thumbBounds()
        {
            return getThumbBounds();
        }

        @Override
        protected void configureScrollBarColors()
        {
            scrollBarWidth = 12;
        }

        @Override
        protected Dimension getMinimumThumbSize()
        {
            return new Dimension(8, 24);
        }

        @Override
        protected JButton createDecreaseButton(int orientation)
        {
            return hiddenArrow();
        }

        @Override
        protected JButton createIncreaseButton(int orientation)
        {
            return hiddenArrow();
        }

        private static JButton hiddenArrow()
        {
            JButton button = new JButton();
            button.setFocusable(false);
            button.setVisible(false);
            button.setPreferredSize(new Dimension());
            return button;
        }

        @Override
        protected void paintTrack(Graphics graphics, javax.swing.JComponent component, Rectangle bounds)
        {
            graphics.setColor(BG);
            graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            graphics.setColor(TRACK);
            graphics.fillRect(bounds.x + 3, bounds.y, bounds.width - 3, bounds.height);
            graphics.setColor(LINE);
            graphics.drawLine(bounds.x + 3, bounds.y, bounds.x + 3, bounds.y + bounds.height - 1);
        }

        @Override
        protected void paintThumb(Graphics graphics, javax.swing.JComponent component, Rectangle bounds)
        {
            if (bounds.isEmpty() || !scrollbar.isEnabled())
            {
                return;
            }
            int x = bounds.x + 5;
            int width = bounds.width - 6;
            graphics.setColor(isDragging ? GOLD : isThumbRollover() ? THUMB_EDGE : THUMB);
            graphics.fillRect(x, bounds.y, width, bounds.height);
            graphics.setColor(isDragging || isThumbRollover() ? TEXT : THUMB_EDGE);
            graphics.drawLine(x, bounds.y, x + width - 1, bounds.y);
        }
    }

    private static final class ScrollColumn extends JPanel implements Scrollable
    {
        ScrollColumn()
        {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBackground(BG);
        }

        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 22; }
        @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction)
        {
            return Math.max(22, visible.height - 22);
        }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    private static void add(JPanel view, javax.swing.JComponent component)
    {
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, component.getPreferredSize().height));
        view.add(component);
        view.add(Box.createVerticalStrut(3));
    }

    private Font font(boolean bold, int offset)
    {
        return FONT.deriveFont(bold ? Font.BOLD : Font.PLAIN, (float) fontSize + offset);
    }

    private JLabel label(String value, Color color, boolean bold)
    {
        JLabel result = new JLabel(plain(value));
        result.putClientProperty("html.disable", true);
        result.setForeground(color);
        result.setFont(font(bold, 0));
        return result;
    }

    private JTextArea paragraph(String value)
    {
        JTextArea text = new JTextArea();
        // Text insertion must not scroll the enclosing tab to the caret.
        DefaultCaret caret = new DefaultCaret();
        caret.setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
        text.setCaret(caret);
        text.setText(value);
        text.setEditable(false);
        text.setFocusable(false);
        text.setOpaque(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setForeground(TEXT);
        text.setFont(font(false, 0));
        text.setColumns(22);
        text.setSize(text.getPreferredSize().width, 1);
        return text;
    }

    private static String plain(String value)
    {
        return value.startsWith("<") ? " " + value : value;
    }

    private JButton button(String title, Runnable action)
    {
        JButton button = new JButton(title);
        button.setFont(font(true, 0));
        button.setBackground(ROW);
        button.setForeground(TEXT);
        button.setFocusable(false);
        button.setBorder(buttonBorder(5));
        button.addActionListener(event -> action.run());
        return button;
    }

    private static Border buttonBorder(int padding)
    {
        return BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE),
            BorderFactory.createEmptyBorder(4, padding, 4, padding));
    }

    private final class NpcImageView extends JButton
    {
        private BufferedImage image;

        private NpcImageView()
        {
            setContentAreaFilled(false);
            setFocusable(false);
            setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            setToolTipText(BACK_TO_DETAILS);
            getAccessibleContext().setAccessibleName(BACK_TO_DETAILS);
            addActionListener(event -> showNpcImage(false));
        }

        @Override
        protected void paintComponent(Graphics graphics)
        {
            super.paintComponent(graphics);
            Insets insets = getInsets();
            int width = getWidth() - insets.left - insets.right;
            int height = getHeight() - insets.top - insets.bottom;
            if (image == null || width <= 0 || height <= 0)
            {
                return;
            }
            double scale = Math.min((double) width / image.getWidth(), (double) height / image.getHeight());
            int scaledWidth = Math.max(1, (int) Math.round(image.getWidth() * scale));
            int scaledHeight = Math.max(1, (int) Math.round(image.getHeight() * scale));
            Graphics2D imageGraphics = (Graphics2D) graphics.create();
            try
            {
                imageGraphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                imageGraphics.drawImage(image, insets.left + (width - scaledWidth) / 2,
                    insets.top + (height - scaledHeight) / 2, scaledWidth, scaledHeight, this);
            }
            finally
            {
                imageGraphics.dispose();
            }
        }
    }

    private final class ItemIcon extends javax.swing.JComponent
    {
        private final String item;
        private final String path;
        private final String key;
        private final int iconSize;

        ItemIcon(NpcData.Drop drop)
        {
            item = NpcData.itemKey(drop.item).replaceFirst("\\s+\\(noted\\)$", "");
            path = drop.iconPath == null ? "" : drop.iconPath;
            key = path.isBlank() ? item : path;
            iconSize = Math.max(NpcExamineConfig.MIN_ITEM_ICON_SIZE, Math.min(NpcExamineConfig.MAX_ITEM_ICON_SIZE,
                config.itemIconSize()));
            setPreferredSize(new Dimension(iconSize + 3, iconSize + 1));
        }

        @Override
        protected void paintComponent(Graphics graphics)
        {
            IconState icon = icons.get(key);
            if (icon == null || (icon.failed && System.nanoTime() - icon.failedAt >= ICON_RETRY_DELAY))
            {
                IconState pending = new IconState();
                icons.put(key, pending);
                if (icons.size() > 256)
                {
                    icons.remove(icons.keySet().iterator().next());
                }
                if (wiki != null && !path.isBlank() && !path.startsWith("data:"))
                {
                    wiki.fetchIcon(path, image -> SwingUtilities.invokeLater(() ->
                    {
                        if (image == null)
                        {
                            loadClientSprite(pending);
                        }
                        else
                        {
                            showIcon(pending, image);
                        }
                    }));
                }
                else
                {
                    loadClientSprite(pending);
                }
                icon = pending;
            }
            if (icon.image != null)
            {
                double scale = Math.min((double) iconSize / icon.image.getWidth(), (double) (iconSize - 1) / icon.image.getHeight());
                int width = Math.max(1, (int) Math.round(icon.image.getWidth() * scale));
                int height = Math.max(1, (int) Math.round(icon.image.getHeight() * scale));
                graphics.drawImage(icon.image, (getWidth() - width) / 2, (getHeight() - height) / 2, width, height, this);
            }
            else if (!icon.failed)
            {
                graphics.setColor(LINE);
                graphics.fillOval((getWidth() - 7) / 2, (getHeight() - 7) / 2, 7, 7);
            }
        }

        private void loadClientSprite(IconState pending)
        {
            if (itemManager != null && !item.isBlank())
            {
                int id = itemManager.search(item).stream()
                    .filter(match -> NpcData.itemKey(match.getName()).equals(item))
                    .mapToInt(ItemPrice::getId).min().orElse(-1);
                AsyncBufferedImage image = id == -1 ? null : itemManager.getImage(id);
                if (image != null)
                {
                    image.onLoaded(() -> SwingUtilities.invokeLater(() -> showIcon(pending, image)));
                    return;
                }
            }
            pending.failed = true;
            pending.failedAt = System.nanoTime();
            SwingUtilities.invokeLater(() -> refreshIcon(pending));
        }

        private void showIcon(IconState pending, BufferedImage image)
        {
            pending.image = image;
            refreshIcon(pending);
        }

        private void refreshIcon(IconState pending)
        {
            if (icons.get(key) == pending && config.showItemIcons())
            {
                NpcPopup.this.repaint();
                assetsChanged.run();
            }
        }
    }

    private static final class IconState
    {
        BufferedImage image;
        boolean failed;
        long failedAt;
    }
}
