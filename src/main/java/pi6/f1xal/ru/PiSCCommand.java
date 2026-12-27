package pi6.f1xal.ru;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class PiSCCommand implements CommandExecutor, TabCompleter {

    private final PiSocialCredit plugin;

    public PiSCCommand(PiSocialCredit plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("pisc.use")) {
            plugin.message(sender, "messages.no-permission");
            return true;
        }

        if (args.length == 0) {
            if (sender instanceof Player player) {
                plugin.message(player, "messages.credit-self", "{credit}", String.valueOf(plugin.storage().getCredit(player.getUniqueId())));
            } else {
                plugin.message(sender, "messages.usage-root");
            }
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        if (sub.equals("add")) {
            if (!sender.hasPermission("pisc.admin")) {
                plugin.message(sender, "messages.no-permission");
                return true;
            }
            if (args.length != 3) {
                plugin.message(sender, "messages.usage-add");
                return true;
            }
            Integer amount = parseInt(args[2]);
            if (amount == null) {
                plugin.message(sender, "messages.invalid-number");
                return true;
            }
            UUID uuid = resolve(args[1]);
            if (uuid == null) {
                plugin.message(sender, "messages.unknown-player");
                return true;
            }
            String name = plugin.storage().getName(uuid);
            if (name == null) {
                name = args[1];
            }
            plugin.storage().addCredit(uuid, name, amount);
            refresh(uuid);
            int newCredit = plugin.storage().getCredit(uuid);
            plugin.audit(actorName(sender), uuid, name, amount, newCredit);
            plugin.message(sender, "messages.added",
                    "{amount}", String.valueOf(amount),
                    "{target}", name,
                    "{credit}", String.valueOf(newCredit));
            return true;
        }

        if (sub.equals("remove")) {
            if (!sender.hasPermission("pisc.admin")) {
                plugin.message(sender, "messages.no-permission");
                return true;
            }
            if (args.length != 3) {
                plugin.message(sender, "messages.usage-remove");
                return true;
            }
            Integer amount = parseInt(args[2]);
            if (amount == null) {
                plugin.message(sender, "messages.invalid-number");
                return true;
            }
            
            
            long magnitude = Math.abs((long) amount);
            if (magnitude > Integer.MAX_VALUE - 1) {
                plugin.message(sender, "messages.invalid-number");
                return true;
            }
            amount = (int) -magnitude;
            UUID uuid = resolve(args[1]);
            if (uuid == null) {
                plugin.message(sender, "messages.unknown-player");
                return true;
            }
            String name = plugin.storage().getName(uuid);
            if (name == null) {
                name = args[1];
            }
            plugin.storage().addCredit(uuid, name, -amount);
            refresh(uuid);
            int newCredit = plugin.storage().getCredit(uuid);
            plugin.audit(actorName(sender), uuid, name, -amount, newCredit);
            plugin.message(sender, "messages.removed",
                    "{amount}", String.valueOf(amount),
                    "{target}", name,
                    "{credit}", String.valueOf(newCredit));
            return true;
        }

        if (sub.equals("score")) {
            if (!sender.hasPermission("pisc.score")) {
                plugin.message(sender, "messages.no-permission");
                return true;
            }
            plugin.message(sender, "messages.score-header");
            sendTop(sender, plugin.storage().topPositive(10), "messages.score-positive");
            sendTop(sender, plugin.storage().topNegative(10), "messages.score-negative");
            return true;
        }

        if (sub.equals("reload")) {
            if (!sender.hasPermission("pisc.admin")) {
                plugin.message(sender, "messages.no-permission");
                return true;
            }
            plugin.reloadPlugin();
            plugin.message(sender, "messages.reloaded");
            return true;
        }

        if (sub.equals("help")) {
            plugin.message(sender, "messages.usage-root");
            return true;
        }

        if (!sender.hasPermission("pisc.check")) {
            plugin.message(sender, "messages.no-permission");
            return true;
        }
        UUID uuid = resolve(args[0]);
        if (uuid == null) {
            plugin.message(sender, "messages.unknown-player");
            return true;
        }
        String name = plugin.storage().getName(uuid);
        if (name == null) {
            name = args[0];
        }
        int credit = plugin.storage().getCredit(uuid);
        if (sender instanceof Player player && player.getUniqueId().equals(uuid)) {
            plugin.message(sender, "messages.credit-self", "{credit}", String.valueOf(credit));
        } else {
            plugin.message(sender, "messages.credit-other",
                    "{target}", name,
                    "{credit}", String.valueOf(credit));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("pisc.use")) {
            return List.of();
        }
        if (args.length == 1) {
            
            
            List<String> options = new ArrayList<>();
            if (sender.hasPermission("pisc.admin")) {
                options.add("add");
                options.add("remove");
                options.add("reload");
            }
            if (sender.hasPermission("pisc.score")) {
                options.add("score");
            }
            options.add("help");
            if (sender.hasPermission("pisc.check")) {
                options.addAll(playerNames());
            }
            return filter(options, args[0]);
        }
        if (args.length == 2 && sender.hasPermission("pisc.admin")
                && (args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("remove"))) {
            return filter(playerNames(), args[1]);
        }
        if (args.length == 3 && sender.hasPermission("pisc.admin")
                && (args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("remove"))) {
            return filter(Arrays.asList("1", "5", "10", "50", "100"), args[2]);
        }
        return List.of();
    }

    private void sendTop(CommandSender sender, List<CreditStorage.CreditEntry> entries, String headerPath) {
        plugin.raw(sender, headerPath);
        if (entries.isEmpty()) {
            plugin.raw(sender, "messages.score-empty");
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            CreditStorage.CreditEntry entry = entries.get(i);
            plugin.raw(sender, "messages.score-entry",
                    "{place}", String.valueOf(i + 1),
                    "{player}", entry.name(),
                    "{credit}", String.valueOf(entry.credit()));
        }
    }

    private void refresh(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) {
            plugin.updateEffects(player);
            plugin.updateTab(player);
        }
    }

    private String actorName(CommandSender sender) {
        return sender instanceof Player player ? player.getName() : "CONSOLE";
    }

    private UUID resolve(String name) {
        UUID stored = plugin.storage().findByName(name);
        if (stored != null) {
            return stored;
        }
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online.getUniqueId();
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayer(name);
        if (offline.hasPlayedBefore() || offline.isOnline()) {
            return offline.getUniqueId();
        }
        return null;
    }

    private Integer parseInt(String input) {
        try {
            return Integer.parseInt(input);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private List<String> playerNames() {
        List<String> names = new ArrayList<>(plugin.storage().names());
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!names.contains(player.getName())) {
                names.add(player.getName());
            }
        }
        return names;
    }

    private List<String> filter(List<String> input, String token) {
        List<String> result = new ArrayList<>();
        String lower = token.toLowerCase(Locale.ROOT);
        for (String value : input) {
            if (value.toLowerCase(Locale.ROOT).startsWith(lower)) {
                result.add(value);
            }
        }
        return result;
    }
}