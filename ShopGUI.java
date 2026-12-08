package vn.dshop.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import vn.dshop.DShop;
import vn.dshop.model.ShopItem;

import java.util.*;

import static vn.dshop.DShop.c;
import static vn.dshop.DShop.fmt;

public class ShopGUI implements Listener {

    private final DShop plugin;

    // ── Category cache ────────────────────────────────────────────────────────
    private record CatMeta(String id, String name, String lore, Material icon, int slot, String title) {}
    private final List<CatMeta>              catMetas  = new ArrayList<>();
    private final Map<String, List<ShopItem>> catItems  = new LinkedHashMap<>();

    // ── Holders ───────────────────────────────────────────────────────────────
    private static class MainHolder implements InventoryHolder {
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    private static class CatHolder implements InventoryHolder {
        String catId;
        int page, totalPages;
        final Map<Integer, ShopItem> slotMap = new HashMap<>();
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    // ── Colours matching DonutSMP category names ──────────────────────────────
    private static final Map<String, String> CAT_COLOUR = Map.of(
        "nether",  "&c",
        "gear",    "&b",
        "food",    "&6",
        "shards",  "&d",
        "blocks",  "&e"
    );

    public ShopGUI(DShop plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        catMetas.clear();
        catItems.clear();
        ConfigurationSection menu = plugin.getConfig().getConfigurationSection("menu.categories");
        ConfigurationSection cats = plugin.getConfig().getConfigurationSection("categories");
        if (menu == null || cats == null) return;

        for (String id : menu.getKeys(false)) {
            ConfigurationSection ms = menu.getConfigurationSection(id);
            if (ms == null) continue;
            String name  = ms.getString("name", id.toUpperCase());
            String lore  = ms.getString("lore", "Click to view the " + id + " shop");
            Material icon = parseMat(ms.getString("icon", "STONE"));
            int slot     = ms.getInt("slot", 13);
            ConfigurationSection cs = cats.getConfigurationSection(id);
            String title = cs != null ? cs.getString("title", name) : name;
            catMetas.add(new CatMeta(id, name, lore, icon, slot, title));

            // Parse items
            if (cs == null) continue;
            List<ShopItem> items = new ArrayList<>();
            for (Map<?, ?> m : cs.getMapList("items")) {
                Material mat = parseMat(str(m, "material"));
                if (mat == null) continue;
                EntityType ent = null;
                if (!str(m, "entity").isEmpty()) {
                    try { ent = EntityType.valueOf(str(m, "entity").toUpperCase()); }
                    catch (Exception ignored) {}
                }
                int    amt    = num(m, "amount",    1);
                double buy    = dbl(m, "price-buy", -1);
                double sell   = dbl(m, "price-sell",-1);
                boolean shard = "shards".equalsIgnoreCase(str(m, "currency"));
                String cname  = str(m, "name").isEmpty() ? null : str(m, "name");
                items.add(new ShopItem(mat, ent, amt, buy, sell, shard, cname));
            }
            catItems.put(id, items);
        }
    }

    // ── MAIN MENU ─────────────────────────────────────────────────────────────
    // Giong DonutSMP:
    //   - 27 slots (3 hang)
    //   - Hang 0 (0-8):  black glass
    //   - Hang 1 (9-17): black glass + category icons o cac slot chi dinh
    //   - Hang 2 (18-26): black glass + shard bal o slot 26
    //   - Title "SHOP" (khong mau = trang)

    public void openMain(Player p) {
        MainHolder h = new MainHolder();
        h.inv = Bukkit.createInventory(h, 27, c("&0SHOP"));

        // Tat ca la black glass truoc
        ItemStack bg = blackGlass();
        for (int i = 0; i < 27; i++) h.inv.setItem(i, bg);

        // Category icons o hang 1 (slot 9-17)
        for (CatMeta cm : catMetas) {
            int slot = cm.slot(); // phai nam trong 9-17
            if (slot < 0 || slot > 26) continue;

            String colour = CAT_COLOUR.getOrDefault(cm.id(), "&f");
            ItemStack icon = new ItemStack(cm.icon());
            ItemMeta  meta = icon.getItemMeta();
            meta.displayName(c(colour + cm.name()));
            meta.lore(List.of(
                c("&8" + cm.lore())
            ));
            icon.setItemMeta(meta);
            h.inv.setItem(slot, icon);
        }

        // Shard bal slot 26 (goc phai hang 2)
        h.inv.setItem(26, shardBal(p));

        p.openInventory(h.inv);
    }

    // ── CATEGORY MENU ─────────────────────────────────────────────────────────
    // Giong DonutSMP:
    //   - 54 slots (6 hang)
    //   - Hang 0-4 (0-44): items (5*9 = 45 slot)
    //   - Hang 5 (45-53):  black glass nav bar
    //     45 = Back (arrow)
    //     49 = info
    //     47 = prev page
    //     51 = next page
    //     53 = shard bal

    public void openCategory(Player p, String id, int page) {
        CatMeta cm = catMetas.stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
        if (cm == null) return;
        List<ShopItem> all = catItems.getOrDefault(id, List.of());

        int pageSize   = 45;
        int totalPages = Math.max(1, (int) Math.ceil(all.size() / (double) pageSize));
        page = Math.max(0, Math.min(page, totalPages - 1));

        String colour = CAT_COLOUR.getOrDefault(id, "&f");

        CatHolder h = new CatHolder();
        h.catId = id; h.page = page; h.totalPages = totalPages;

        String titleStr = "&0" + cm.title()
            + (totalPages > 1 ? " &8[" + (page+1) + "/" + totalPages + "]" : "");
        h.inv = Bukkit.createInventory(h, 54, c(titleStr));

        // Items hang 0-4
        int start = page * pageSize;
        for (int i = start, slot = 0; i < all.size() && slot < 45; i++, slot++) {
            ShopItem si = all.get(i);
            h.inv.setItem(slot, buildDisplay(si, colour));
            h.slotMap.put(slot, si);
        }

        // Nav bar hang 5
        ItemStack bg = blackGlass();
        for (int i = 45; i < 54; i++) h.inv.setItem(i, bg);

        // Back
        h.inv.setItem(45, named(Material.ARROW, "&cBack"));

        // Prev / Next
        if (page > 0)
            h.inv.setItem(47, named(Material.SPECTRAL_ARROW, "&eTrang truoc &8<<"));
        if (page < totalPages - 1)
            h.inv.setItem(51, named(Material.SPECTRAL_ARROW, "&eTrang sau &8>>"));

        // Info center
        ItemStack info = named(Material.PAPER, "&7Huong dan");
        ItemMeta im = info.getItemMeta();
        im.lore(List.of(
            c("&eClick Trai &7: Mua"),
            c("&eClick Phai &7: Ban")
        ));
        info.setItemMeta(im);
        h.inv.setItem(49, info);

        // Shard balance
        h.inv.setItem(53, shardBal(p));

        p.openInventory(h.inv);
    }

    // ── Build display item ────────────────────────────────────────────────────
    private ItemStack buildDisplay(ShopItem si, String colour) {
        ItemStack it = new ItemStack(si.material());
        ItemMeta  meta = it.getItemMeta();

        // displayName
        if (si.customName() != null && !si.customName().isEmpty()) {
            meta.displayName(c(si.customName()));
        } else if (si.isSpawner()) {
            meta.displayName(c(colour + friendlyEnt(si.entity()) + " Spawner"));
        }
        // else: keep default name (no italic via Paper default = italic on, fix below)

        // Spawner state
        if (si.isSpawner() && meta instanceof BlockStateMeta bsm) {
            CreatureSpawner cs = (CreatureSpawner) bsm.getBlockState();
            cs.setSpawnedType(si.entity());
            bsm.setBlockState(cs);
            meta = bsm;
        }

        // Lore
        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        if (si.canBuy()) {
            String priceStr = si.shardCurrency()
                ? colour + fmt(si.priceBuy()) + " shards"
                : "&a$" + fmt(si.priceBuy());
            lore.add(c("&7Mua &8[&f" + si.amount() + "x&8] &7: " + priceStr));
        }
        if (si.canSell()) {
            lore.add(c("&7Ban &8[&f" + si.amount() + "x&8] &7: &c$" + fmt(si.priceSell())));
        }
        lore.add(Component.empty());
        if (si.canBuy())  lore.add(c("&eClick Trai &7de mua"));
        if (si.canSell()) lore.add(c("&eClick Phai &7de ban"));
        meta.lore(lore);

        it.setItemMeta(meta);
        return it;
    }

    // ── Events ────────────────────────────────────────────────────────────────
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top = e.getInventory();

        if (top.getHolder() instanceof MainHolder) {
            e.setCancelled(true);
            if (e.getClickedInventory() != top) return;
            int s = e.getRawSlot();
            for (CatMeta cm : catMetas) {
                if (cm.slot() == s) { openCategory(p, cm.id(), 0); return; }
            }
            return;
        }

        if (top.getHolder() instanceof CatHolder h) {
            e.setCancelled(true);
            if (e.getClickedInventory() != top) return;
            int s = e.getRawSlot();
            if (s == 45) { openMain(p); return; }
            if (s == 47 && h.page > 0)                  { openCategory(p, h.catId, h.page - 1); return; }
            if (s == 51 && h.page < h.totalPages - 1)   { openCategory(p, h.catId, h.page + 1); return; }
            if (s >= 45) return;

            ShopItem si = h.slotMap.get(s);
            if (si == null) return;

            ClickType ct = e.getClick();
            if (ct == ClickType.LEFT || ct == ClickType.SHIFT_LEFT)  doBuy(p, si, h.catId, h.page);
            if (ct == ClickType.RIGHT || ct == ClickType.SHIFT_RIGHT) doSell(p, si, h.catId, h.page);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof MainHolder
         || e.getInventory().getHolder() instanceof CatHolder)
            e.setCancelled(true);
    }

