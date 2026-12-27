package gr1mly4memes.papercut.commands.subcommands;

import gr1mly4memes.papercut.commands.GlobalConfigManager;
import gr1mly4memes.papercut.commands.PapercutSubcommand;
import org.bukkit.util.StringUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ConfigCommand implements PapercutSubcommand {

    @Override
    public boolean execute(CommandSender sender, String subCommand, String[] args) {
        if (args.length < 1) {
            sender.sendMessage(Component.text("Papercut Config", NamedTextColor.GRAY));
            return true;
        }

        GlobalConfigManager.VerifiedConfig verifiedConfig = GlobalConfigManager.getVerifiedConfig(args[0]);
        if (verifiedConfig == null) {
            sender.sendMessage(Component.join(JoinConfiguration.noSeparators(),
                    Component.text("Config ", NamedTextColor.GRAY),
                    Component.text(args[0], NamedTextColor.RED),
                    Component.text(" is Not Found.", NamedTextColor.GRAY)
            ));
            return true;
        }

        if (args.length > 1) {
            try {
                verifiedConfig.set(args[1]);
                sender.sendMessage(Component.join(JoinConfiguration.noSeparators(),
                        Component.text("Config ", NamedTextColor.GRAY),
                        Component.text(args[0], NamedTextColor.AQUA),
                        Component.text(" changed to ", NamedTextColor.GRAY),
                        Component.text(verifiedConfig.getString(), NamedTextColor.AQUA)
                ));
            } catch (IllegalArgumentException exception) {
                sender.sendMessage(Component.join(JoinConfiguration.noSeparators(),
                        Component.text("Config ", NamedTextColor.GRAY),
                        Component.text(args[0], NamedTextColor.RED),
                        Component.text(" modify error by ", NamedTextColor.GRAY),
                        Component.text(exception.getMessage(), NamedTextColor.RED)
                ));
            }
        } else {
            sender.sendMessage(Component.join(JoinConfiguration.noSeparators(),
                    Component.text("Config ", NamedTextColor.GRAY),
                    Component.text(args[0], NamedTextColor.AQUA),
                    Component.text(" value is ", NamedTextColor.GRAY),
                    Component.text(verifiedConfig.getString(), NamedTextColor.AQUA)
            ));
        }

        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String subCommand, String[] args) {
        switch (args.length) {
            case 1 -> {
                List<String> list = new ArrayList<>(GlobalConfigManager.getVerifiedConfigPaths());
                return StringUtil.copyPartialMatches(args[args.length - 1], list, new ArrayList<>());
            }

            case 2 -> {
                GlobalConfigManager.VerifiedConfig verifiedConfig = GlobalConfigManager.getVerifiedConfig(args[0]);
                if (verifiedConfig != null) {
                    if (verifiedConfig.config().lock()) {
                        return Collections.singletonList("<LOCKED CONFIG>");
                    }
                    return StringUtil.copyPartialMatches(args[args.length - 1], verifiedConfig.verify().valueSuggest(), new ArrayList<>());
                } else {
                    return Collections.singletonList("<ERROR CONFIG>");
                }
            }
        }

        return Collections.emptyList();
    }
}
