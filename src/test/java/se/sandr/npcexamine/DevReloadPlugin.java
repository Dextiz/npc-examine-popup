package se.sandr.npcexamine;

import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginInstantiationException;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.util.ReflectUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@PluginDescriptor(name = "NPC Examine Dev Reload", developerPlugin = true, hidden = true)
public final class DevReloadPlugin extends Plugin
{
    static final String PLUGIN_CLASS = "se.sandr.npcexamine.NpcExaminePlugin";
    private static final Logger log = LoggerFactory.getLogger(DevReloadPlugin.class);
    private static final long RETRY_DELAY = TimeUnit.SECONDS.toNanos(3);
    private static final long MAX_RETRY_DELAY = TimeUnit.SECONDS.toNanos(30);

    private PluginAccess plugins;
    private ScheduledExecutorService watcher;
    private Loaded current;

    @Inject
    void setPluginManager(PluginManager manager)
    {
        plugins = new PluginAccess(manager);
    }

    @Override
    protected void startUp()
    {
        Path publishedJar = Path.of(System.getProperty("npc.reload.jar")).toAbsolutePath();
        ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(task ->
        {
            Thread thread = new Thread(task, "npc-examine-dev-reload");
            thread.setDaemon(true);
            return thread;
        });
        watcher = executor;
        executor.scheduleWithFixedDelay(new JarWatcher(publishedJar, executor), 0, 1, TimeUnit.SECONDS);
    }

    @Override
    protected void shutDown() throws PluginInstantiationException
    {
        watcher.shutdownNow();
        watcher = null;
        if (current != null)
        {
            try
            {
                plugins.stop(current.plugin);
            }
            finally
            {
                plugins.remove(current.plugin);
                current.jar.close();
                current = null;
            }
        }
    }

    private final class JarWatcher implements Runnable
    {
        private final Path publishedJar;
        private final ScheduledExecutorService executor;
        private byte[] applied;
        private byte[] rejected;
        private long retryAfter;
        private long retryDelay;
        private boolean readFailed;

        private JarWatcher(Path publishedJar, ScheduledExecutorService executor)
        {
            this.publishedJar = publishedJar;
            this.executor = executor;
        }

        @Override
        public void run()
        {
            try
            {
                byte[] bytes = Files.readAllBytes(publishedJar);
                readFailed = false;
                if (Arrays.equals(bytes, applied))
                {
                    rejected = null;
                    return;
                }
                boolean retry = Arrays.equals(bytes, rejected);
                if (retry && System.nanoTime() - retryAfter < 0)
                {
                    return;
                }
                boolean[] loaded = { false };
                SwingUtilities.invokeAndWait(() ->
                {
                    if (watcher == executor)
                    {
                        loaded[0] = reload(publishedJar.getParent(), bytes, retry);
                    }
                });
                if (loaded[0])
                {
                    applied = bytes;
                    rejected = null;
                }
                else
                {
                    rejected = bytes;
                    retryDelay = retry ? Math.min(MAX_RETRY_DELAY, retryDelay * 2) : RETRY_DELAY;
                    retryAfter = System.nanoTime() + retryDelay;
                }
            }
            catch (InterruptedException stopped)
            {
                Thread.currentThread().interrupt();
            }
            catch (IOException failure)
            {
                if (!readFailed)
                {
                    log.warn("Could not read the NPC Examine dev JAR. The watcher will retry.", failure);
                    readFailed = true;
                }
            }
            catch (Exception failure)
            {
                log.warn("NPC Examine reload check failed.", failure);
            }
        }
    }

