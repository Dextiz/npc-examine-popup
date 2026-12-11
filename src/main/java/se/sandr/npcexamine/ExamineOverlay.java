package se.sandr.npcexamine;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JScrollBar;
import javax.swing.SwingUtilities;
import net.runelite.api.MenuAction;
import net.runelite.api.Point;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.input.MouseWheelListener;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

final class ExamineOverlay extends Overlay implements MouseWheelListener
{
    private static final int RESIZE_HANDLE_SIZE = 14;
    private static final int MIN_WIDTH = 270;
    private static final int MIN_HEIGHT = 155;
    private static final int COMPACT_WIDTH = 340;
    private static final Color RESIZE_HANDLE_COLOR = new Color(180, 143, 83);

    private final Supplier<Point> mousePosition;
    private final Supplier<Dimension> canvasSize;
    private final BooleanSupplier menuOpen;
    private final Consumer<String> showTooltip;
    private volatile Frame frame;

    // Mouse events and panel updates are handled on the Swing event dispatch thread.
    private NpcPopup popup;
    private boolean fixed;
    private Dimension fixedSize = NpcPopup.defaultSize(true);
    private Dimension resizableSize = NpcPopup.defaultSize(false);
    private java.awt.Point resizeOffset;
    private Rectangle resizeBounds;
    private JButton pressedButton;
    private boolean capturedPress;
    private boolean consumeClick;
    private int scrollThumbOffset = -1;
    private final MouseAdapter mouseListener = new MouseAdapter()
    {
        @Override
        public MouseEvent mousePressed(MouseEvent event)
        {
            if (SwingUtilities.isLeftMouseButton(event))
            {
                capturePress(event);
            }
            return event;
        }

        @Override
        public MouseEvent mouseDragged(MouseEvent event)
        {
            if (capturedPress)
            {
                event.consume();
                if (popup != null && resizeOffset != null)
                {
                    resizeTo(event);
                }
                else if (popup != null && scrollThumbOffset >= 0)
                {
                    scrollTo(event.getY());
                }
            }
            return event;
        }

        @Override
        public MouseEvent mouseReleased(MouseEvent event)
        {
            if (capturedPress && SwingUtilities.isLeftMouseButton(event))
            {
                event.consume();
                JButton button = pressedButton;
                resetPress();
                if (button != null && button == componentAt(event))
                {
                    button.doClick(0);
                    refresh();
                }
            }
            return event;
        }

        @Override
        public MouseEvent mouseClicked(MouseEvent event)
        {
            if (consumeClick && SwingUtilities.isLeftMouseButton(event))
            {
                consumeClick = false;
                event.consume();
            }
            return event;
        }
    };

    ExamineOverlay(Plugin plugin, Supplier<Point> mousePosition, Supplier<Dimension> canvasSize, BooleanSupplier menuOpen,
        Consumer<String> showTooltip)
    {
        super(plugin);
        this.mousePosition = mousePosition;
        this.canvasSize = canvasSize;
        this.menuOpen = menuOpen;
        this.showTooltip = showTooltip;
        setPosition(OverlayPosition.TOP_LEFT);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
        setMovable(true);
        addMenuEntry(MenuAction.RUNELITE_OVERLAY_CONFIG, "Configure", "NPC Examine Popup");
    }

    MouseAdapter mouseListener()
    {
        return mouseListener;
    }

    void show(NpcPopup popup, boolean fixed)
    {
        if (this.fixed != fixed)
        {
            resizeOffset = null;
            resizeBounds = null;
        }
        this.popup = popup;
        this.fixed = fixed;
        refresh();
    }

    void clear()
    {
        popup = null;
        frame = null;
        pressedButton = null;
        scrollThumbOffset = -1;
        resizeOffset = null;
        resizeBounds = null;
    }

    void refresh()
    {
        if (popup != null)
        {
            refresh(popup.scrollBar().getValue());
        }
    }

    void refresh(int scrollValue)
    {
        if (popup == null)
        {
            return;
        }
        Dimension requested = fixed ? fixedSize : resizableSize;
        Dimension canvas = canvasSize.get();
        Dimension size = new Dimension(Math.min(requested.width, Math.max(1, canvas.width)),
            Math.min(requested.height, Math.max(1, canvas.height)));
        JScrollBar scrollbar = popup.scrollBar();
        popup.setCompact(size.width < COMPACT_WIDTH);
        popup.setSize(size);
        layout(popup);
        scrollbar.setValue(scrollValue);
        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try
        {
            popup.printAll(graphics);
            paintResizeHandle(graphics, size);
            Map<Rectangle, String> tooltips = new LinkedHashMap<>();
            collectTooltips(popup, tooltips);
            frame = new Frame(image, tooltips);
        }
        finally
        {
            graphics.dispose();
        }
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        Frame current = frame;
        if (current == null)
        {
            return null;
        }
        BufferedImage image = current.image;
        graphics.drawImage(image, 0, 0, null);
        return new Dimension(image.getWidth(), image.getHeight());
    }

    @Override
    public MouseWheelEvent mouseWheelMoved(MouseWheelEvent event)
    {
        if (accepts(event))
        {
            event.consume();
            if (popup.isShowingNpcImage())
            {
                return event;
            }
            JScrollBar scroll = popup.scrollBar();
            int direction = Integer.signum(event.getWheelRotation());
            int amount = event.getScrollType() == MouseWheelEvent.WHEEL_BLOCK_SCROLL
                ? event.getWheelRotation() * scroll.getBlockIncrement(direction)
                : event.getUnitsToScroll() * scroll.getUnitIncrement(direction);
            setScrollValue(scroll, scroll.getValue() + amount);
        }
        return event;
    }

