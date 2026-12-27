package pi6.f1xal.ru;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

public final class PiSocialCredit extends JavaPlugin {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

                                                                     
    private static final Map<String, String> LEGACY_EFFECT_KEYS = Map.ofEntries(
            Map.entry("fast_digging", "haste"),
            Map.entry("slow", "slowness"),
            Map.entry("increase_damage", "strength"),
            Map.entry("slow_digging", "mining_fatigue"),
            Map.entry("jump", "jump_boost"),
            Map.entry("confusion", "nausea"),
            Map.entry("damage_resistance", "resistance"),
            Map.entry("harm", "instant_damage"),
            Map.entry("heal", "instant_health"));

    private CreditStorage storage;

    
    
    private volatile int effectPeriodSeconds = 5;
    private volatile boolean tabEnabled = true;
    private volatile String tabFormat = "{player}";
    private volatile String tabSuffix = "";
    private volatile List<EffectRule> effectRules = List.of();
    private volatile Map<String, RewardRule> rewardRules = Map.of();
    private volatile boolean antiAltEnabled = false;
    private volatile int antiAltMaxAccounts = 2;
    private volatile int antiAltPenalty = -5;

    private BukkitTask refreshTask;
    private BukkitTask flushTask;

                                                               
    private final Map<UUID, Set<PotionEffectType>> appliedEffects = new ConcurrentHashMap<>();

                                                                              
    private final Map<UUID, String> lastTabName = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();

        storage = new CreditStorage(this);

