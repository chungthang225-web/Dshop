package vn.dshop.model;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;

public record ShopItem(
    Material material,
    EntityType entity,
    int amount,
    double priceBuy,
    double priceSell,
    boolean shardCurrency,
    String customName
) {
    public boolean canBuy()    { return priceBuy  > 0; }
    public boolean canSell()   { return priceSell > 0 && !shardCurrency; }
    public boolean isSpawner() { return entity != null; }
}
