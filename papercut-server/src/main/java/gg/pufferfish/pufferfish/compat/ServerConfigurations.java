package gg.pufferfish.pufferfish.compat;

import co.aikar.timings.TimingsManager;
import com.google.common.io.Files;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class ServerConfigurations {

    public static final String[] configurationFiles = new String[]{
            "server.properties",
            "bukkit.yml",
            "spigot.yml",
            "pufferfish.yml"
    };

    private static final Pattern SENSITIVE_KEY = Pattern.compile(
            "(?i)(?:^|[._-])(?:password|passwd|secret|token|dsn|apikey|api-key|api_key|"
                    + "accesstoken|access-token|access_token|authorization|credentials?|private-key|private_key)(?:$|[._-])");

    public ServerConfigurations() {
    }

    public static Map<String, String> getCleanCopies() throws IOException {
        Map<String, String> files = new HashMap<>(configurationFiles.length);
        for (String file : configurationFiles) {
            if (new File(file).isFile()) {
                files.put(file, getCleanCopy(file));
            }
        }
        return files;
    }

    public static String getCleanCopy(String configName) throws IOException {
        File file = new File(configName);
        if (!file.isFile()) {
            throw new IOException("Configuration file does not exist: " + configName);
        }
        List<String> hiddenConfigs = TimingsManager.hiddenConfigs == null
                ? List.of() : TimingsManager.hiddenConfigs;

        return switch (Files.getFileExtension(configName).toLowerCase(Locale.ROOT)) {
            case "properties" -> cleanProperties(file, hiddenConfigs);
            case "yml" -> cleanYaml(file, hiddenConfigs);
            default -> throw new IllegalArgumentException("Bad file type " + configName);
        };
    }

    private static String cleanProperties(File file, List<String> hiddenConfigs) throws IOException {
        Properties properties = new Properties();
        try (FileInputStream inputStream = new FileInputStream(file)) {
            properties.load(inputStream);
        }
        for (String key : new ArrayList<>(properties.stringPropertyNames())) {
            if (shouldRemove(key, hiddenConfigs)) {
                properties.remove(key);
            }
        }
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        properties.store(outputStream, "");
        return Arrays.stream(outputStream.toString(StandardCharsets.UTF_8).split("\\R"))
                .filter(line -> !line.startsWith("#"))
                .collect(Collectors.joining("\n"));
    }

    private static String cleanYaml(File file, List<String> hiddenConfigs) throws IOException {
        YamlConfiguration configuration = new YamlConfiguration();
        try {
            configuration.load(file);
        } catch (InvalidConfigurationException e) {
            throw new IOException(e);
        }
        configuration.options().header(null);
        List<String> keys = new ArrayList<>(configuration.getKeys(true));
        keys.sort((left, right) -> Integer.compare(right.length(), left.length()));
        for (String key : keys) {
            if (shouldRemove(key, hiddenConfigs)) {
                configuration.set(key, null);
            }
        }
        return configuration.saveToString();
    }

    private static boolean shouldRemove(String key, List<String> hiddenConfigs) {
        for (String hidden : hiddenConfigs) {
            if (hidden != null && (key.equals(hidden) || key.startsWith(hidden + "."))) {
                return true;
            }
        }
        return isSensitiveKey(key);
    }

    /** Visible for focused tests and for callers building their own exporters. */
    public static boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String normalized = key.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
        return SENSITIVE_KEY.matcher(normalized).find();
    }
}
