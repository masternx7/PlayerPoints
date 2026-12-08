package org.black_ixx.playerpoints.dialogs;

import ai.resourcepack.dialogs.api.ClickContext;
import ai.resourcepack.dialogs.api.DialogContainer;
import ai.resourcepack.dialogs.api.DialogEngine;
import ai.resourcepack.dialogs.api.DialogEngineAPI;
import ai.resourcepack.dialogs.api.event.DialogCloseEvent;
import ai.resourcepack.dialogs.api.event.DialogOpenEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.manager.OrderManager;
import org.black_ixx.playerpoints.menus.BaseOrderMenu;
import org.black_ixx.playerpoints.menus.OrderCreateMenu;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class PointsOrderStudio implements Listener {

    private static final String ID = "menu2:pointsorder";
    private static final String SESSION = "ppo_session";
    private static final int CARDS = 45;
    private static final int FOCUS = CARDS;

    private final DialogEngineAPI dialogs;
    private final Map<UUID, Screen> screens = new ConcurrentHashMap<>();

    public PointsOrderStudio(PlayerPoints plugin) {
        this.dialogs = DialogEngine.api();
        for (int i = 0; i < CARDS; i++)
            this.register(plugin, "ppo_card_" + i, i);
        this.register(plugin, "ppo_focus", FOCUS);
        this.dialogs.registerAction(plugin, "playerpoints:orders", this::click);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private void register(PlayerPoints plugin, String name, int index) {
        this.dialogs.registerContainer(plugin, name, new DialogContainer() {
            @Override
            public Inventory inventory(Player player) {
                Screen screen = screens.get(player.getUniqueId());
                return screen == null ? null : screen.icons[index];
            }

            @Override
            public boolean mayTake(Player player, int slot, ItemStack item) {
                return false;
            }

            @Override
            public boolean mayPlace(Player player, int slot, ItemStack item) {
                return false;
            }
        });
    }

    public boolean openMenu(BaseOrderMenu menu, String page, int cards, Map<String, String> text,
                            int focus, int... actionSlots) {
        Player player = menu.getPlayer();
        if (!this.canShow(player, page))
            return false;
        Screen screen = new Screen(menu.getOrderManager(), menu, null, null);
        Inventory source = menu.getInventory();
        text.forEach((key, value) -> screen.values.put(key, this.dialogs.escape(ChatColor.stripColor(value))));
        screen.values.put("ppo_grid", cards == 0 ? "EMPTY" : "ITEMS");
        for (int i = 0; i < CARDS; i++) {
            ItemStack item = i < cards ? source.getItem(i) : null;
            screen.icons[i] = this.icon(item);
            screen.values.put("ppo_card_" + i, item == null ? "EMPTY" : "ITEM");
            if (item != null)
                screen.slots.add(i);
        }
        if (focus >= 0)
            screen.icons[FOCUS] = this.icon(source.getItem(focus));
        for (int slot : actionSlots) {
            ItemStack item = source.getItem(slot);
            screen.values.put("ppo_show_" + slot, Boolean.toString(item != null));
            if (item != null) {
                screen.slots.add(slot);
                screen.values.put("ppo_tip_" + slot, tooltip(item));
                screen.values.put("ppo_label_" + slot, this.dialogs.escape(title(item)));
            }
        }
        return this.show(player, page, screen);
    }

    public boolean openConfirm(Player player, OrderManager manager, Map<String, String> values,
                               Runnable confirm, Runnable back) {
        if (!this.canShow(player, "page_6"))
            return false;
        Screen screen = new Screen(manager, null, confirm, back);
        values.forEach((key, value) -> screen.values.put(key, this.dialogs.escape(ChatColor.stripColor(value))));
        return this.show(player, "page_6", screen);
    }

    private boolean canShow(Player player, String page) {
        return DialogEngine.isEnabled() && player.isOnline() && player.hasPermission("playerpoints.order")
                && this.dialogs.canOpen(player, ID) && this.dialogs.hasPage(ID, page);
    }

    private boolean show(Player player, String page, Screen screen) {
        if (player.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING)
            player.closeInventory();
        UUID playerId = player.getUniqueId();
        Screen before = this.screens.put(playerId, screen);
        if (this.dialogs.openPage(player, ID, page, java.util.Collections.singletonMap(SESSION, screen.token)))
            return true;
        if (before == null)
            this.screens.remove(playerId, screen);
        else
            this.screens.replace(playerId, screen, before);
        return false;
    }

    public void close(Player player) {
        if (this.screens.remove(player.getUniqueId()) != null && DialogEngine.isEnabled())
            this.dialogs.close(player);
    }

    @EventHandler(ignoreCancelled = true)
    public void onOpen(DialogOpenEvent event) {
        if (!ID.equals(event.getDialogId()))
            return;
        Player player = event.getPlayer();
        Screen screen = this.screens.get(player.getUniqueId());
        if (screen == null || !screen.token.equals(event.values().get(SESSION))
                || !player.hasPermission("playerpoints.order") || !screen.manager.isAvailable()) {
            event.setCancelled(true);
            return;
        }
        event.values().putAll(screen.values);
    }

    @EventHandler
    public void onClose(DialogCloseEvent event) {
        if (!ID.equals(event.getDialogId()))
            return;
        UUID playerId = event.getPlayer().getUniqueId();
        Screen screen = this.screens.get(playerId);
        if (screen != null && screen.token.equals(event.getValues().get(SESSION)))
            this.screens.remove(playerId, screen);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        this.screens.remove(event.getPlayer().getUniqueId());
    }

    private void click(ClickContext context, String action) {
        Player player = context.viewer();
        Screen screen = this.screens.get(player.getUniqueId());
        if (!ID.equals(context.dialogId()) || screen == null || !screen.token.equals(context.get(SESSION))
                || !player.hasPermission("playerpoints.order") || !screen.manager.isAvailable())
            return;

        if ("close".equals(action)) {
            context.close();
            return;
        }
        if (screen.menu == null) {
            Runnable callback = "confirm".equals(action) ? screen.confirm : "back".equals(action) ? screen.back : null;
            if (callback != null && this.screens.remove(player.getUniqueId(), screen)) {
                context.close();
                callback.run();
            }
            return;
        }

        try {
            int slot = Integer.parseInt(action);
            if (!screen.slots.contains(slot))
                return;
            // The numeric entry form is native Paper. A pending drawn-dialog
            // close would otherwise close that form as soon as it opens.
            if (screen.menu instanceof OrderCreateMenu && (slot == 11 || slot == 15))
                context.close();
            screen.menu.handleSlot(slot);
        } catch (NumberFormatException ignored) {
            // Commands outside the current screen cannot select a menu slot.
        }
    }

    private Inventory icon(ItemStack item) {
        if (item == null)
            return null;
        Inventory inventory = Bukkit.createInventory(null, 9);
        inventory.setItem(0, item.clone());
        return inventory;
    }

    private static String title(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        return meta == null || !meta.hasDisplayName() ? item.getType().name() : ChatColor.stripColor(meta.getDisplayName());
    }

    private static String tooltip(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return title(item);
        StringBuilder text = new StringBuilder(meta.hasDisplayName() ? meta.getDisplayName() : title(item));
        List<String> lore = meta.getLore();
        if (lore != null)
            for (String line : lore)
                text.append('\n').append(line);
        return text.toString();
    }

    private static final class Screen {
        final String token = UUID.randomUUID().toString();
        final OrderManager manager;
        final BaseOrderMenu menu;
        final Runnable confirm;
        final Runnable back;
        final Map<String, String> values = new HashMap<>();
        final Set<Integer> slots = new HashSet<>();
        final Inventory[] icons = new Inventory[CARDS + 1];

        Screen(OrderManager manager, BaseOrderMenu menu, Runnable confirm, Runnable back) {
            this.manager = manager;
            this.menu = menu;
            this.confirm = confirm;
            this.back = back;
        }
    }
}
