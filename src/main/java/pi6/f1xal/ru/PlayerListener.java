package pi6.f1xal.ru;

import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PlayerListener implements Listener {

    private final PiSocialCredit plugin;

                                                                
    private final Map<String, Integer> accountsByIp = new HashMap<>();

    public PlayerListener(PiSocialCredit plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.ensurePlayer(player);

        
        int joinReward = plugin.configReward("join");
        if (joinReward != 0) {
            plugin.storage().addCredit(player.getUniqueId(), player.getName(), joinReward);
            plugin.audit("SYSTEM", player.getUniqueId(), player.getName(), joinReward,
                    plugin.storage().getCredit(player.getUniqueId()));
            String msg = plugin.rewardMessage("join", player.getName(), joinReward);
            if (msg != null) {
                player.sendMessage(plugin.color(msg));
            }
        }

        
        checkAntiAlt(player);

        plugin.updateEffects(player);
        plugin.updateTab(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.clearApplied(event.getPlayer());
    }

                                                                                      
    private void checkAntiAlt(Player player) {
        if (!plugin.isAntiAltEnabled()) {
            return;
        }
        if (player.hasPermission("pisc.antialt.bypass")) {
            return;
        }
        InetSocketAddress address = player.getAddress();
        if (address == null) {
            return;
        }
        String ip = address.getAddress().getHostAddress();
        int count = accountsByIp.merge(ip, 1, Integer::sum);

        int max = plugin.getAntiAltMaxAccounts();
        if (count > max) {
            int penalty = plugin.getAntiAltPenalty();
            if (penalty != 0) {
                plugin.storage().addCredit(player.getUniqueId(), player.getName(), penalty);
                player.sendMessage(plugin.color("&cШтраф за мультиаккаунт: &e" + penalty + "&c кредита."));
            }

            
            String notify = plugin.getConfig().getString("anti-alt.notify-message",
                    "&c[PiSC] Обнаружен мультиаккаунт: &e{name}&c с IP &e{ip}&c (всего аккаунтов: {count})");
            notify = notify.replace("{name}", player.getName())
                    .replace("{ip}", ip)
                    .replace("{count}", String.valueOf(count));
            String perm = plugin.getConfig().getString("anti-alt.notify-permission", "pisc.antialt");
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.hasPermission(perm)) {
                    online.sendMessage(plugin.color(notify));
                }
            }
            plugin.getLogger().warning("[ANTI-ALT] " + player.getName() + " / " + ip
                    + " — аккаунтов с IP: " + count + ", штраф: " + penalty);
        }
    }
}