    // ── Buy / Sell ────────────────────────────────────────────────────────────
    private void doBuy(Player p, ShopItem si, String catId, int page) {
        if (!si.canBuy()) return;
        String prefix = plugin.cfg("messages.prefix");

        if (si.shardCurrency()) {
            long cost = (long) si.priceBuy();
            if (!plugin.getShards().take(p.getUniqueId(), cost)) {
                p.sendMessage(c(prefix + plugin.cfg("messages.no-shards")
                    .replace("{price}", fmt(cost))));
                return;
            }
        } else {
            if (plugin.getEconomy() == null) { p.sendMessage(c(prefix + plugin.cfg("messages.no-vault"))); return; }
            if (!plugin.getEconomy().has(p, si.priceBuy())) {
                p.sendMessage(c(prefix + plugin.cfg("messages.no-money")
                    .replace("{price}", "$" + fmt(si.priceBuy()))));
                return;
            }
            plugin.getEconomy().withdrawPlayer(p, si.priceBuy());
        }

        giveItems(p, si);
        String price = si.shardCurrency()
            ? fmt(si.priceBuy()) + " shards" : "$" + fmt(si.priceBuy());
        p.sendMessage(c(prefix + plugin.cfg("messages.bought")
            .replace("{name}", displayName(si)).replace("{price}", price)));
        openCategory(p, catId, page); // refresh (cap nhat shard bal)
    }

