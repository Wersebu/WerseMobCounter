package werse.jarvis.werseMobCounter.PlaceholderAPI;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import werse.jarvis.werseMobCounter.WorldGuard.MobTracker;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

public class RegisterPlaceholder extends PlaceholderExpansion {

    private final JavaPlugin plugin;

    private final Logger log = Bukkit.getLogger();

    public RegisterPlaceholder(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "wersemobscounter";
    }

    @Override
    public @NotNull String getAuthor() {
        return plugin.getPluginMeta().getAuthors().getFirst();
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    // Nowy, zalecany punkt wejścia PAPI (OfflinePlayer).
    @Override
    public String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
        return handlePlaceholder(params);
    }


    @Override
    public String onPlaceholderRequest(Player player, @NotNull String params) {
        return handlePlaceholder(params);
    }

    private String handlePlaceholder(@NotNull String params) {
        try {
            if (params.isEmpty()) return "";

            // Szukamy stałego fragmentu "_mobs_" – wszystko PRZED nim to nazwa regionu
            final String marker = "_mobs_";
            int pivot = params.indexOf(marker);
            if (pivot < 0) {
                // nie ten placeholder – oddaj null, żeby PAPI mogło spróbować dalej
                return null;
            }

            String regionName = params.substring(0, pivot);
            String suffix = params.substring(pivot + marker.length());

            if (regionName.isEmpty() || suffix.isEmpty()) {
                return "0";
            }

            // Obsługa wariantów po "_mobs_"
            // 1) vanilla
            if (suffix.equalsIgnoreCase("vanilla")) {
                int count = MobTracker.getVanillaMobs(regionName);
                return String.valueOf(count);
            }

            // 2) mythick_total
            if (suffix.equalsIgnoreCase("mythick_total")) {
                int count = MobTracker.getTotalMythicMobs(regionName);
                return String.valueOf(count);
            }

            // 3) total
            if (suffix.equalsIgnoreCase("total")) {
                int count = MobTracker.getEntitiesInRegion(regionName);
                return String.valueOf(count);
            }

            // 4) mythick_<id_moba> (np. mythick_zombie_boss)
            final String mythickPrefix = "mythick_";
            if (suffix.regionMatches(true, 0, mythickPrefix, 0, mythickPrefix.length())) {
                String mobId = suffix.substring(mythickPrefix.length()); // może zawierać podkreślenia i myślniki
                if (mobId.isEmpty()) return "0";
                int count = MobTracker.getTotalMythicMobsByID(regionName, mobId);
                return String.valueOf(count);
            }

            // Nieobsługiwany wariant
            return "0";

        } catch (Exception ex) {
            Bukkit.getLogger().severe("Exception in placeholder request: " + ex.getMessage());
            ex.printStackTrace();
            return "blad";
        }
    }

    /**
     * Sprawdza istnienie regionu o danej nazwie w świecie gracza.
     * Jeśli placeholder nie zależy od świata, możesz przerobić na globalne sprawdzenie.
     */
    private boolean regionExists(Player player, String regionName) {
        try {
            com.sk89q.worldguard.bukkit.WorldGuardPlugin wg =
                    (com.sk89q.worldguard.bukkit.WorldGuardPlugin) Bukkit.getPluginManager().getPlugin("WorldGuard");
            if (wg == null || player == null || player.getWorld() == null) return false;

            com.sk89q.worldedit.world.World weWorld =
                    com.sk89q.worldedit.bukkit.BukkitAdapter.adapt(player.getWorld());

            RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
            RegionManager manager = container.get(weWorld);
            if (manager == null) return false;

            return manager.hasRegion(regionName);
        } catch (Throwable t) {
            return false;
        }
    }

}