    @Override
    public void onMouseOver()
    {
        Frame current = frame;
        Point mouse = mousePosition.get();
        if (current == null || mouse == null || menuOpen.getAsBoolean())
        {
            return;
        }
        Rectangle bounds = getBounds();
        int x = mouse.getX() - bounds.x;
        int y = mouse.getY() - bounds.y;
        for (Map.Entry<Rectangle, String> tooltip : current.tooltips.entrySet())
        {
            if (tooltip.getKey().contains(x, y))
            {
                showTooltip.accept(tooltip.getValue());
                return;
            }
        }
    }

    private boolean accepts(MouseEvent event)
    {
        return popup != null && !menuOpen.getAsBoolean() && !event.isAltDown()
            && getBounds().contains(event.getPoint());
    }

    private void capturePress(MouseEvent event)
    {
        resetPress();
        consumeClick = accepts(event);
        if (!consumeClick)
        {
            return;
        }
        capturedPress = true;
        event.consume();
        Rectangle bounds = getBounds();
        if (event.getX() >= bounds.x + bounds.width - RESIZE_HANDLE_SIZE
            && event.getY() >= bounds.y + bounds.height - RESIZE_HANDLE_SIZE)
        {
            resizeBounds = new Rectangle(bounds);
            resizeOffset = new java.awt.Point(event.getX() - bounds.width, event.getY() - bounds.height);
            return;
        }
        Component component = componentAt(event);
        JScrollBar scroll = popup.scrollBar();
        if (component instanceof JButton)
        {
            pressedButton = (JButton) component;
        }
        else if (component == scroll)
        {
            int y = scrollY(event.getY());
            Rectangle thumb = popup.scrollThumb();
            if (y >= thumb.y && y < thumb.y + thumb.height)
            {
                scrollThumbOffset = y - thumb.y;
            }
            else
            {
                int direction = y < thumb.y ? -1 : 1;
                setScrollValue(scroll, scroll.getValue() + direction * scroll.getBlockIncrement(direction));
            }
        }
    }

    private void resetPress()
    {
        capturedPress = false;
        pressedButton = null;
        scrollThumbOffset = -1;
        resizeOffset = null;
        resizeBounds = null;
    }

    private void resizeTo(MouseEvent event)
    {
        Dimension canvas = canvasSize.get();
        int availableWidth = Math.max(resizeBounds.width, canvas.width - resizeBounds.x);
        int availableHeight = Math.max(resizeBounds.height, canvas.height - resizeBounds.y);
        int width = resizeDimension(event.getX() - resizeOffset.x, MIN_WIDTH, availableWidth);
        int height = resizeDimension(event.getY() - resizeOffset.y, MIN_HEIGHT, availableHeight);
        Dimension size = new Dimension(width, height);
        if (size.equals(fixed ? fixedSize : resizableSize))
        {
            return;
        }
        if (fixed)
        {
            fixedSize = size;
        }
        else
        {
            resizableSize = size;
        }
        refresh();
    }

    private static int resizeDimension(int requested, int minimum, int available)
    {
        return Math.min(Math.max(requested, minimum), available);
    }

    private static void paintResizeHandle(Graphics2D graphics, Dimension size)
    {
        graphics.setColor(RESIZE_HANDLE_COLOR);
        int right = size.width - 4;
        int bottom = size.height - 4;
        for (int line = 2; line <= 8; line += 3)
        {
            graphics.drawLine(right - line, bottom, right, bottom - line);
        }
    }

    private Component componentAt(MouseEvent event)
    {
        if (popup == null)
        {
            return null;
        }
        Rectangle bounds = getBounds();
        return SwingUtilities.getDeepestComponentAt(popup, event.getX() - bounds.x, event.getY() - bounds.y);
    }

    private int scrollY(int canvasY)
    {
        int popupY = canvasY - getBounds().y;
        return SwingUtilities.convertPoint(popup, 0, popupY, popup.scrollBar()).y;
    }

    private void scrollTo(int canvasY)
    {
        JScrollBar scroll = popup.scrollBar();
        int travel = scroll.getHeight() - popup.scrollThumb().height;
        if (travel > 0)
        {
            int offset = scrollY(canvasY) - scrollThumbOffset;
            int range = scroll.getMaximum() - scroll.getVisibleAmount() - scroll.getMinimum();
            setScrollValue(scroll, scroll.getMinimum() + (int) Math.round((double) range * offset / travel));
        }
    }

    private void setScrollValue(JScrollBar scroll, int value)
    {
        int previous = scroll.getValue();
        scroll.setValue(value);
        if (scroll.getValue() != previous)
        {
            refresh();
        }
    }

    private void collectTooltips(Container container, Map<Rectangle, String> tooltips)
    {
        for (Component child : container.getComponents())
        {
            if (child.isVisible() && child instanceof JComponent)
            {
                JComponent component = (JComponent) child;
                collectTooltips(component, tooltips);
                String text = component.getToolTipText();
                if (text != null && !text.isBlank())
                {
                    Rectangle visible = SwingUtilities.convertRectangle(component, component.getVisibleRect(), popup);
                    if (!visible.isEmpty())
                    {
                        tooltips.putIfAbsent(visible, text);
                    }
                }
            }
        }
    }

    private static void layout(Container container)
    {
        container.doLayout();
        for (Component child : container.getComponents())
        {
            if (child.isVisible() && child instanceof Container)
            {
                layout((Container) child);
            }
        }
    }

    private static final class Frame
    {
        private final BufferedImage image;
        private final Map<Rectangle, String> tooltips;

        private Frame(BufferedImage image, Map<Rectangle, String> tooltips)
        {
            this.image = image;
            this.tooltips = tooltips;
        }
    }
}
