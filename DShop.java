package vn.dshop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import vn.dshop.gui.ShopGUI;
import vn.dshop.manager.ShardManager;

public class DShop extends JavaPlugin {

    private static DShop instance;
    private Economy economy;
    private ShardManager shardManager;
    private ShopGUI shopGUI;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        // Hook Vault
        if (getServer().getPluginManager().getPlugin("Vault") != null) {
            RegisteredServiceProvider<Economy> rsp =
                getServer().getServicesManager().getRegistration(Economy.class);
            if (rsp != null) economy = rsp.getProvider();
        }
        if (economy == null)
            getLogger().warning("Khong tim thay Vault Economy!");

        shardManager = new ShardManager(this);
        shopGUI = new ShopGUI(this);
        getServer().getPluginManager().registerEvents(shopGUI, this);

        // Shard earn task
        if (getConfig().getBoolean("shard-earn.enabled", true)) {
            int min  = getConfig().getInt("shard-earn.interval-minutes", 5);
            long amt = getConfig().getLong("shard-earn.amount", 1);
            long t   = min * 60L * 20L;
            Bukkit.getScheduler().runTaskTimer(this, () -> {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    shardManager.add(p.getUniqueId(), amt);
                    p.sendMessage(c(cfg("messages.prefix")
                        + cfg("messages.shard-earn").replace("{amount}", String.valueOf(amt))));
                }
            }, t, t);
        }

        getLogger().info("DShop enabled! Paper 1.21.10");
    }

    @Override
    public void onDisable() {
        if (shardManager != null) shardManager.save();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        switch (cmd.getName().toLowerCase()) {

            case "dshop" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage("Chi dung in-game!"); return true; }
                if (args.length > 0 && args[0].equalsIgnoreCase("reload")
                        && sender.hasPermission("dshop.admin")) {
                    reloadConfig();
                    shopGUI.reload();
                    sender.sendMessage(c(cfg("messages.prefix") + "&aReload thanh cong!"));
                    return true;
                }
                shopGUI.openMain(p);
                return true;
            }

            case "dshards" -> {
                if (args.length == 0) {
                    if (sender instanceof Player p)
                        p.sendMessage(c(cfg("messages.prefix")
                            + "&dShards: &f" + shardManager.get(p.getUniqueId())));
                    return true;
                }
                if (!sender.hasPermission("dshop.admin") || args.length < 3) {
                    sender.sendMessage("/dshards <give|take|set> <player> <so>");
                    return true;
                }
                @SuppressWarnings("deprecation")
                OfflinePlayer t = Bukkit.getOfflinePlayer(args[1]);
                long n;
                try { n = Long.parseLong(args[2]); }
                catch (NumberFormatException e) { sender.sendMessage("So khong hop le!"); return true; }
                switch (args[0].toLowerCase()) {
                    case "give" -> shardManager.add(t.getUniqueId(), n);
                    case "take" -> shardManager.take(t.getUniqueId(), n);
                    case "set"  -> shardManager.set(t.getUniqueId(), n);
                    default -> { sender.sendMessage("/dshards <give|take|set> <player> <so>"); return true; }
                }
                sender.sendMessage(c(cfg("messages.prefix")
                    + "&aCap nhat " + t.getName() + " = &f" + shardManager.get(t.getUniqueId()) + " shards"));
                return true;
            }
        }
        return false;
    }

    // ── Statics ───────────────────────────────────────────────────────────────

    public static DShop get() { return instance; }
    public Economy getEconomy() { return economy; }
    public ShardManager getShards() { return shardManager; }

    public String cfg(String path) { return getConfig().getString(path, ""); }

    public static Component c(String s) {
        return LegacyComponentSerializer.legacyAmpersand()
            .deserialize(s).decoration(TextDecoration.ITALIC, false);
    }

    public static String fmt(double d) {
        return d == Math.floor(d) ? String.format("%,.0f", d) : String.format("%,.2f", d);
    }
}
