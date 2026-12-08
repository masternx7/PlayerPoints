package org.black_ixx.playerpoints.menus;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.dialogs.PointsOrderStudio;
import org.black_ixx.playerpoints.manager.LocaleManager;
import org.black_ixx.playerpoints.manager.OrderManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public abstract class BaseOrderMenu implements InventoryHolder {

    protected final OrderManager orderManager;
    protected final Player player;
    protected final LocaleManager localeManager;
    protected Inventory inventory;

    protected BaseOrderMenu(OrderManager orderManager, Player player) {
        this.orderManager = orderManager;
        this.player = player;
        this.localeManager = orderManager.getLocaleManager();
    }

    public abstract void open();

    public final void handleClick(InventoryClickEvent event) {
        this.handleSlot(event.getSlot());
    }

    public abstract void handleSlot(int slot);

    public OrderManager getOrderManager() {
        return this.orderManager;
    }

    public Player getPlayer() {
        return this.player;
    }

    @Override
    public Inventory getInventory() {
        return this.inventory;
    }

    protected void createInventory(int size, String title) {
        this.inventory = Bukkit.createInventory(this, size, title);
    }

    protected void present(String page, int cards, Map<String, String> values, int focus, int... controls) {
        PointsOrderStudio studio = PlayerPoints.getInstance().getOrderStudio();
        if (studio != null) {
            if (studio.openMenu(this, page, cards, values, focus, controls))
                return;
            studio.close(this.player);
        }
        this.player.openInventory(this.inventory);
    }

    protected ItemStack item(Material material, String name, String... lore) {
        return this.item(material, name, lore.length == 0 ? Collections.emptyList() : Arrays.asList(lore));
    }

    protected ItemStack item(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (name != null)
                meta.setDisplayName(name);
            if (lore != null && !lore.isEmpty())
                meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

}
