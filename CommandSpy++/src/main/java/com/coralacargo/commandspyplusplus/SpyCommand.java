package com.coralacargo.commandspyplusplus;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public class SpyCommand implements CommandExecutor, TabCompleter {
    private static final String SPY_PERMISSION = "commandspyplusplus.spy";
    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    private final JavaPlugin plugin;
    private final SpyListener listener;

    public SpyCommand(JavaPlugin plugin, SpyListener listener) {
        this.plugin = plugin;
        this.listener = listener;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("This command can only be used by players.", NamedTextColor.RED));
            return true;
        }

        boolean hasPermission = player.hasPermission(SPY_PERMISSION);
        if (args.length > 0 && (args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("remove"))) {
            if (!hasPermission) {
                sendPermissionError(player);
                return true;
            }
            return manageSpyAccess(player, args);
        }

        if (!hasPermission && !SpyListener.authorizedSpies.contains(player.getUniqueId())) {
            sendPermissionError(player);
            return true;
        }

        if (args.length > 0 && args[0].equalsIgnoreCase("from")) {
            return setSourceDisplay(player, args);
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("mask")) {
            return setMask(player, args, true);
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("unmask")) {
            return setMask(player, args, false);
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("commandblockputout")) {
            return setCommandBlockDisplay(player, args);
        }
        if (args.length > 0 && (args[0].equalsIgnoreCase("lang")
                || args[0].equalsIgnoreCase("language")
                || args[0].equalsIgnoreCase("语言"))) {
            return setLanguage(player, args);
        }

        if (SpyListener.spies.contains(player.getUniqueId())) {
            SpyListener.spies.remove(player.getUniqueId());
            SpyListener.savePlayerSetting(plugin, player, "spy", false);
            player.sendMessage(prefix().append(Component.text(
                    SpyListener.isEnglish(player) ? "Command spying disabled." : "已关闭指令监听。",
                    NamedTextColor.GRAY)));
        } else {
            SpyListener.spies.add(player.getUniqueId());
            SpyListener.savePlayerSetting(plugin, player, "spy", true);
            player.sendMessage(prefix().append(Component.text(
                    SpyListener.isEnglish(player) ? "Command spying enabled." : "已开启指令监听。",
                    NamedTextColor.GRAY)));
        }
        return true;
    }

    private boolean manageSpyAccess(Player sender, String[] args) {
        if (args.length != 2 || !PLAYER_NAME.matcher(args.length > 1 ? args[1] : "").matches()) {
            sender.sendMessage(prefix().append(Component.text(
                    SpyListener.isEnglish(sender)
                            ? "Usage: /spy " + (args[0].equalsIgnoreCase("add") ? "add" : "remove") + " <player>"
                            : "用法：/spy " + (args[0].equalsIgnoreCase("add") ? "add" : "remove") + " <玩家>",
                    NamedTextColor.GRAY)));
            return true;
        }

        OfflinePlayer target = resolvePlayer(args[1]);
        if (target == null) {
            sender.sendMessage(prefix().append(Component.text(
                    SpyListener.isEnglish(sender)
                            ? "That player has not joined this server."
                            : "该玩家尚未加入过服务器。",
                    NamedTextColor.GRAY)));
            return true;
        }

        if (args[0].equalsIgnoreCase("add")) {
            listener.addAuthorizedSpy(target);
            sender.sendMessage(prefix().append(Component.text(
                    SpyListener.isEnglish(sender)
                            ? "Spy access granted to " + target.getName() + "."
                            : "已允许 " + target.getName() + " 监听指令。",
                    NamedTextColor.GRAY)));
        } else {
            listener.removeAuthorizedSpy(target);
            Player onlineTarget = target.getPlayer();
            boolean stillHasPermission = onlineTarget != null && onlineTarget.hasPermission(SPY_PERMISSION);
            sender.sendMessage(prefix().append(Component.text(
                    SpyListener.isEnglish(sender)
                            ? stillHasPermission
                                    ? "Extra spy access removed from " + target.getName()
                                            + "; their permission still allows spying."
                                    : "Spy access removed from " + target.getName() + "."
                            : stillHasPermission
                                    ? "已移除 " + target.getName() + " 的额外监听授权；其权限仍允许监听。"
                                    : "已移除 " + target.getName() + " 的监听授权。",
                    NamedTextColor.GRAY)));
        }
        return true;
    }

    private boolean setSourceDisplay(Player player, String[] args) {
        if (args.length == 2 && args[1].equalsIgnoreCase("true")) {
            SpyListener.pluginSourceViewers.add(player.getUniqueId());
            SpyListener.savePlayerSetting(plugin, player, "show-sources", true);
            player.sendMessage(prefix().append(Component.text(
                    SpyListener.isEnglish(player) ? "Command source display enabled." : "已开启指令来源显示。",
                    NamedTextColor.GRAY)));
            return true;
        }
        if (args.length == 2 && args[1].equalsIgnoreCase("false")) {
            SpyListener.pluginSourceViewers.remove(player.getUniqueId());
            SpyListener.savePlayerSetting(plugin, player, "show-sources", false);
            player.sendMessage(prefix().append(Component.text(
                    SpyListener.isEnglish(player) ? "Command source display disabled." : "已关闭指令来源显示。",
                    NamedTextColor.GRAY)));
            return true;
        }
        sendUsage(player, "/spy from <true|false>", "/spy from <true|false>");
        return true;
    }

    private boolean setMask(Player player, String[] args, boolean masked) {
        if (args.length != 2 || !PLAYER_NAME.matcher(args.length > 1 ? args[1] : "").matches()) {
            String subcommand = masked ? "mask" : "unmask";
            sendUsage(player, "/spy " + subcommand + " <player>", "/spy " + subcommand + " <玩家>");
            return true;
        }

        SpyListener.setMaskedPlayer(plugin, player, args[1], masked);
        player.sendMessage(prefix().append(Component.text(
                SpyListener.isEnglish(player)
                        ? (masked ? "Commands from " + args[1] + " are now hidden."
                                : "Commands from " + args[1] + " are no longer hidden.")
                        : (masked ? "已屏蔽 " + args[1] + " 的指令反馈。" : "已取消屏蔽 " + args[1] + " 的指令反馈。"),
                NamedTextColor.GRAY)));
        return true;
    }

    private boolean setCommandBlockDisplay(Player player, String[] args) {
        if (args.length == 2 && args[1].equalsIgnoreCase("true")) {
            SpyListener.commandBlockViewers.add(player.getUniqueId());
            SpyListener.savePlayerSetting(plugin, player, "show-command-blocks", true);
            player.sendMessage(prefix().append(Component.text(
                    SpyListener.isEnglish(player) ? "Command block spying enabled." : "已开启命令方块监听。",
                    NamedTextColor.GRAY)));
            return true;
        }
        if (args.length == 2 && args[1].equalsIgnoreCase("false")) {
            SpyListener.commandBlockViewers.remove(player.getUniqueId());
            SpyListener.savePlayerSetting(plugin, player, "show-command-blocks", false);
            player.sendMessage(prefix().append(Component.text(
                    SpyListener.isEnglish(player) ? "Command block spying disabled." : "已关闭命令方块监听。",
                    NamedTextColor.GRAY)));
            return true;
        }
        sendUsage(player, "/spy commandblockputout <true|false>", "/spy commandblockputout <true|false>");
        return true;
    }

    private boolean setLanguage(Player player, String[] args) {
        if (args.length < 2) {
            sendUsage(player, "/spy lang <zh|en>", "/spy lang <zh|en>");
            return true;
        }

        String language = args[1].toLowerCase(Locale.ROOT);
        if (language.equals("en") || language.equals("english") || language.equals("英文")) {
            SpyListener.englishPlayers.add(player.getUniqueId());
            SpyListener.savePlayerSetting(plugin, player, "language", "en");
        } else if (language.equals("zh") || language.equals("zh-cn") || language.equals("chinese")
                || language.equals("中文")) {
            SpyListener.englishPlayers.remove(player.getUniqueId());
            SpyListener.savePlayerSetting(plugin, player, "language", "zh");
        } else {
            player.sendMessage(prefix().append(Component.text(
                    "Unknown language. Use en or zh.",
                    NamedTextColor.GRAY)));
            return true;
        }

        player.sendMessage(prefix().append(Component.text(
                SpyListener.isEnglish(player) ? "Language set to English." : "语言已设置为中文。",
                NamedTextColor.GRAY)));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return List.of("from", "mask", "unmask", "add", "remove", "lang", "commandblockputout");
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("mask") || args[0].equalsIgnoreCase("unmask")
                || args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("remove"))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("from")) {
            return List.of("true", "false");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("commandblockputout")) {
            return List.of("true", "false");
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("lang")
                || args[0].equalsIgnoreCase("language")
                || args[0].equalsIgnoreCase("语言"))) {
            return List.of("zh", "en");
        }
        return Collections.emptyList();
    }

    private OfflinePlayer resolvePlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayer(name);
        return offline.hasPlayedBefore() ? offline : null;
    }

    private void sendPermissionError(Player player) {
        player.sendMessage(prefix().append(Component.text(
                SpyListener.isEnglish(player) ? "You are not allowed to use this command."
                        : "你没有权限使用此指令。",
                NamedTextColor.DARK_RED)));
    }

    private void sendUsage(Player player, String english, String chinese) {
        player.sendMessage(prefix().append(Component.text(
                SpyListener.isEnglish(player) ? "Usage: " + english : "用法：" + chinese,
                NamedTextColor.GRAY)));
    }

    private Component prefix() {
        return Component.text("[", NamedTextColor.GRAY)
                .append(Component.text("Spy", NamedTextColor.DARK_RED))
                .append(Component.text("] ", NamedTextColor.GRAY));
    }
}
