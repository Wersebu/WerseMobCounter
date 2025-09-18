package werse.jarvis.werseMobCounter.WorldGuard;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

import java.util.*;

public class MobTracker {

    public static int getEntitiesInRegion(String regionName) {

        Optional<World> worldOptional = findWorldForRegion(regionName);
        World world = worldOptional.get();

        Optional<ProtectedRegion> regionOptional = getRegion(regionName, world);
        if (regionOptional.isEmpty()) return 0;

        ProtectedRegion protectedRegion = regionOptional.get();

        int count = 0;
        for (LivingEntity livingEntity : world.getLivingEntities()) {
            if (livingEntity == null) continue;
            if (!livingEntity.getWorld().equals(world)) continue;
            if (!isInRegion(livingEntity.getLocation(), protectedRegion)) continue;
            count++;
        }
        return count;

    }

    public static int getVanillaMobs(String regionName) {
        Optional<World> worldOptional = findWorldForRegion(regionName);
        World world = worldOptional.get();

        Optional<ProtectedRegion> regionOptional = getRegion(regionName, world);
        if (regionOptional.isEmpty()) return 0;

        ProtectedRegion protectedRegion = regionOptional.get();

        int count = 0;
        for (LivingEntity livingEntity : world.getLivingEntities()) {
            if (livingEntity == null) continue;
            if (!livingEntity.getWorld().equals(world)) continue;
            if (!isInRegion(livingEntity.getLocation(), protectedRegion)) continue;
            if (!isMythicMob(livingEntity)) {
                count++;
            }
        }
        return count;
    }

    public static int getTotalMythicMobs(String regionName) {
        Optional<World> worldOptional = findWorldForRegion(regionName);
        World world = worldOptional.get();

        Optional<ProtectedRegion> regionOptional = getRegion(regionName, world);
        if (regionOptional.isEmpty()) return 0;

        ProtectedRegion protectedRegion = regionOptional.get();

        int count = 0;
        for (LivingEntity livingEntity : world.getLivingEntities()) {
            if (livingEntity == null) continue;
            if (!livingEntity.getWorld().equals(world)) continue;
            if (!isInRegion(livingEntity.getLocation(), protectedRegion)) continue;
            if (isMythicMob(livingEntity)) {
                count++;
            }
        }
        return count;
    }

    public static int getTotalMythicMobsByID(String regionName, String mythicId) {
        Optional<World> worldOptional = findWorldForRegion(regionName);
        World world = worldOptional.get();

        Optional<ProtectedRegion> regionOptional = getRegion(regionName, world);
        if (regionOptional.isEmpty()) return 0;

        ProtectedRegion protectedRegion = regionOptional.get();
        int count = 0;

        for (Entity entity: world.getEntities()) {
            if (!entity.getWorld().equals(world)) continue;
            if (!isInRegion(entity.getLocation(), protectedRegion)) continue;
            if (MythicBukkit.inst().getMobManager().isMythicMob(entity)) {
                Optional<ActiveMob> maybeMob = MythicBukkit.inst().getMobManager().getActiveMob(entity.getUniqueId());

                if (maybeMob.isPresent()) {
                    ActiveMob activeMob = maybeMob.get();
                    if (activeMob.getType().getInternalName().equals(mythicId)) count++;
                }
            }
        }

        return count;
    }

    /* ============================== WG HELPERS ============================== */

    public static Optional<ProtectedRegion> getRegion(String regionName, World world) {
        try {
            RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
            com.sk89q.worldguard.protection.managers.RegionManager manager = container.get(BukkitAdapter.adapt(world));
            if (manager == null) return Optional.empty();
            ProtectedRegion region = manager.getRegion(regionName);
            return Optional.ofNullable(region);
        } catch (Throwable t) {
            return Optional.empty();
        }
    }

    /** Szuka świata, w którym istnieje region o danej nazwie (pierwszy trafiony). */
    public static Optional<World> findWorldForRegion(String regionName) {
        for (World world : Bukkit.getWorlds()) {
            if (getRegion(regionName, world).isPresent()) {
                return Optional.of(world);
            }
        }
        return Optional.empty();
    }

    /** Czy dana lokacja znajduje się w regionie WG. */
    public static boolean isInRegion(Location loc, ProtectedRegion region) {
        try {
            if (loc == null || region == null) return false;
            if (loc.getWorld() == null) return false;
            BlockVector3 vec = BlockVector3.at(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            return region.contains(vec);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isMythicMob(LivingEntity livingEntity) {
        return MythicBukkit.inst().getMobManager().isMythicMob(livingEntity);
    }

}