        PiSCCommand commandHandler = new PiSCCommand(this);
        PluginCommand command = getCommand("pisc");
        if (command != null) {
            command.setExecutor(commandHandler);
            command.setTabCompleter(commandHandler);
        }

        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);

        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new PiSCPlaceholder(this).register();
        }

        startRefreshTask();

        pi6.f1xal.lib.Startup.printManaged(this, "PiSocialCredit", new String[]{});
    }

    @Override
    public void onDisable() {
        getServer().getScheduler().cancelTasks(this);
        if (storage != null) {
            storage.save();
        }
        pi6.f1xal.lib.Startup.printDisable("PiSocialCredit");
    }

    
    
    

                                                                                
    public void reloadPlugin() {
        flushStorage();
        reloadConfig();
        loadSettings();
        lastTabName.clear();
        startRefreshTask();
        refreshOnline();
    }

    private void loadSettings() {
        effectPeriodSeconds = Math.max(1, getConfig().getInt("settings.effect-update-seconds", 5));
        tabEnabled = getConfig().getBoolean("tab-list.enabled", true);
        tabFormat = getConfig().getString("tab-list.format", "{player}");
        tabSuffix = getConfig().getString("tab-list.suffix", "");
        effectRules = parseEffectRules();
        rewardRules = parseRewardRules();
        antiAltEnabled = getConfig().getBoolean("anti-alt.enabled", false);
        antiAltMaxAccounts = Math.max(1, getConfig().getInt("anti-alt.max-accounts-per-ip", 2));
        antiAltPenalty = getConfig().getInt("anti-alt.penalty", -5);
    }

                                                                          
    private Map<String, RewardRule> parseRewardRules() {
        Map<String, RewardRule> out = new java.util.LinkedHashMap<>();
        for (Map<?, ?> map : getConfig().getMapList("rewards")) {
            String event = map.get("event") instanceof String string ? string.trim().toLowerCase(java.util.Locale.ROOT) : "";
            if (event.isEmpty()) {
                continue;
            }
            int reward = readIntSetting(map, event, "reward", 0);
            if (reward == 0) {
                continue;
            }
            int cooldown = readIntSetting(map, event, "cooldown-seconds", 0);
            String message = map.get("message") instanceof String str ? str : "";
            out.put(event, new RewardRule(reward, cooldown, message));
        }
        return out;
    }

     
                                                             
                                                                    
                                         
     
    private List<EffectRule> parseEffectRules() {
        List<EffectRule> rules = new ArrayList<>();

        for (Map<?, ?> map : getConfig().getMapList("effects")) {
            Boolean enabled = asBool(map.get("enabled"));
            if (enabled != null && !enabled) {
                continue;
            }

            String typeName = map.get("type") instanceof String string ? string.trim() : "";
            if (typeName.isEmpty()) {
                getLogger().warning("Правило эффекта без поля type пропущено.");
                continue;
            }

            PotionEffectType type = resolveEffectType(typeName);
            if (type == null) {
                getLogger().warning("Неизвестный тип эффекта '" + typeName + "': правило пропущено. "
                        + "Поддерживаются ключи реестра (haste, mining_fatigue, luck) "
                        + "и старые имена (FAST_DIGGING, SLOW, INCREASE_DAMAGE).");
                continue;
            }

            int threshold = readIntSetting(map, typeName, "threshold", 0);
            int amplifier = readIntSetting(map, typeName, "amplifier", 0);
            int maxCredit = readIntSetting(map, typeName, "max-credit", Integer.MAX_VALUE);
            rules.add(new EffectRule(type, threshold, amplifier, maxCredit));
        }

        return rules;
    }

                                                                                           
    private int readIntSetting(Map<?, ?> map, String rule, String key, int fallback) {
        Object value = map.get(key);
        if (value == null) {
            return fallback;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String string) {
            try {
                return Integer.parseInt(string.trim());
            } catch (NumberFormatException ignored) {
                
            }
        }
        getLogger().warning("Эффект '" + rule + "': значение " + key + "=" + value
                + " не является числом — использую " + fallback + ".");
        return fallback;
    }

    private static Boolean asBool(Object value) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        if (value instanceof String string) {
            if (string.equalsIgnoreCase("true")) {
                return true;
            }
            if (string.equalsIgnoreCase("false")) {
                return false;
            }
        }
        return null;
    }

                                                                                
    private PotionEffectType resolveEffectType(String name) {
        String key = name.trim().toLowerCase(Locale.ROOT);

        PotionEffectType type = Registry.MOB_EFFECT.get(NamespacedKey.minecraft(key));
        if (type != null) {
            return type;
        }

        String modern = LEGACY_EFFECT_KEYS.get(key);
        if (modern != null) {
            return Registry.MOB_EFFECT.get(NamespacedKey.minecraft(modern));
        }
        return null;
    }

    
    
    

    private void startRefreshTask() {
        if (refreshTask != null) {
            refreshTask.cancel();
        }
        refreshTask = getServer().getScheduler().runTaskTimer(
                this, this::refreshOnline, 20L, effectPeriodSeconds * 20L);
        if (flushTask != null) {
            flushTask.cancel();
        }
        flushTask = getServer().getScheduler().runTaskTimerAsynchronously(
                this, this::flushStorage, 100L, 100L);
    }

    private void flushStorage() {
        try {
            storage.flush();
        } catch (RuntimeException ex) {
            getLogger().warning("Не удалось записать кредиты в SQLite: " + ex.getMessage());
        }
    }

    public void refreshOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            
            try {
                updateEffects(player);
                updateTab(player);
            } catch (RuntimeException ex) {
                getLogger().warning("Ошибка обновления кредита для " + player.getName()
                        + ": " + ex.getMessage());
            }
        }
    }

    public void updateEffects(Player player) {
        int credit = storage.getCredit(player.getUniqueId());
        int duration = effectPeriodSeconds * 20 + 40;

        Set<PotionEffectType> applied = appliedEffects.computeIfAbsent(
                player.getUniqueId(), key -> ConcurrentHashMap.newKeySet());
        Set<PotionEffectType> active = new java.util.HashSet<>();

        for (EffectRule rule : effectRules) {
            if (credit >= rule.threshold() && credit <= rule.maxCredit()) {
                player.addPotionEffect(new PotionEffect(
                        rule.type(), duration, rule.amplifier(), false, false, true));
                applied.add(rule.type());
                active.add(rule.type());
            }
        }

        
        
        
        applied.removeIf(type -> {
            if (active.contains(type)) {
                return false;
            }
            player.removePotionEffect(type);
            return true;
        });
    }

    public void updateTab(Player player) {
        if (!tabEnabled) {
            lastTabName.remove(player.getUniqueId());
            player.playerListName(Component.text(player.getName()));
            return;
        }
        int credit = storage.getCredit(player.getUniqueId());
        String format = replace(tabFormat,
                "{player}", player.getName(),
                "{credit}", String.valueOf(credit),
                "{credit_formatted}", formatCredit(credit));

        
        
        String previous = lastTabName.get(player.getUniqueId());
        if (format.equals(previous)) {
            return;
        }
        lastTabName.put(player.getUniqueId(), format);
        player.playerListName(color(format));
    }

                                                                      
    public void clearApplied(Player player) {
        appliedEffects.remove(player.getUniqueId());
    }

    
    
    

                                                      
    public void audit(String actor, UUID targetUuid, String targetName, int delta, int newCredit) {
        getLogger().info("[AUDIT] " + actor + " изменил кредит " + targetName + " (" + targetUuid + "): "
                + (delta >= 0 ? "+" : "") + delta + " → теперь " + newCredit);
    }

    
    
    

    public CreditStorage storage() {
        return storage;
    }

    public void ensurePlayer(Player player) {
        storage.ensure(player.getUniqueId(), player.getName());
    }

    public String tabSuffix() {
        return tabSuffix;
    }

    public Component color(String input) {
        return LEGACY.deserialize(input == null ? "" : input);
    }

    public String replace(String input, String... replacements) {
        if (input == null) {
            return "";
        }
        if (replacements == null) {
            return input;
        }
        String result = input;
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            result = result.replace(replacements[i], replacements[i + 1]);
        }
        return result;
    }

    public void message(CommandSender sender, String path, String... replacements) {
        String prefix = getConfig().getString("messages.prefix", "");
        String text = getConfig().getString(path, "");
        sender.sendMessage(color(prefix + replace(text, replacements)));
    }

    public void raw(CommandSender sender, String path, String... replacements) {
        String text = getConfig().getString(path, "");
        sender.sendMessage(color(replace(text, replacements)));
    }

    public String formatCredit(int credit) {
        if (credit >= 0) {
            return "+" + credit;
        }
        return String.valueOf(credit);
    }

    
    
    

                                            
    public int configReward(String event) {
        RewardRule rule = rewardRules.get(event);
        return rule == null ? 0 : rule.reward();
    }

                                                        
    public String rewardMessage(String event, String playerName, int reward) {
        RewardRule rule = rewardRules.get(event);
        if (rule == null || rule.message() == null || rule.message().isBlank()) {
            return null;
        }
        return rule.message().replace("{player}", playerName)
                .replace("{credit}", formatCredit(reward));
    }

    public boolean isAntiAltEnabled() { return antiAltEnabled; }
    public int getAntiAltMaxAccounts() { return antiAltMaxAccounts; }
    public int getAntiAltPenalty() { return antiAltPenalty; }

                                              
    private record EffectRule(PotionEffectType type, int threshold, int amplifier, int maxCredit) {
    }

                                  
    private record RewardRule(int reward, int cooldownSeconds, String message) {
    }
}
