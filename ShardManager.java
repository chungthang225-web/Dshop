package vn.dshop.manager;

import org.bukkit.configuration.file.YamlConfiguration;
import vn.dshop.DShop;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

public class ShardManager {

    private final File file;
    private final YamlConfiguration yml;

    public ShardManager(DShop plugin) {
        plugin.getDataFolder().mkdirs();
        file = new File(plugin.getDataFolder(), "shards.yml");
        yml  = YamlConfiguration.loadConfiguration(file);
    }

    public long get(UUID id)            { return yml.getLong(id.toString(), 0L); }
    public void set(UUID id, long v)    { yml.set(id.toString(), Math.max(0, v)); save(); }
    public void add(UUID id, long v)    { set(id, get(id) + v); }
    public boolean take(UUID id, long v){ if (get(id) < v) return false; set(id, get(id) - v); return true; }

    public synchronized void save() {
        try { yml.save(file); } catch (IOException e) { e.printStackTrace(); }
    }
}
