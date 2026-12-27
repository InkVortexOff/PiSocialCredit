package pi6.f1xal.ru;

import java.util.Locale;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

public final class PiSCPlaceholder extends PlaceholderExpansion {

    private final PiSocialCredit plugin;

    public PiSCPlaceholder(PiSocialCredit plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() {
        return "pcc";
    }

    @Override
    public String getAuthor() {
        return "f1xal";
    }

    @Override
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null || params == null) {
            return "";
        }
        int credit = plugin.storage().getCredit(player.getUniqueId());
        String lower = params.toLowerCase(Locale.ROOT);
        switch (lower) {
            case "credit":
                return String.valueOf(credit);
            case "credit_formatted":
                return plugin.formatCredit(credit);
            case "name":
            case "suffix": {
                String suffix = plugin.tabSuffix();
                if (suffix == null || suffix.isEmpty()) {
                    return "";
                }
                String playerName = player.getName();
                if (playerName == null) {
                    playerName = "";
                }
                return plugin.replace(suffix,
                        "{player}", playerName,
                        "{credit}", String.valueOf(credit),
                        "{credit_formatted}", plugin.formatCredit(credit));
            }
            default:
                return null;
        }
    }
}