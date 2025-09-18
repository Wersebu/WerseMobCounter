package werse.jarvis.werseMobCounter;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import werse.jarvis.werseMobCounter.Actions.ConditionalActionsEngine;
import werse.jarvis.werseMobCounter.PlaceholderAPI.RegisterPlaceholder;

public final class WerseMobCounter extends JavaPlugin {

    private ConditionalActionsEngine actionsEngine;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        checkDepencies();
        actionsEngine = new ConditionalActionsEngine(this);
        actionsEngine.start();
    }

    @Override
    public void onDisable() {
        if (actionsEngine != null) actionsEngine.stop();
    }

    private void checkDepencies(){
        if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")){
            getLogger().warning("Brak PlaceholderAPI");
        } else {
            new RegisterPlaceholder(this).register();
        }

        if (!Bukkit.getPluginManager().isPluginEnabled("WorldGuard")){
            getLogger().warning("Brak WorldGuard");
        }

        if (!Bukkit.getPluginManager().isPluginEnabled("MythicMobs")){
            getLogger().warning("Brak MythicMobs");
        }
    }
}
