package se.sandr.npcexamine;

import com.google.inject.Provides;
import java.awt.Dimension;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ObjectComposition;
import net.runelite.api.events.CanvasSizeChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.ResizeableChanged;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import okhttp3.Call;
import okhttp3.OkHttpClient;

@PluginDescriptor(
    name = "NPC Examine Popup",
    description = "Shows NPC max hits, attack styles and Wiki drops when you Examine a monster.",
    tags = {"npc", "examine", "drops", "wiki", "max hit"},
    enabledByDefault = false
)
public final class NpcExaminePlugin extends Plugin
{
    private static final long CACHE_MS = Duration.ofHours(1).toMillis();
    private static final Pattern CHEST_NAME = Pattern.compile("\\b(?:chest|coffer)\\b", Pattern.CASE_INSENSITIVE);

    @Inject private Client client;
    @Inject private OkHttpClient http;
    @Inject private ItemManager itemManager;
    @Inject private SpriteManager spriteManager;
    @Inject private OverlayManager overlayManager;
    @Inject private MouseManager mouseManager;
    @Inject private TooltipManager tooltipManager;
    @Inject private NpcExamineConfig config;
    private volatile boolean active;

    // Swing event dispatch thread owns the UI, selected request and caches.
    private WikiClient wiki;
    private NpcPopup popup;
    private final ExamineOverlay overlay = new ExamineOverlay(this, () -> client.getMouseCanvasPosition(),
        () -> new Dimension(client.getCanvasWidth(), client.getCanvasHeight()),
        () -> client.isMenuOpen(), text -> tooltipManager.add(new Tooltip(text)));
    private Call pending;
    private int requestVersion;
    private boolean fixed;
    private boolean showingOverlay;
    private final Map<Integer, CacheEntry> cache = new LinkedHashMap<>(32, 0.75f, true);

    @Provides
    NpcExamineConfig provideConfig(ConfigManager manager)
    {
        return manager.getConfig(NpcExamineConfig.class);
    }

    @Override
    protected void startUp()
    {
        overlayManager.add(overlay);
        mouseManager.registerMouseListener(overlay.mouseListener());
        mouseManager.registerMouseWheelListener(overlay);
        active = true;
    }

    @Override
    protected void shutDown()
    {
        active = false;
        mouseManager.unregisterMouseListener(overlay.mouseListener());
        mouseManager.unregisterMouseWheelListener(overlay);
        overlayManager.remove(overlay);
        close();
        cache.clear();
        popup = null;
        wiki = null;
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged event)
    {
        if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING
            || event.getGameState() == GameState.CONNECTION_LOST)
        {
            SwingUtilities.invokeLater(this::close);
        }
    }

    @Subscribe
    public void onResizeableChanged(ResizeableChanged event)
    {
        boolean fixedMode = !event.isResized();
        SwingUtilities.invokeLater(() ->
        {
            fixed = fixedMode;
            if (popup != null && showingOverlay)
            {
                refreshCard();
            }
        });
    }

    @Subscribe
    public void onCanvasSizeChanged(CanvasSizeChanged event)
    {
        SwingUtilities.invokeLater(overlay::refresh);
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event)
    {
        if (NpcExamineConfig.GROUP.equals(event.getGroup()))
        {
            SwingUtilities.invokeLater(() ->
            {
                if (active && popup != null)
                {
                    int scrollPosition = popup.scrollBar().getValue();
                    popup.setConfig(config);
                    if (showingOverlay)
                    {
                        overlay.refresh(scrollPosition);
                    }
                }
            });
        }
    }

    @Subscribe
    public void onMenuOptionClicked(MenuOptionClicked event)
    {
        if (!active || event.isConsumed())
        {
            return;
        }
        if (event.getMenuAction() == MenuAction.EXAMINE_OBJECT)
        {
            examineObject(event.getId());
            return;
        }
        if (event.getMenuAction() != MenuAction.EXAMINE_NPC)
        {
            return;
        }
        NPC npc = event.getMenuEntry().getNpc();
        if (npc == null || npc.getCombatLevel() <= 0)
        {
            return;
        }
        NPCComposition transformed = npc.getTransformedComposition();
        int id = transformed == null ? npc.getId() : transformed.getId();
        NPCComposition composition = transformed == null ? npc.getComposition() : transformed;
        String[] actions = composition == null ? null : composition.getActions();
        if (actions != null && Arrays.stream(actions).noneMatch("Attack"::equalsIgnoreCase))
        {
            return;
        }
        queueExamine(id, npc.getName(), npc.getCombatLevel());
    }

    private void examineObject(int id)
    {
        ObjectComposition object = client.getObjectDefinition(id);
        if (object == null)
        {
            return;
        }
        ObjectComposition transformed = object.getImpostorIds() == null ? null : object.getImpostor();
        ObjectComposition target = transformed == null ? object : transformed;
        String name = target.getName();
        if (name != null && CHEST_NAME.matcher(name).find())
        {
            queueExamine(target.getId(), name, 0);
        }
    }

    private void queueExamine(int id, String name, int level)
    {
        if (id > 0 && name != null && !name.isBlank())
        {
            boolean fixedMode = !client.isResized();
            SwingUtilities.invokeLater(() -> request(id, name, level, fixedMode));
        }
    }

    private void request(int id, String name, int level, boolean fixedMode)
    {
        if (!active)
        {
            return;
        }
        if (wiki == null)
        {
            wiki = new WikiClient(http);
            popup = new NpcPopup(wiki, itemManager, spriteManager, this::close);
            if (config != null)
            {
                popup.setConfig(config);
            }
            popup.onAssetsChanged(overlay::refresh);
        }
        boolean chest = level == 0;
        if (chest && pending != null && showingOverlay && popup.isLoading())
        {
            hideOverlay();
        }
        cancelPending();
        int current = ++requestVersion;
        fixed = fixedMode;
        int cacheKey = chest ? -id : id;
        CacheEntry found = cache.get(cacheKey);
        if (found != null && found.expiresAt >= System.currentTimeMillis())
        {
            begin(id, name, level);
            popup.display(found.data);
            refreshCard();
            return;
        }
        if (!chest)
        {
            begin(id, name, level);
            refreshCard();
        }
        pending = wiki.fetch(id, name, level, result -> SwingUtilities.invokeLater(() ->
        {
            if (!active || current != requestVersion)
            {
                return;
            }
            pending = null;
            if (chest && (result == null || result.groups.isEmpty()))
            {
                return;
            }
            if (result != null)
            {
                cache.put(cacheKey, new CacheEntry(result));
                if (cache.size() > 128)
                {
                    cache.remove(cache.keySet().iterator().next());
                }
            }
            if (chest)
            {
                begin(id, name, level);
            }
            popup.display(result);
            refreshCard();
        }));
    }

    private void begin(int id, String name, int level)
    {
        popup.begin(id, name, level, () -> request(id, name, level, fixed));
        showingOverlay = true;
    }

    private void refreshCard()
    {
        if (showingOverlay)
        {
            overlay.show(popup, fixed);
        }
    }

    private void close()
    {
        ++requestVersion;
        cancelPending();
        hideOverlay();
    }

    private void hideOverlay()
    {
        showingOverlay = false;
        overlay.clear();
    }

    private void cancelPending()
    {
        if (pending != null)
        {
            pending.cancel();
            pending = null;
        }
    }

    private static final class CacheEntry
    {
        final NpcData data;
        final long expiresAt = System.currentTimeMillis() + CACHE_MS;

        CacheEntry(NpcData data)
        {
            this.data = data;
        }
    }
}
