package gr1mly4memes.papercut.commands;

import gr1mly4memes.papercut.PapercutConfig;
import gr1mly4memes.papercut.PapercutLogger;
import gr1mly4memes.papercut.config.ConfigConvert;
import gr1mly4memes.papercut.config.ConfigVerify;
import gr1mly4memes.papercut.config.GlobalConfig;
import gr1mly4memes.papercut.config.RemovedConfig;
import org.bukkit.Bukkit;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public class GlobalConfigManager {

    private static boolean firstLoad = true;
    private static final Map<String, VerifiedConfig> verifiedConfigs = new ConcurrentHashMap<>();

    public GlobalConfigManager() {
    }

    public static synchronized void init() {
        verifiedConfigs.clear();

        Class<PapercutConfig> clazz = PapercutConfig.class;
        for (Field field : clazz.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            field.setAccessible(true);

            RemovedConfig removedConfig = field.getAnnotation(RemovedConfig.class);
            if (removedConfig != null) {
                RemovedVerifiedConfig.build(removedConfig, field).run();
            }

            GlobalConfig globalConfig = field.getAnnotation(GlobalConfig.class);
            if (globalConfig == null) {
                continue;
            }

            try {
                VerifiedConfig verifiedConfig = VerifiedConfig.build(globalConfig, field);
                String path = verifiedConfig.path;
                String key = path.substring("settings.".length());

                if (globalConfig.lock() && !firstLoad) {
                    Object current = field.get(null);
                    PapercutConfig.config.addDefault(path, storedValue(current));
                    if (!PapercutConfig.config.contains(path)) {
                        PapercutConfig.config.set(path, storedValue(current));
                    }
                    verifiedConfigs.put(key, verifiedConfig);
                    continue;
                }

                Object defaultValue = field.get(null);
                if (defaultValue == null) {
                    throw new IllegalStateException("No default value for " + path);
                }
                Object storedDefault = storedValue(defaultValue);
                PapercutConfig.config.addDefault(path, storedDefault);

                try {
                    Object savedValue = PapercutConfig.config.get(path);
                    if (savedValue == null) {
                        savedValue = defaultValue;
                    }
                    Object converted = verifiedConfig.verify.convert(String.valueOf(savedValue));
                    String checkInfo = verifiedConfig.verify.check(null, converted);
                    if (checkInfo != null) {
                        throw new IllegalArgumentException(checkInfo);
                    }
                    field.set(null, converted);
                } catch (Exception e) {
                    // Keep the last valid runtime value and repair the file value.
                    Object fallback = field.get(null);
                    PapercutConfig.config.set(path, storedValue(fallback));
                    PapercutLogger.LOGGER.warning("Invalid Papercut config '" + path + "': "
                            + e.getMessage() + "; using " + storedValue(fallback));
                }

                verifiedConfigs.put(key, verifiedConfig);
            } catch (Exception e) {
                Bukkit.getLogger().log(Level.SEVERE, "Failure to load Papercut config", e);
            }
        }

        verifiedConfigs.forEach((path, verifiedConfig) -> {
            try {
                verifiedConfig.verify.runAfterLoader(verifiedConfig.get());
            } catch (Exception e) {
                Bukkit.getLogger().log(Level.SEVERE, "Failure to apply Papercut config '" + path + "'", e);
            }
        });

        firstLoad = false;
        PapercutConfig.save();
    }

    public static VerifiedConfig getVerifiedConfig(String path) {
        return verifiedConfigs.get(path);
    }

    public static Set<String> getVerifiedConfigPaths() {
        return Set.copyOf(verifiedConfigs.keySet());
    }

    private static Object storedValue(Object value) {
        return value instanceof Enum<?> enumValue ? enumValue.name() : value;
    }

    public record RemovedVerifiedConfig(RemovedConfig config, ConfigConvert<Object> convert, Field field,
                                        String path) {

        public void run() {
            if (config.transform() && PapercutConfig.config.contains(path)) {
                if (convert == null) {
                    PapercutLogger.LOGGER.warning("No converter for removed config " + path);
                } else {
                    try {
                        Object value = convert.convert(String.valueOf(PapercutConfig.config.get(path)));
                        field.set(null, value);
                    } catch (Exception e) {
                        PapercutLogger.LOGGER.log(Level.WARNING, "Unable to migrate removed config " + path, e);
                    }
                }
            }
            PapercutConfig.config.set(path, null);
        }

        @SuppressWarnings("unchecked")
        public static RemovedVerifiedConfig build(RemovedConfig config, Field field) {
            String path = configPath(config.category(), config.name());
            ConfigConvert<Object> converter = null;
            try {
                Constructor<? extends ConfigConvert<?>> constructor = config.convert().getDeclaredConstructor();
                constructor.setAccessible(true);
                converter = (ConfigConvert<Object>) constructor.newInstance();
            } catch (Exception e) {
                PapercutLogger.LOGGER.log(Level.SEVERE, "Unable to create converter for " + path, e);
            }
            return new RemovedVerifiedConfig(config, converter, field, path);
        }
    }

    public record VerifiedConfig(GlobalConfig config, ConfigVerify<Object> verify, Field field, String path) {

        public synchronized void set(String realValue) throws IllegalArgumentException {
            if (config.lock()) {
                throw new IllegalArgumentException("locked");
            }

            final Object value;
            try {
                value = verify.convert(realValue);
            } catch (Exception e) {
                throw new IllegalArgumentException("value parse error: " + e.getMessage(), e);
            }

            String checkInfo = verify.check(this.get(), value);
            if (checkInfo != null) {
                throw new IllegalArgumentException(checkInfo);
            }

            try {
                field.set(null, value);
                PapercutConfig.config.set(path, storedValue(value));
                PapercutConfig.applyLinearSettings();
                PapercutConfig.save();
            } catch (IllegalAccessException e) {
                throw new IllegalArgumentException("Unable to set " + path, e);
            }
        }

        public String getString() {
            return String.valueOf(this.get());
        }

        public Object get() {
            try {
                return field.get(null);
            } catch (IllegalAccessException e) {
                PapercutLogger.LOGGER.log(Level.SEVERE, "Failure to get " + path + " value", e);
                return "<VALUE ERROR>";
            }
        }

        @SuppressWarnings("unchecked")
        public static VerifiedConfig build(GlobalConfig config, Field field) {
            String path = configPath(config.category(), config.name());
            try {
                Constructor<? extends ConfigVerify<?>> constructor = config.verify().getDeclaredConstructor();
                constructor.setAccessible(true);
                ConfigVerify<Object> verifier = (ConfigVerify<Object>) constructor.newInstance();
                return new VerifiedConfig(config, verifier, field, path);
            } catch (Exception e) {
                throw new IllegalArgumentException("Unable to create verifier for " + path, e);
            }
        }
    }

    private static String configPath(String[] category, String name) {
        StringBuilder path = new StringBuilder("settings.");
        for (String part : category) {
            path.append(part).append('.');
        }
        return path.append(name).toString();
    }
}