    private void doSell(Player p, ShopItem si, String catId, int page) {
        if (!si.canSell()) return;
        String prefix = plugin.cfg("messages.prefix");
        if (plugin.getEconomy() == null) { p.sendMessage(c(prefix + plugin.cfg("messages.no-vault"))); return; }

        int found = countInv(p, si.material());
        if (found == 0) { p.sendMessage(c(prefix + plugin.cfg("messages.no-item"))); return; }
        if (found < si.amount()) { p.sendMessage(c(prefix + plugin.cfg("messages.not-enough"))); return; }

        removeFromInv(p, si.material(), si.amount());
        plugin.getEconomy().depositPlayer(p, si.priceSell());
        p.sendMessage(c(prefix + plugin.cfg("messages.sold")
            .replace("{name}", si.amount() + "x " + friendlyMat(si.material()))
            .replace("{price}", "$" + fmt(si.priceSell()))));
        openCategory(p, catId, page);
    }

    // ── Item helpers ──────────────────────────────────────────────────────────
    private void giveItems(Player p, ShopItem si) {
        int left = si.amount(), max = si.material().getMaxStackSize();
        while (left > 0) {
            ItemStack part = buildActual(si, Math.min(left, max));
            left -= part.getAmount();
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                Map<Integer, ItemStack> rest = p.getInventory().addItem(part);
                for (ItemStack r : rest.values()) {
                    p.getWorld().dropItemNaturally(p.getLocation(), r);
                    p.sendMessage(c(plugin.cfg("messages.prefix") + plugin.cfg("messages.full-inv")));
                }
            });
        }
    }

    private ItemStack buildActual(ShopItem si, int amount) {
        ItemStack it = new ItemStack(si.material(), Math.max(1, amount));
        ItemMeta meta = it.getItemMeta();
        if (si.customName() != null && !si.customName().isEmpty())
            meta.displayName(c(si.customName()));
        else if (si.isSpawner())
            meta.displayName(c(friendlyEnt(si.entity()) + " Spawner"));
        if (si.isSpawner() && meta instanceof BlockStateMeta bsm) {
            CreatureSpawner cs = (CreatureSpawner) bsm.getBlockState();
            cs.setSpawnedType(si.entity());
            bsm.setBlockState(cs);
            meta = bsm;
        }
        it.setItemMeta(meta);
        return it;
    }

    private int countInv(Player p, Material m) {
        int c = 0;
        for (ItemStack i : p.getInventory().getContents())
            if (i != null && i.getType() == m) c += i.getAmount();
        return c;
    }

    private void removeFromInv(Player p, Material m, int amount) {
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length && amount > 0; i++) {
            ItemStack it = contents[i];
            if (it == null || it.getType() != m) continue;
            if (it.getAmount() <= amount) { amount -= it.getAmount(); p.getInventory().setItem(i, null); }
            else { it.setAmount(it.getAmount() - amount); amount = 0; }
        }
    }

    // ── UI helpers ────────────────────────────────────────────────────────────
    private ItemStack blackGlass() {
        ItemStack g = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta m = g.getItemMeta();
        m.displayName(Component.empty());
        g.setItemMeta(m);
        return g;
    }

    private ItemStack named(Material mat, String name) {
        ItemStack it = new ItemStack(mat);
        ItemMeta m = it.getItemMeta();
        m.displayName(c(name));
        it.setItemMeta(m);
        return it;
    }

    private ItemStack shardBal(Player p) {
        long bal = plugin.getShards().get(p.getUniqueId());
        ItemStack it = new ItemStack(Material.AMETHYST_SHARD);
        ItemMeta m = it.getItemMeta();
        m.displayName(c("&dShards: &f" + fmt(bal)));
        it.setItemMeta(m);
        return it;
    }

    // ── Parse helpers ─────────────────────────────────────────────────────────
    private static Material parseMat(String s) {
        if (s == null || s.isBlank()) return Material.STONE;
        Material m = Material.matchMaterial(s.toUpperCase());
        return m == null ? Material.STONE : m;
    }

    private static String str(Map<?, ?> m, String k)    { Object v = m.get(k); return v == null ? "" : v.toString(); }
    private static int    num(Map<?, ?> m, String k, int d) { try { return ((Number) Objects.requireNonNull(m.get(k))).intValue(); } catch (Exception e) { return d; } }
    private static double dbl(Map<?, ?> m, String k, double d) { try { return ((Number) Objects.requireNonNull(m.get(k))).doubleValue(); } catch (Exception e) { return d; } }

    private static String friendlyEnt(EntityType e) {
        if (e == null) return "Unknown";
        return Arrays.stream(e.name().split("_"))
            .map(w -> Character.toUpperCase(w.charAt(0)) + w.substring(1).toLowerCase())
            .reduce("", (a, b) -> a.isEmpty() ? b : a + " " + b);
    }

    private static String friendlyMat(Material m) {
        return Arrays.stream(m.name().split("_"))
            .map(w -> Character.toUpperCase(w.charAt(0)) + w.substring(1).toLowerCase())
            .reduce("", (a, b) -> a.isEmpty() ? b : a + " " + b);
    }

    private static String displayName(ShopItem si) {
        if (si.customName() != null && !si.customName().isEmpty())
            return si.customName().replaceAll("&[0-9a-fk-orA-FK-OR]", "");
        if (si.isSpawner()) return friendlyEnt(si.entity()) + " Spawner";
        return si.amount() + "x " + friendlyMat(si.material());
    }
}
