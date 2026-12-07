package cc.social.gui;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * Makes every CCSocial menu inert. EVERY click while a CCSocial menu is the top inventory is cancelled, whichever inventory it
 * lands in and whatever its type (shift-click, number-key swap, offhand swap, drop key, double-click collect, middle-click
 * clone, click outside, creative click), and every drag is cancelled. Only a plain left or right click on a menu slot runs that
 * slot's action. As a second line of defence, any marked menu item found in a player's inventory or on the cursor when a menu
 * closes is removed. Menus close on quit, death and world change so they never outlive the realm they were opened in.
 */
public final class MenuListener implements Listener {
    private static final long DEBOUNCE_MS = 150;
    private final Map<UUID, Long> last = new ConcurrentHashMap<>();
    private final java.util.function.LongSupplier clock;

    public MenuListener() {
        this(System::currentTimeMillis);
    }

    /** The clock only drives the double-click debounce; tests inject their own. */
    public MenuListener(java.util.function.LongSupplier clock) {
        this.clock = clock;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClickEarly(InventoryClickEvent e) {
        cancelIfOurs(e);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) {
            return;
        }
        e.setCancelled(true); // re-assert in case another plugin un-cancelled it in between
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getView().getTopInventory()) {
            return;
        }
        ClickType t = e.getClick();
        if (t != ClickType.LEFT && t != ClickType.RIGHT) {
            return;
        }
        if (!p.getUniqueId().equals(menu.account())) {
            p.closeInventory();
            return;
        }
        long now = clock.getAsLong();
        Long prev = last.put(p.getUniqueId(), now);
        if (prev != null && now - prev < DEBOUNCE_MS) {
            return;
        }
        Menu.Action a = menu.action(e.getSlot());
        if (a != null) {
            a.run(p, t);
        }
    }

    private static void cancelIfOurs(InventoryClickEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDragEarly(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMove(InventoryMoveItemEvent e) {
        if (e.getDestination().getHolder() instanceof Menu || e.getSource().getHolder() instanceof Menu) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Menu && e.getPlayer() instanceof Player p) {
            scrub(p);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent e) {
        closeIfOurs(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        closeIfOurs(e.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        closeIfOurs(e.getPlayer());
        last.remove(e.getPlayer().getUniqueId());
    }

    public static void closeIfOurs(Player p) {
        var view = p.getOpenInventory();
        var top = view == null ? null : view.getTopInventory();
        if (top != null && top.getHolder() instanceof Menu) {
            p.closeInventory();
        }
    }

    public static void closeAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            closeIfOurs(p);
        }
    }

    /** Removes any marked menu item from the player's inventory and cursor. Returns how many stacks were removed. */
    public static int scrub(Player p) {
        int removed = 0;
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (Ui.isMenuItem(it)) {
                inv.setItem(i, null);
                removed++;
            }
        }
        ItemStack cursor = p.getItemOnCursor();
        if (Ui.isMenuItem(cursor)) {
            p.setItemOnCursor(null);
            removed++;
        }
        return removed;
    }
}
