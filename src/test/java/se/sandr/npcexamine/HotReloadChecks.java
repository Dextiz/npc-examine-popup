package se.sandr.npcexamine;

import com.google.common.collect.Multimap;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipFile;
import javax.swing.SwingUtilities;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginInstantiationException;
import net.runelite.client.plugins.PluginManager;

public final class HotReloadChecks
{
    public static void main(String[] args) throws Exception
    {
        Path published = Path.of(args[0]);
        Path scratch = Files.createTempDirectory(published.getParent(), "reload-check-");
        try (AutoCloseable cleanup = () -> Files.delete(scratch))
        {
            ClassLoader parent = HotReloadChecks.class.getClassLoader();
            if (parent.getResource(DevReloadPlugin.PLUGIN_CLASS.replace('.', '/') + ".class") != null)
            {
                throw new AssertionError("The launch parent must exclude the main plugin classes.");
            }
            byte[] jar = Files.readAllBytes(published);
            try (DevReloadPlugin.JarSnapshot first = new DevReloadPlugin.JarSnapshot(jar, scratch, parent);
                DevReloadPlugin.JarSnapshot second = new DevReloadPlugin.JarSnapshot(jar, scratch, parent))
            {
                Class<? extends Plugin> before = first.pluginClass();
                Class<? extends Plugin> after = second.pluginClass();
                if (before == after || before.getClassLoader() == after.getClassLoader())
                {
                    throw new AssertionError("Reload must resolve the plugin in a fresh classloader.");
                }
                verifyEventRegistration(before.getDeclaredConstructor().newInstance());
                verifyEventRegistration(after.getDeclaredConstructor().newInstance());
            }
            verifyWatcher(published, scratch);
        }
        System.out.println("Hot reload passed for fresh event handlers, rollback, retry and the enabled setting.");
    }

    private static void verifyEventRegistration(Plugin plugin) throws ReflectiveOperationException
    {
        EventBus bus = new EventBus();
        bus.register(plugin);
        Field field = EventBus.class.getDeclaredField("subscribers");
        field.setAccessible(true);
        Multimap<?, ?> subscribers = (Multimap<?, ?>) field.get(bus);
        if (subscribers.isEmpty() || subscribers.values().stream()
            .map(EventBus.Subscriber.class::cast).anyMatch(subscriber -> subscriber.getLambda() == null))
        {
            throw new AssertionError("RuneLite could not register event handlers from the dev classloader.");
        }
        bus.unregister(plugin);
    }

    private static void verifyWatcher(Path published, Path scratch) throws Exception
    {
        Path watched = scratch.resolve("watched.jar");
        Files.copy(published, watched);
        TestPluginAccess manager = new TestPluginAccess();
        DevReloadPlugin watcher = new DevReloadPlugin();
        Field managerField = DevReloadPlugin.class.getDeclaredField("plugins");
        managerField.setAccessible(true);
        managerField.set(watcher, manager);
        String oldValue = System.getProperty("npc.reload.jar");
        System.setProperty("npc.reload.jar", watched.toString());
        SwingUtilities.invokeAndWait(watcher::startUp);
        try
        {
            await(() -> manager.active() != null, "The first build starts");
            Plugin[] original = { null };
            SwingUtilities.invokeAndWait(() ->
            {
                original[0] = manager.active();
                manager.rejectNextStart();
            });
            republish(published, watched, "second build");
            await(() -> !manager.hasPendingStartFailure() && manager.active() == original[0]
                && manager.getPlugins().size() == 1,
                "A failed replacement leaves one active instance");
            await(() -> manager.active() != null && manager.active() != original[0]
                && manager.isEnabled(manager.active()) && manager.getPlugins().size() == 1,
                "The watcher retries the same JAR and enables the replacement without a same-name conflict");

            Plugin[] previous = { null };
            SwingUtilities.invokeAndWait(() ->
            {
                previous[0] = manager.active();
                manager.stop(previous[0]);
                manager.enabled = false;
            });
            republish(published, watched, "third build");
            await(() -> manager.getPlugins().size() == 1 && !manager.getPlugins().contains(previous[0])
                && manager.active() == null && !manager.isEnabled(manager.getPlugins().iterator().next()),
                "A plugin disabled by the user stays disabled on subsequent reloads");
        }
        finally
        {
            SwingUtilities.invokeAndWait(() ->
            {
                try
                {
                    watcher.shutDown();
                }
                catch (Exception failure)
                {
                    throw new AssertionError("Could not stop the dev watcher", failure);
                }
            });
            if (oldValue == null)
            {
                System.clearProperty("npc.reload.jar");
            }
            else
            {
                System.setProperty("npc.reload.jar", oldValue);
            }
            Files.delete(watched);
        }
    }

