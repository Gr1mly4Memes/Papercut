package gg.pufferfish.pufferfish.sentry;

import com.google.gson.Gson;
import org.apache.logging.log4j.ThreadContext;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

public class SentryContext {
    private static final Gson GSON = new Gson();
    private static final String PLUGIN_NAME = "pufferfishsentry_pluginname";
    private static final String PLUGIN_VERSION = "pufferfishsentry_pluginversion";
    private static final String PLAYER_NAME = "pufferfishsentry_playername";
    private static final String PLAYER_ID = "pufferfishsentry_playerid";
    private static final String EVENT_DATA = "pufferfishsentry_eventdata";

    /* Event objects can contain players, inventories and plugin instances. */
    private static final Set<String> SAFE_EVENT_FIELDS = Set.of(
            "reason", "eventName", "type", "action", "cancelled", "cancelable",
            "priority", "slot", "hand", "playerName", "uuid"
    );
    private static final int MAX_SERIALIZED_FIELDS = 32;
    private static final int MAX_VALUE_LENGTH = 512;

    public SentryContext() {
    }

    public static void setPluginContext(@Nullable Plugin plugin) {
        if (plugin == null) {
            removePluginContext();
            return;
        }
        ThreadContext.put(PLUGIN_NAME, plugin.getName());
        ThreadContext.put(PLUGIN_VERSION, plugin.getDescription().getVersion());
    }

    public static void removePluginContext() {
        ThreadContext.remove(PLUGIN_NAME);
        ThreadContext.remove(PLUGIN_VERSION);
    }

    public static void setSenderContext(@Nullable CommandSender sender) {
        if (sender == null) {
            removeSenderContext();
            return;
        }
        ThreadContext.put(PLAYER_NAME, sender.getName());
        if (sender instanceof Player player) {
            ThreadContext.put(PLAYER_ID, player.getUniqueId().toString());
        } else {
            ThreadContext.remove(PLAYER_ID);
        }
    }

    public static void removeSenderContext() {
        ThreadContext.remove(PLAYER_NAME);
        ThreadContext.remove(PLAYER_ID);
    }

    public static void setEventContext(Event event, RegisteredListener registration) {
        removeEventContext();
        if (registration != null) {
            setPluginContext(registration.getPlugin());
        }
        if (event == null) {
            return;
        }

        try {
            Player player = findPlayer(event);
            if (player != null) {
                setSenderContext(player);
            }
            ThreadContext.put(EVENT_DATA, GSON.toJson(serializeFields(event)));
        } catch (Exception ignored) {
            // Telemetry must never break event dispatch.
            ThreadContext.put(EVENT_DATA, GSON.toJson(Map.of("_class", event.getClass().getName())));
        }
    }

    private static @Nullable Player findPlayer(Event event) {
        if (event instanceof PlayerEvent playerEvent) {
            return playerEvent.getPlayer();
        }
        Class<?> type = event.getClass();
        while (type != null && type != Object.class) {
            for (Field field : type.getDeclaredFields()) {
                if (!Player.class.isAssignableFrom(field.getType()) || Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                if (field.trySetAccessible()) {
                    try {
                        if (field.get(event) instanceof Player player) {
                            return player;
                        }
                    } catch (IllegalAccessException | RuntimeException ignored) {
                        // Try the next field; telemetry is best-effort.
                    }
                }
            }
            type = type.getSuperclass();
        }
        return null;
    }

    public static void removeEventContext() {
        removePluginContext();
        removeSenderContext();
        ThreadContext.remove(EVENT_DATA);
    }

    private static Map<String, String> serializeFields(Object object) {
        Map<String, String> fields = new TreeMap<>();
        fields.put("_class", object.getClass().getName());
        for (Field field : object.getClass().getDeclaredFields()) {
            if (fields.size() >= MAX_SERIALIZED_FIELDS || Modifier.isStatic(field.getModifiers())
                    || field.isSynthetic() || !SAFE_EVENT_FIELDS.contains(field.getName())
                    || !field.trySetAccessible()) {
                continue;
            }
            try {
                String serialized = scalarValue(field.get(object));
                if (serialized != null) {
                    fields.put(field.getName(), serialized);
                }
            } catch (Exception ignored) {
                // A single inaccessible field must not suppress the other fields.
            }
        }
        return fields;
    }

    private static @Nullable String scalarValue(@Nullable Object value) {
        if (value == null) {
            return "<null>";
        }
        if (!(value instanceof String || value instanceof Number || value instanceof Boolean
                || value instanceof Enum<?> || value instanceof UUID)) {
            return null;
        }
        String string = value.toString();
        return string.length() <= MAX_VALUE_LENGTH ? string : string.substring(0, MAX_VALUE_LENGTH);
    }

    public static class State {
        private Plugin plugin;
        private Command command;
        private String commandLine;
        private Event event;
        private RegisteredListener registeredListener;

        public Plugin getPlugin() {
            return plugin;
        }

        public void setPlugin(Plugin plugin) {
            this.plugin = plugin;
        }

        public Command getCommand() {
            return command;
        }

        public void setCommand(Command command) {
            this.command = command;
        }

        public String getCommandLine() {
            return commandLine;
        }

        public void setCommandLine(String commandLine) {
            this.commandLine = commandLine;
        }

        public Event getEvent() {
            return event;
        }

        public void setEvent(Event event) {
            this.event = event;
        }

        public RegisteredListener getRegisteredListener() {
            return registeredListener;
        }

        public void setRegisteredListener(RegisteredListener registeredListener) {
            this.registeredListener = registeredListener;
        }

        /** Releases references when a caller keeps a reusable state object. */
        public void clear() {
            this.plugin = null;
            this.command = null;
            this.commandLine = null;
            this.event = null;
            this.registeredListener = null;
        }
    }
}
