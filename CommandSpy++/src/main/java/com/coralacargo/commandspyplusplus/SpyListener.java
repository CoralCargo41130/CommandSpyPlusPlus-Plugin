package com.coralacargo.commandspyplusplus;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.CommandBlock;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.command.PluginCommand;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class SpyListener implements Listener {

    public static final Set<UUID> spies = new HashSet<>();
    public static final Set<UUID> englishPlayers = new HashSet<>();
    public static final Set<UUID> pluginSourceViewers = new HashSet<>();
    public static final Set<UUID> commandBlockViewers = new HashSet<>();
    public static final Set<UUID> authorizedSpies = new HashSet<>();
    private static final Map<UUID, Set<String>> maskedPlayers = new HashMap<>();
    private static final Map<Location, String> commandBlockWriters = new HashMap<>();
    private static final Map<Location, String> commandBlockPlacers = new HashMap<>();
    private static final Map<Location, CommandBlockEditCandidate> pendingCommandBlockEditors = new HashMap<>();
    private final JavaPlugin plugin;

    private static final class CommandBlockEditCandidate {
        private final String playerName;
        private final String previousCommand;

        private CommandBlockEditCandidate(String playerName, String previousCommand) {
            this.playerName = playerName;
            this.previousCommand = previousCommand;
        }
    }

    public SpyListener(JavaPlugin plugin) {
        this.plugin = plugin;
        loadAuthorizedSpies();
        loadCommandBlockData();
    }

    public static void resetRuntimeState() {
        spies.clear();
        englishPlayers.clear();
        pluginSourceViewers.clear();
        commandBlockViewers.clear();
        authorizedSpies.clear();
        maskedPlayers.clear();
        commandBlockWriters.clear();
        commandBlockPlacers.clear();
        pendingCommandBlockEditors.clear();
    }

    public static boolean isEnglish(Player player) {
        return englishPlayers.contains(player.getUniqueId());
    }

    public static void setLanguage(Player player, boolean english) {
        if (english) {
            englishPlayers.add(player.getUniqueId());
        } else {
            englishPlayers.remove(player.getUniqueId());
        }
    }

    public void loadPlayerSettings(Player player) {
        UUID uuid = player.getUniqueId();
        String path = "players." + uuid;
        if (!player.hasPermission("commandspyplusplus.spy") && !authorizedSpies.contains(uuid)) {
            spies.remove(uuid);
            englishPlayers.remove(uuid);
            pluginSourceViewers.remove(uuid);
            commandBlockViewers.remove(uuid);
            maskedPlayers.remove(uuid);
            boolean hadSettings = plugin.getConfig().contains(path)
                    || plugin.getConfig().contains("languages." + uuid);
            if (hadSettings) {
                plugin.getConfig().set(path, null);
                plugin.getConfig().set("languages." + uuid, null);
                plugin.saveConfig();
            }
            return;
        }

        String legacyLanguagePath = "languages." + uuid;
        String language = plugin.getConfig().getString(path + ".language");
        if (language == null) {
            language = plugin.getConfig().getString(legacyLanguagePath, "zh");
        }
        plugin.getConfig().set(path + ".language", language);
        plugin.getConfig().set(legacyLanguagePath, null);
        setLanguage(player, language.equalsIgnoreCase("en"));

        boolean spying = getOrSetDefault(path + ".spy", true);
        boolean showSources = getOrSetDefault(path + ".show-sources", false);
        boolean showCommandBlocks = getOrSetDefault(path + ".show-command-blocks", false);
        updateSet(spies, uuid, spying);
        updateSet(pluginSourceViewers, uuid, showSources);
        updateSet(commandBlockViewers, uuid, showCommandBlocks);
        Set<String> masks = new HashSet<>();
        for (String name : plugin.getConfig().getStringList(path + ".masked-players")) {
            masks.add(name.toLowerCase(java.util.Locale.ROOT));
        }
        if (masks.isEmpty()) {
            maskedPlayers.remove(uuid);
        } else {
            maskedPlayers.put(uuid, masks);
        }
        plugin.saveConfig();
    }

    public static void savePlayerSetting(JavaPlugin plugin, Player player, String setting, Object value) {
        if (!player.hasPermission("commandspyplusplus.spy")
                && !authorizedSpies.contains(player.getUniqueId())) {
            return;
        }
        plugin.getConfig().set("players." + player.getUniqueId() + "." + setting, value);
        plugin.saveConfig();
    }

    public void addAuthorizedSpy(OfflinePlayer target) {
        UUID uuid = target.getUniqueId();
        authorizedSpies.add(uuid);
        saveAuthorizedSpies();
        Player online = target.getPlayer();
        if (online != null) {
            loadPlayerSettings(online);
        }
    }

    public void removeAuthorizedSpy(OfflinePlayer target) {
        UUID uuid = target.getUniqueId();
        authorizedSpies.remove(uuid);
        saveAuthorizedSpies();

        Player online = target.getPlayer();
        if (online != null && !online.hasPermission("commandspyplusplus.spy")) {
            spies.remove(uuid);
            englishPlayers.remove(uuid);
            pluginSourceViewers.remove(uuid);
            commandBlockViewers.remove(uuid);
            maskedPlayers.remove(uuid);
            plugin.getConfig().set("players." + uuid, null);
            plugin.getConfig().set("languages." + uuid, null);
            plugin.saveConfig();
        }
    }

    public static boolean isMasked(UUID spy, String playerName) {
        Set<String> names = maskedPlayers.get(spy);
        return names != null && names.contains(playerName.toLowerCase(java.util.Locale.ROOT));
    }

    public static void setMaskedPlayer(JavaPlugin plugin, Player spy, String playerName, boolean masked) {
        UUID uuid = spy.getUniqueId();
        String normalizedName = playerName.toLowerCase(java.util.Locale.ROOT);
        Set<String> names = maskedPlayers.computeIfAbsent(uuid, ignored -> new HashSet<>());
        if (masked) {
            names.add(normalizedName);
        } else {
            names.remove(normalizedName);
            if (names.isEmpty()) {
                maskedPlayers.remove(uuid);
            }
        }
        plugin.getConfig().set("players." + uuid + ".masked-players",
                names.isEmpty() ? null : List.copyOf(names));
        plugin.saveConfig();
    }

    private void loadAuthorizedSpies() {
        for (String value : plugin.getConfig().getStringList("authorized-spies")) {
            try {
                authorizedSpies.add(UUID.fromString(value));
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Ignoring invalid UUID in authorized-spies: " + value);
            }
        }
    }

    private void saveAuthorizedSpies() {
        plugin.getConfig().set("authorized-spies",
                authorizedSpies.stream().map(UUID::toString).toList());
        plugin.saveConfig();
    }

    private boolean getOrSetDefault(String path, boolean defaultValue) {
        if (!plugin.getConfig().contains(path)) {
            plugin.getConfig().set(path, defaultValue);
        }
        return plugin.getConfig().getBoolean(path);
    }

    private static void updateSet(Set<UUID> set, UUID uuid, boolean enabled) {
        if (enabled) {
            set.add(uuid);
        } else {
            set.remove(uuid);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        loadPlayerSettings(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        spies.remove(uuid);
        englishPlayers.remove(uuid);
        pluginSourceViewers.remove(uuid);
        commandBlockViewers.remove(uuid);
        maskedPlayers.remove(uuid);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCommandBlockInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getHand() != EquipmentSlot.HAND
                || event.getClickedBlock() == null
                || !isCommandBlock(event.getClickedBlock())) {
            return;
        }
        if (event.getClickedBlock().getState() instanceof CommandBlock commandBlock) {
            pendingCommandBlockEditors.put(event.getClickedBlock().getLocation(),
                    new CommandBlockEditCandidate(event.getPlayer().getName(), commandBlock.getCommand()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (isCommandBlock(event.getBlockPlaced())) {
            Location location = event.getBlockPlaced().getLocation();
            commandBlockPlacers.put(location, event.getPlayer().getName());
            saveCommandBlockPlacer(location, event.getPlayer().getName());
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        if (isCommandBlock(event.getBlock())) {
            Location location = event.getBlock().getLocation();
            commandBlockWriters.remove(location);
            commandBlockPlacers.remove(location);
            pendingCommandBlockEditors.remove(location);
            removeCommandBlockData(location);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (spies.isEmpty()) {
            return;
        }

        Player sender = event.getPlayer();
        String command = event.getMessage();

        for (UUID uuid : spies) {
            Player receiver = Bukkit.getPlayer(uuid);
            if (receiver != null && receiver.isOnline() && !isMasked(uuid, sender.getName())) {
                Component message = Component.text("[", NamedTextColor.GRAY)
                        .append(Component.text("Spy", NamedTextColor.DARK_RED))
                        .append(Component.text("] ", NamedTextColor.GRAY))
                        .append(Component.text(sender.getName(), NamedTextColor.GRAY))
                        .append(Component.text(" : " + command, NamedTextColor.GRAY));
                if (pluginSourceViewers.contains(uuid)) {
                    message = message.append(Component.text(
                            " " + (isEnglish(receiver) ? "from " : "来自 ") + findPluginName(command),
                            NamedTextColor.GOLD));
                }
                receiver.sendMessage(message);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onServerCommand(ServerCommandEvent event) {
        if (!(event.getSender() instanceof BlockCommandSender blockSender)) {
            return;
        }

        String command = event.getCommand();
        if (!command.startsWith("/")) {
            command = "/" + command;
        }

        Location location = blockSender.getBlock().getLocation();
        if (blockSender.getBlock().getState() instanceof CommandBlock commandBlock) {
            CommandBlockEditCandidate candidate = pendingCommandBlockEditors.remove(location);
            if (candidate != null && !candidate.previousCommand.equals(commandBlock.getCommand())) {
                commandBlockWriters.put(location, candidate.playerName);
                saveCommandBlockWriter(location, candidate.playerName);
            }
        }

        String author = commandBlockWriters.get(location);
        if (author == null) {
            author = commandBlockPlacers.get(location);
        }
        String commandBlockAuthor = author;
        if (spies.isEmpty() || commandBlockViewers.isEmpty()) {
            return;
        }

        String sourceName = author != null ? author + "'s command_block" : "Command_block";
        for (UUID uuid : spies) {
            Player receiver = Bukkit.getPlayer(uuid);
            if (receiver != null && receiver.isOnline() && commandBlockViewers.contains(uuid)
                    && (commandBlockAuthor == null || !isMasked(uuid, commandBlockAuthor))) {
                Component message = Component.text("[", NamedTextColor.GRAY)
                        .append(Component.text("Spy", NamedTextColor.DARK_RED))
                        .append(Component.text("] ", NamedTextColor.GRAY))
                        .append(Component.text(sourceName, NamedTextColor.GRAY))
                        .append(Component.text(": " + command, NamedTextColor.GRAY));
                if (pluginSourceViewers.contains(uuid)) {
                    message = message.append(Component.text(
                            " " + (isEnglish(receiver) ? "from " : "来自 ") + findPluginName(command),
                            NamedTextColor.GOLD));
                }
                receiver.sendMessage(message);
            }
        }
    }

    private boolean isCommandBlock(Block block) {
        Material type = block.getType();
        return type == Material.COMMAND_BLOCK
                || type == Material.CHAIN_COMMAND_BLOCK
                || type == Material.REPEATING_COMMAND_BLOCK;
    }

    private void saveCommandBlockWriter(Location location, String writer) {
        String path = "command-blocks." + locationKey(location);
        saveCommandBlockLocation(path, location);
        plugin.getConfig().set(path + ".writer", writer);
        plugin.saveConfig();
    }

    private void saveCommandBlockPlacer(Location location, String placer) {
        String path = "command-blocks." + locationKey(location);
        saveCommandBlockLocation(path, location);
        plugin.getConfig().set(path + ".placer", placer);
        plugin.saveConfig();
    }

    private void saveCommandBlockLocation(String path, Location location) {
        plugin.getConfig().set(path + ".world", location.getWorld().getName());
        plugin.getConfig().set(path + ".x", location.getBlockX());
        plugin.getConfig().set(path + ".y", location.getBlockY());
        plugin.getConfig().set(path + ".z", location.getBlockZ());
    }

    private void removeCommandBlockData(Location location) {
        plugin.getConfig().set("command-blocks." + locationKey(location), null);
        plugin.saveConfig();
    }

    private void loadCommandBlockData() {
        if (plugin.getConfig().isConfigurationSection("command-blocks")) {
            for (String key : plugin.getConfig().getConfigurationSection("command-blocks").getKeys(false)) {
                loadCommandBlockEntry("command-blocks." + key);
            }
        }

        if (plugin.getConfig().isConfigurationSection("command-block-writers")) {
            for (String key : plugin.getConfig().getConfigurationSection("command-block-writers").getKeys(false)) {
                String legacyPath = "command-block-writers." + key;
                String worldName = plugin.getConfig().getString(legacyPath + ".world");
                if (worldName == null) {
                    continue;
                }
                int x = plugin.getConfig().getInt(legacyPath + ".x");
                int y = plugin.getConfig().getInt(legacyPath + ".y");
                int z = plugin.getConfig().getInt(legacyPath + ".z");
                org.bukkit.World world = Bukkit.getWorld(worldName);
                String writer = plugin.getConfig().getString(legacyPath + ".writer");
                if (world != null && writer != null) {
                    Location location = new Location(world, x, y, z);
                    commandBlockWriters.put(location, writer);
                    saveCommandBlockWriter(location, writer);
                }
            }
            plugin.getConfig().set("command-block-writers", null);
            plugin.saveConfig();
        }
    }

    private void loadCommandBlockEntry(String path) {
        String worldName = plugin.getConfig().getString(path + ".world");
        if (worldName == null) {
            return;
        }
        org.bukkit.World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return;
        }
        int x = plugin.getConfig().getInt(path + ".x");
        int y = plugin.getConfig().getInt(path + ".y");
        int z = plugin.getConfig().getInt(path + ".z");
        Location location = new Location(world, x, y, z);
        String writer = plugin.getConfig().getString(path + ".writer");
        String placer = plugin.getConfig().getString(path + ".placer");
        if (writer != null) {
            commandBlockWriters.put(location, writer);
        }
        if (placer != null) {
            commandBlockPlacers.put(location, placer);
        }
    }

    private String locationKey(Location location) {
        return location.getWorld().getUID() + "_" + location.getBlockX() + "_" + location.getBlockY()
                + "_" + location.getBlockZ();
    }

    private String findPluginName(String command) {
        String name = command.trim();
        if (name.startsWith("/")) {
            name = name.substring(1);
        }
        int separator = name.indexOf(' ');
        if (separator >= 0) {
            name = name.substring(0, separator);
        }

        org.bukkit.command.Command registered = Bukkit.getCommandMap().getCommand(name);
        if (registered instanceof PluginCommand) {
            return ((PluginCommand) registered).getPlugin().getName();
        }
        if (registered != null) {
            return "Minecraft";
        }
        return "Unknown";
    }
}