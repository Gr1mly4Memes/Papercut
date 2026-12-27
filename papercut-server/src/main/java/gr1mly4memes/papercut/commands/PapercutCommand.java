package gr1mly4memes.papercut.commands;

import gr1mly4memes.papercut.commands.subcommands.ConfigCommand;
import gr1mly4memes.papercut.commands.subcommands.ReloadCommand;
import it.unimi.dsi.fastutil.Pair;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;
import org.bukkit.util.StringUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.format.NamedTextColor.RED;

public final class PapercutCommand extends Command {
    static final String BASE_PERMISSION = "bukkit.command.papercut";
    static final String BASE_PERM = BASE_PERMISSION + ".";

    private static final Map<String, PapercutSubcommand> SUBCOMMANDS = createSubcommands();

    private static Map<String, PapercutSubcommand> createSubcommands() {
        Map<String, PapercutSubcommand> commands = new LinkedHashMap<>();
        commands.put("config", new ConfigCommand());
        commands.put("reload", new ReloadCommand());
        return Collections.unmodifiableMap(commands);
    }

    public PapercutCommand(final String name) {
        super(name);
        this.description = "Papercut related commands";
        this.usageMessage = "/papercut [" + String.join(" | ", SUBCOMMANDS.keySet()) + "]";
        final List<String> permissions = new ArrayList<>();
        permissions.add(BASE_PERMISSION);
        permissions.addAll(SUBCOMMANDS.keySet().stream().map(s -> BASE_PERM + s).toList());
        this.setPermission(String.join(";", permissions));
        final PluginManager pluginManager = Bukkit.getServer().getPluginManager();
        for (final String perm : permissions) {
            if (pluginManager.getPermission(perm) == null) {
                pluginManager.addPermission(new Permission(perm, PermissionDefault.OP));
            }
        }
    }

    private static boolean hasPermission(CommandSender sender, String subcommand) {
        return sender.hasPermission(BASE_PERMISSION) || sender.hasPermission(BASE_PERM + subcommand);
    }

    @NotNull
    @Override
    public List<String> tabComplete(final @NotNull CommandSender sender, final @NotNull String alias,
                                    final String[] args, final @Nullable Location location) {
        if (!testPermissionSilent(sender)) {
            return Collections.emptyList();
        }
        if (args.length <= 1) {
            List<String> allowed = SUBCOMMANDS.keySet().stream()
                    .filter(subcommand -> hasPermission(sender, subcommand))
                    .toList();
            if (args.length == 0) {
                return new ArrayList<>(allowed);
            }
            return StringUtil.copyPartialMatches(args[args.length - 1], allowed, new ArrayList<>());
        }

        final @Nullable Pair<String, PapercutSubcommand> subCommand = resolveCommand(args[0]);
        if (subCommand != null && hasPermission(sender, subCommand.first())) {
            return subCommand.second().tabComplete(sender, subCommand.first(), Arrays.copyOfRange(args, 1, args.length));
        }
        return Collections.emptyList();
    }

    @Override
    public boolean execute(final @NotNull CommandSender sender, final @NotNull String commandLabel,
                           final String[] args) {
        if (!testPermission(sender)) {
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage(text("Usage: " + this.usageMessage, RED));
            return true;
        }
        final Pair<String, PapercutSubcommand> subCommand = resolveCommand(args[0]);
        if (subCommand == null) {
            sender.sendMessage(text("Usage: " + this.usageMessage, RED));
            return true;
        }

        if (!hasPermission(sender, subCommand.first())) {
            sender.sendMessage(Bukkit.permissionMessage());
            return true;
        }
        final String[] choppedArgs = Arrays.copyOfRange(args, 1, args.length);
        return subCommand.second().execute(sender, subCommand.first(), choppedArgs);
    }

    @Nullable
    private static Pair<String, PapercutSubcommand> resolveCommand(String label) {
        String normalized = label.toLowerCase(Locale.ROOT);
        PapercutSubcommand subCommand = SUBCOMMANDS.get(normalized);
        return subCommand == null ? null : Pair.of(normalized, subCommand);
    }
}