    private boolean reload(Path directory, byte[] bytes, boolean retry)
    {
        Loaded previous = current;
        boolean enabled = previous == null || plugins.isEnabled(previous.plugin);
        boolean wasRunning = previous != null && plugins.isActive(previous.plugin);
        JarSnapshot candidate = null;
        Plugin candidatePlugin = null;
        boolean previousRemoved = false;
        try
        {
            candidate = new JarSnapshot(bytes, directory, getClass().getClassLoader());
            candidatePlugin = plugins.load(candidate.pluginClass());
            if (wasRunning)
            {
                plugins.stop(previous.plugin);
            }
            if (previous != null)
            {
                // RuneLite treats two instances with the same plugin name as conflicting.
                plugins.remove(previous.plugin);
                previousRemoved = true;
            }
            if (enabled)
            {
                if (!plugins.isEnabled(candidatePlugin))
                {
                    plugins.enable(candidatePlugin);
                }
                if (!plugins.start(candidatePlugin))
                {
                    throw new IllegalStateException("RuneLite declined to start NPC Examine Popup.");
                }
            }
        }
        catch (Exception | LinkageError failure)
        {
            if (candidatePlugin != null)
            {
                if (plugins.isActive(candidatePlugin))
                {
                    try
                    {
                        plugins.stop(candidatePlugin);
                    }
                    catch (Exception | LinkageError stopFailure)
                    {
                        failure.addSuppressed(stopFailure);
                    }
                }
                plugins.remove(candidatePlugin);
            }
            if (candidate != null)
            {
                candidate.close();
            }
            if (previousRemoved)
            {
                plugins.add(previous.plugin);
            }
            if (wasRunning && !plugins.isActive(previous.plugin))
            {
                try
                {
                    if (!plugins.isEnabled(previous.plugin))
                    {
                        plugins.enable(previous.plugin);
                    }
                    if (!plugins.start(previous.plugin))
                    {
                        throw new IllegalStateException("RuneLite declined to restore the previous plugin.");
                    }
                }
                catch (Exception | LinkageError restartFailure)
                {
                    failure.addSuppressed(restartFailure);
                }
            }
            if (!retry || (wasRunning && !plugins.isActive(previous.plugin)))
            {
                log.warn("NPC Examine reload failed. The watcher will retry.", failure);
            }
            return false;
        }

        current = new Loaded(candidatePlugin, candidate);
        if (previous != null)
        {
            previous.jar.close();
        }
        log.info("NPC Examine Popup {} in RuneLite ({}).", previous == null ? "loaded" : "reloaded",
            enabled ? "enabled" : "disabled");
        return true;
    }

    static class PluginAccess
    {
        final PluginManager manager;

        PluginAccess(PluginManager manager)
        {
            this.manager = manager;
        }

        Plugin load(Class<? extends Plugin> type) throws PluginInstantiationException
        {
            List<Plugin> loaded = manager.loadPlugins(List.of(type), null);
            if (loaded.size() != 1)
            {
                throw new IllegalStateException("RuneLite did not load exactly one NPC Examine plugin.");
            }
            return loaded.get(0);
        }

        void add(Plugin plugin)
        {
            manager.add(plugin);
        }

        void remove(Plugin plugin)
        {
            manager.remove(plugin);
        }

        boolean start(Plugin plugin) throws PluginInstantiationException
        {
            return manager.startPlugin(plugin);
        }

        void stop(Plugin plugin) throws PluginInstantiationException
        {
            manager.stopPlugin(plugin);
        }

        boolean isActive(Plugin plugin)
        {
            return manager.isPluginActive(plugin);
        }

        boolean isEnabled(Plugin plugin)
        {
            return manager.isPluginEnabled(plugin);
        }

        void enable(Plugin plugin)
        {
            manager.setPluginEnabled(plugin, true);
        }
    }

    private static final class Loaded
    {
        final Plugin plugin;
        final JarSnapshot jar;

        Loaded(Plugin plugin, JarSnapshot jar)
        {
            this.plugin = plugin;
            this.jar = jar;
        }
    }

    static final class JarSnapshot implements AutoCloseable
    {
        private final Path path;
        private final URLClassLoader loader;

        JarSnapshot(byte[] bytes, Path directory, ClassLoader parent) throws IOException
        {
            path = Files.createTempFile(directory, "npc-dev-", ".jar");
            DevPluginClassLoader candidate = null;
            try
            {
                Files.write(path, bytes);
                candidate = new DevPluginClassLoader(path.toUri().toURL(), parent);
                ReflectUtil.installLookupHelper(candidate);
                loader = candidate;
            }
            catch (IOException | RuntimeException | LinkageError failure)
            {
                try
                {
                    if (candidate != null)
                    {
                        candidate.close();
                    }
                    Files.deleteIfExists(path);
                }
                catch (IOException cleanupFailure)
                {
                    failure.addSuppressed(cleanupFailure);
                    path.toFile().deleteOnExit();
                }
                throw failure;
            }
        }

        Class<? extends Plugin> pluginClass() throws ClassNotFoundException
        {
            return loader.loadClass(PLUGIN_CLASS).asSubclass(Plugin.class);
        }

        @Override
        public void close()
        {
            try
            {
                loader.close();
                Files.deleteIfExists(path);
            }
            catch (IOException failure)
            {
                path.toFile().deleteOnExit();
            }
        }
    }

    private static final class DevPluginClassLoader extends URLClassLoader
        implements ReflectUtil.PrivateLookupableClassLoader
    {
        private MethodHandles.Lookup lookup;

        private DevPluginClassLoader(URL jar, ClassLoader parent)
        {
            super(new URL[] { jar }, parent);
        }

        @Override
        public Class<?> defineClass0(String name, byte[] bytes, int offset, int length)
        {
            return defineClass(name, bytes, offset, length);
        }

        @Override
        public MethodHandles.Lookup getLookup()
        {
            return lookup;
        }

        @Override
        public void setLookup(MethodHandles.Lookup lookup)
        {
            this.lookup = lookup;
        }
    }
}
