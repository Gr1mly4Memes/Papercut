package gr1mly4memes.papercut;

import gr1mly4memes.papercut.commands.GlobalConfigManager;
import gr1mly4memes.papercut.commands.PapercutCommand;
import gr1mly4memes.papercut.config.ConfigVerify;
import gr1mly4memes.papercut.config.GlobalConfig;
import gr1mly4memes.papercut.region.EnumRegionFileExtension;
import gr1mly4memes.papercut.region.PapercutRegionFile;
import net.minecraft.server.MinecraftServer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;

public final class PapercutConfig {
    public static final List<String> CONFIG_HEADER = List.of(
            "This is the main configuration file for Papercut.",
            "",
            "Created by Gr1mly4Memes"
    );
    public static final int CURRENT_CONFIG_VERSION = 2;

    private static File configFile;
    public static YamlConfiguration config;
    private static int configVersion;
    public static volatile boolean createWorldSections = true;

    public static synchronized void init(final File file) {
        YamlConfiguration loadedConfig = new YamlConfiguration();
        loadedConfig.options().setHeader(CONFIG_HEADER);
        loadedConfig.options().copyDefaults(true);

        if (!file.exists()) {
            try {
                File parent = file.getAbsoluteFile().getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
                    throw new IOException("Could not create config directory " + parent);
                }
                if (!file.createNewFile()) {
                    throw new IOException("Can't create file");
                }
            } catch (final Exception ex) {
                Bukkit.getLogger().log(Level.SEVERE, "Failure to create papercut config", ex);
                throw new IllegalStateException("Could not create papercut config", ex);
            }
        } else {
            try {
                loadedConfig.load(file);
            } catch (final Exception ex) {
                Bukkit.getLogger().log(Level.SEVERE, "Failure to load papercut config", ex);
                throw new IllegalStateException("Could not load papercut config", ex);
            }
        }

        // Do not replace a working configuration until the new file has loaded successfully.
        PapercutConfig.configFile = file;
        config = loadedConfig;
        PapercutConfig.configVersion = PapercutConfig.config.getInt("config-version", CURRENT_CONFIG_VERSION);
        PapercutConfig.config.set("config-version", CURRENT_CONFIG_VERSION);

        GlobalConfigManager.init();
        applyLinearSettings();
        registerCommand("papercut", new PapercutCommand("papercut"));
    }

    public static synchronized void save() {
        if (config == null || configFile == null) {
            return;
        }
        try {
            config.save(configFile);
        } catch (final Exception ex) {
            Bukkit.getLogger().log(Level.SEVERE, "Unable to save papercut config", ex);
        }
    }

    /** Releases Papercut-owned executors and caches during server shutdown. */
    public static synchronized void shutdown() {
        createWorldSections = false;
        gg.pufferfish.pufferfish.flare.ProfilingManager.shutdown();
        gg.pufferfish.pufferfish.sentry.SentryManager.shutdown();
        gr1mly4memes.papercut.optimizations.CacheDeduplicator.clear();
    }

    public static synchronized void registerCommand(String name, Command command) {
        String normalized = name.toLowerCase(Locale.ROOT);
        var commands = MinecraftServer.getServer().server.getCommandMap().getKnownCommands();
        if (commands.get(normalized) instanceof PapercutCommand) {
            return;
        }
        MinecraftServer.getServer().server.getCommandMap().register(name, "papercut", command);
        MinecraftServer.getServer().server.syncCommands();
    }

    public static synchronized void unregisterCommand(String name) {
        name = name.toLowerCase(Locale.ROOT).trim();
        MinecraftServer.getServer().server.getCommandMap().getKnownCommands().remove(name);
        MinecraftServer.getServer().server.getCommandMap().getKnownCommands().remove("papercut:" + name);
        MinecraftServer.getServer().server.syncCommands();
    }

    // Papercut start - features
    @GlobalConfig(name = "use-compact-bit-storage", category = {"features"})
    public static boolean useCompactBitStorage = false;

    @GlobalConfig(name = "disable-packet-limit", category = {"features"})
    public static boolean disablePacketLimit = false;

    @GlobalConfig(name = "disableMovedWronglyThreshold", category = {"features"})
    public static boolean disableMovedWronglyThreshold = true;
    // Papercut end - features

    // Papercut start - region
    @GlobalConfig(name = "format", category = {"region"}, lock = true, verify = RegionFormatVerify.class)
    public static EnumRegionFileExtension regionFormat = EnumRegionFileExtension.MCA;

    private static class RegionFormatVerify extends ConfigVerify.EnumConfigVerify<EnumRegionFileExtension> {
        @Override
        public EnumRegionFileExtension convert(String value) {
            EnumRegionFileExtension parsed = EnumRegionFileExtension.fromString(value);
            if (parsed == null) {
                throw new IllegalArgumentException("Unknown region format: " + value);
            }
            return parsed;
        }

        @Override
        public String check(EnumRegionFileExtension old, EnumRegionFileExtension value) {
            return value == null ? "Invalid region format" : null;
        }
    }

    @GlobalConfig(name = "compression-level", category = {"region", "linear"}, lock = true, verify = LinearCompressVerify.class)
    public static int linearCompressionLevel = 1;

    private static class LinearCompressVerify extends ConfigVerify.IntConfigVerify {
        @Override
        public String check(Integer old, Integer value) {
            if (value == null || value < 1 || value > 22) {
                return "Linear region compression level must be between 1 and 22";
            }
            return null;
        }
    }

    @GlobalConfig(name = "io-thread-count", category = {"region", "linear"}, lock = true, verify = LinearIoThreadCountVerify.class)
    public static int linearIoThreadCount = 6;

    private static class LinearIoThreadCountVerify extends ConfigVerify.IntConfigVerify {
        @Override
        public String check(Integer old, Integer value) {
            if (value == null || value < 1) {
                return "Linear IO thread count must be at least 1";
            }
            return null;
        }
    }

    @GlobalConfig(name = "io-flush-delay-ms", category = {"region", "linear"}, lock = true, verify = LinearFlushDelayVerify.class)
    public static int linearIoFlushDelayMs = 100;

    private static class LinearFlushDelayVerify extends ConfigVerify.IntConfigVerify {
        @Override
        public String check(Integer old, Integer value) {
            if (value == null || value < 1) {
                return "Linear IO flush delay must be at least 1 ms";
            }
            return null;
        }
    }

    @GlobalConfig(name = "use-virtual-thread", category = {"region", "linear"})
    public static boolean linearUseVirtualThread = true;

    @GlobalConfig(name = "flush-max-threads", category = {"region", "linear"}, lock = true, verify = ConfigVerify.IntConfigVerify.class)
    public static int linearFlushThreads = 1;

    public static int getLinearFlushThreads() {
        if (linearFlushThreads < 0) {
            return Math.max(Runtime.getRuntime().availableProcessors() + linearFlushThreads, 1);
        }
        return Math.max(linearFlushThreads, 1);
    }

    /** Applies validated values only after every configuration field has loaded. */
    public static void applyLinearSettings() {
        if (regionFormat != EnumRegionFileExtension.LINEAR) {
            return;
        }
        PapercutRegionFile.SAVE_DELAY_MS = Math.max(1, linearIoFlushDelayMs);
        PapercutRegionFile.SAVE_THREAD_MAX_COUNT = Math.max(1, linearIoThreadCount);
        PapercutRegionFile.USE_VIRTUAL_THREAD = linearUseVirtualThread;
    }
    // Papercut end - region
}