    private static void republish(Path published, Path watched, String revision) throws Exception
    {
        Path staged = Files.createTempFile(watched.getParent(), "checked-", ".tmp");
        try
        {
            try (ZipFile source = new ZipFile(published.toFile());
                JarOutputStream target = new JarOutputStream(Files.newOutputStream(staged)))
            {
                target.setComment(revision);
                for (var entry : java.util.Collections.list(source.entries()))
                {
                    target.putNextEntry(new JarEntry(entry.getName()));
                    try (InputStream input = source.getInputStream(entry))
                    {
                        input.transferTo(target);
                    }
                    target.closeEntry();
                }
            }
            Files.move(staged, watched, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        finally
        {
            Files.deleteIfExists(staged);
        }
    }

    private static void await(BooleanSupplier condition, String reason) throws Exception
    {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        boolean[] ready = { false };
        do
        {
            SwingUtilities.invokeAndWait(() -> ready[0] = condition.getAsBoolean());
            if (ready[0])
            {
                return;
            }
            Thread.sleep(25);
        }
        while (System.nanoTime() - deadline < 0);
        throw new AssertionError(reason);
    }

    private static final class TestPluginAccess extends DevReloadPlugin.PluginAccess
    {
        private boolean enabled;
        private Plugin active;
        private boolean rejectNextStart;

        private TestPluginAccess() throws ReflectiveOperationException
        {
            super(testManager());
        }

        private static PluginManager testManager() throws ReflectiveOperationException
        {
            Constructor<?> constructor = PluginManager.class.getDeclaredConstructors()[0];
            constructor.setAccessible(true);
            return (PluginManager) constructor.newInstance(true, false, null, null, null, null, null);
        }

        private void rejectNextStart()
        {
            rejectNextStart = true;
        }

        private boolean hasPendingStartFailure()
        {
            return rejectNextStart;
        }

        private Plugin active()
        {
            return active;
        }

        private Collection<Plugin> getPlugins()
        {
            return manager.getPlugins();
        }

        @Override
        Plugin load(Class<? extends Plugin> type) throws PluginInstantiationException
        {
            try
            {
                Plugin plugin = type.getDeclaredConstructor().newInstance();
                add(plugin);
                return plugin;
            }
            catch (ReflectiveOperationException failure)
            {
                throw new PluginInstantiationException(failure);
            }
        }

        @Override
        boolean start(Plugin plugin) throws PluginInstantiationException
        {
            if (rejectNextStart)
            {
                rejectNextStart = false;
                throw new PluginInstantiationException("Simulated temporary start failure");
            }
            // RuneLite disables same-name conflicts through the shared enabled setting.
            if (!manager.conflictsForPlugin(plugin).isEmpty())
            {
                enabled = false;
            }
            if (!enabled)
            {
                return false;
            }
            active = plugin;
            return true;
        }

        @Override
        void stop(Plugin plugin)
        {
            if (active == plugin)
            {
                active = null;
            }
        }

        @Override
        boolean isActive(Plugin plugin)
        {
            return active == plugin;
        }

        @Override
        boolean isEnabled(Plugin plugin)
        {
            return enabled;
        }

        @Override
        void enable(Plugin plugin)
        {
            enabled = true;
        }
    }
}
