package werse.jarvis.werseMobCounter.Actions;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ConditionalActionsEngine {

    private final JavaPlugin plugin;
    private final List<BukkitTask> scheduledTasks = new ArrayList<>();
    private final Set<String> warnedOnce = new HashSet<>();

    private static final UUID NIL_UUID = new UUID(0L, 0L);
    private OfflinePlayer dummyOfflinePlayer;

    private boolean debug;

    // np. "%papi% > 0", "%papi% <= 10", "  1  =  1  "
    private static final Pattern COMPARISON_PATTERN =
            Pattern.compile("^\\s*(.+?)\\s*(>=|<=|==|=|>|<)\\s*(-?\\d+(?:\\.\\d+)?)\\s*$");

    public ConditionalActionsEngine(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /* ========================== API ========================== */

    public void start() {
        stop(); // czyścimy poprzednie taski
        this.debug = plugin.getConfig().getBoolean("DEBUG_ACTIONS", false);
        this.dummyOfflinePlayer = Bukkit.getOfflinePlayer(NIL_UUID);

        List<ActionDefinition> actions = loadActionsFromConfig(plugin.getConfig());
        if (actions.isEmpty()) {
            plugin.getLogger().info("[Actions] Brak akcji w configu (sekcja ACTIONS).");
            return;
        }

        for (ActionDefinition action : actions) {
            if (!action.enabled) {
                plugin.getLogger().info("[Actions] Akcja " + action.id + " jest WYŁĄCZONA (ENABLED=false) — pomijam.");
                continue;
            }
            if (action.tryEveryTicks <= 0) {
                plugin.getLogger().warning("[Actions] Akcja " + action.id + " ma niepoprawne TRY_EVERY=" + action.tryEveryTicks + " — pomijam.");
                continue;
            }

            BukkitTask task = new BukkitRunnable() {
                @Override
                public void run() {
                    boolean conditionMet = evaluateCondition(action.conditionRaw, action.id);
                    if (debug) {
                        plugin.getLogger().info("[Actions][debug] " + action.id + " => " + (conditionMet ? "TRUE" : "false"));
                    }
                    if (conditionMet) {
                        executeCommandsAsConsole(action.commandsIfTrue, action.id);
                    }
                }
            }.runTaskTimer(plugin, action.tryEveryTicks, action.tryEveryTicks);

            scheduledTasks.add(task);
            plugin.getLogger().info("[Actions] Uruchomiono akcję " + action.id + " co " + action.tryEveryTicks + " ticks.");
        }
    }

    public void stop() {
        for (BukkitTask task : scheduledTasks) {
            try { task.cancel(); } catch (Exception ignore) {}
        }
        scheduledTasks.clear();
        warnedOnce.clear();
    }

    /* ======================== LOADING ======================== */

    private List<ActionDefinition> loadActionsFromConfig(FileConfiguration cfg) {
        List<ActionDefinition> result = new ArrayList<>();

        // 1) Preferuj format MAPY (ACTIONS: {"1": {...}, "2": {...}}) — unikamy duplikatów
        ConfigurationSection mapSection = cfg.getConfigurationSection("ACTIONS");
        if (mapSection != null && !mapSection.getKeys(false).isEmpty()) {
            for (String id : mapSection.getKeys(false)) {
                ConfigurationSection sec = mapSection.getConfigurationSection(id);
                if (sec == null) continue;
                Map<String, Object> values = new LinkedHashMap<>();
                for (String key : sec.getKeys(false)) {
                    values.put(key, sec.get(key));
                }
                result.add(mapToAction(id, values));
            }
            return result;
        }

        // 2) Alternatywnie obsłuż format LISTY (jak w Twoim pierwszym przykładzie)
        List<Map<?, ?>> listFormat = cfg.getMapList("ACTIONS");
        if (listFormat != null && !listFormat.isEmpty()) {
            for (Map<?, ?> item : listFormat) {
                if (item == null || item.isEmpty()) continue;
                Map.Entry<?, ?> entry = item.entrySet().iterator().next();
                String id = String.valueOf(entry.getKey());
                Object v = entry.getValue();
                if (!(v instanceof Map)) {
                    plugin.getLogger().warning("[Actions] Niepoprawny element akcji (id=" + id + "). Pomijam.");
                    continue;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> values = (Map<String, Object>) v;
                result.add(mapToAction(id, values));
            }
        }
        return result;
    }

    private ActionDefinition mapToAction(String id, Map<String, Object> values) {
        String condition = String.valueOf(values.getOrDefault("CONDITION", ""));

        int tryEvery;
        Object tryVal = values.get("TRY_EVERY");
        if (tryVal instanceof Number) {
            tryEvery = ((Number) tryVal).intValue();
        } else {
            tryEvery = parseIntSafe(String.valueOf(tryVal), 20);
        }

        boolean enabled = parseBooleanFlexible(values.getOrDefault("ENABLED", Boolean.TRUE));

        @SuppressWarnings("unchecked")
        List<String> commands = (List<String>) values.getOrDefault("COMMANDS_IF_TRUE", Collections.emptyList());

        return new ActionDefinition(id, enabled, condition, tryEvery, commands);
    }

    /* ====================== EVALUATION ======================= */

    private boolean evaluateCondition(String rawCondition, String actionId) {
        if (rawCondition == null) return false;
        String condition = rawCondition.trim();
        if (condition.isEmpty()) return false;

        Matcher matcher = COMPARISON_PATTERN.matcher(condition);
        if (!matcher.matches()) {
            warnOnce(actionId, "Nie potrafię sparsować warunku: \"" + rawCondition + "\". Oczekuję formatu np.: %placeholder% > 0");
            return false;
        }

        String leftExpression = matcher.group(1);
        String operator = matcher.group(2);
        String rightNumberLiteral = matcher.group(3);

        String resolvedLeft = resolvePlaceholders(leftExpression);

        Double leftValue = parseDoubleSafe(resolvedLeft);
        Double rightValue = parseDoubleSafe(rightNumberLiteral);

        if (leftValue == null || rightValue == null) {
            warnOnce(actionId, "Warunek \"" + rawCondition + "\" nie jest liczbowy po rozwinięciu (LEFT=\"" + resolvedLeft + "\").");
            return false;
        }

        switch (operator) {
            case ">":  return leftValue >  rightValue;
            case "<":  return leftValue <  rightValue;
            case ">=": return leftValue >= rightValue;
            case "<=": return leftValue <= rightValue;
            case "=":
            case "==": return Double.compare(leftValue, rightValue) == 0;
            default:
                warnOnce(actionId, "Nieznany operator \"" + operator + "\" w warunku: " + rawCondition);
                return false;
        }
    }

    private String resolvePlaceholders(String text) {
        if (text == null || text.isEmpty()) return "";
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") == null) {
            return text;
        }
        try {
            return PlaceholderAPI.setPlaceholders(dummyOfflinePlayer, text);
        } catch (Throwable t) {
            plugin.getLogger().warning("[Actions] Błąd PlaceholderAPI przy \"" + text + "\": " + t.getMessage());
            return text;
        }
    }

    private void executeCommandsAsConsole(List<String> commands, String actionId) {
        if (commands == null || commands.isEmpty()) return;
        for (String command : commands) {
            if (command == null || command.isBlank()) continue;
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
            } catch (Exception ex) {
                plugin.getLogger().warning("[Actions] Akcja " + actionId + " — nie udało się wykonać komendy: " + command + " (" + ex.getMessage() + ")");
            }
        }
    }

    private void warnOnce(String actionId, String message) {
        String key = actionId + "||" + message;
        if (warnedOnce.add(key)) {
            plugin.getLogger().warning("[Actions] " + message);
        }
    }

    /* ====================== UTIL / MODEL ===================== */

    private static int parseIntSafe(String s, int fallback) {
        if (s == null) return fallback;
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return fallback; }
    }

    private static Double parseDoubleSafe(String s) {
        if (s == null) return null;
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return null; }
    }

    private static boolean parseBooleanFlexible(Object raw) {
        if (raw == null) return false;
        if (raw instanceof Boolean) return (Boolean) raw;
        String s = String.valueOf(raw).trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return false;
        switch (s) {
            case "true": case "yes": case "y": case "on": case "1": case "enable": case "enabled":
                return true;
            case "false": case "no": case "n": case "off": case "0": case "disable": case "disabled":
                return false;
            default:
                return false;
        }
    }

    private static final class ActionDefinition {
        final String id;
        final boolean enabled;
        final String conditionRaw;
        final int tryEveryTicks;
        final List<String> commandsIfTrue;

        ActionDefinition(String id, boolean enabled, String conditionRaw, int tryEveryTicks, List<String> commandsIfTrue) {
            this.id = id;
            this.enabled = enabled;
            this.conditionRaw = conditionRaw;
            this.tryEveryTicks = tryEveryTicks;
            this.commandsIfTrue = commandsIfTrue == null ? Collections.emptyList() : new ArrayList<>(commandsIfTrue);
        }
    }
}
