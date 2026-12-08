package com.coralacargo.commandspyplusplus;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class CommandSpyPlusPlus extends JavaPlugin {
    @Override
    public void onEnable() {
        saveDefaultConfig();
        SpyListener.resetRuntimeState();

        SpyListener listener = new SpyListener(this);
        getServer().getPluginManager().registerEvents(listener, this);

        for (Player player : getServer().getOnlinePlayers()) {
            listener.loadPlayerSettings(player);
        }

        SpyCommand executor = new SpyCommand(this, listener);
        var command = getCommand("spy");
        if (command == null) {
            getLogger().severe("Could not register /spy: command is missing from plugin.yml");
            return;
        }
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }
}