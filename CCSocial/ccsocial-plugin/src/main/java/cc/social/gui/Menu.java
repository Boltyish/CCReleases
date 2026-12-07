package cc.social.gui;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * A CCSocial menu bound to ONE verified account. {@link MenuListener} cancels every interaction with it; only the registered
 * action for a clicked slot runs, and only for the account the menu was opened for. {@link #render()} rebuilds the contents in
 * place (for live updates) without reopening the inventory.
 */
public final class Menu implements InventoryHolder {
    @FunctionalInterface
    public interface Action {
        void run(Player player, ClickType click);
    }

    private final String id;
    private final UUID account;
    private final Inventory inventory;
    private final Consumer<Menu> renderer;
    private final Map<Integer, Action> actions = new HashMap<>();

    public Menu(String id, UUID account, int rows, String legacyTitle, Consumer<Menu> renderer) {
        this.id = id;
        this.account = account;
        this.renderer = renderer;
        this.inventory = Bukkit.createInventory(this, rows * 9, Ui.title(legacyTitle));
        render();
    }

    public String id() {
        return id;
    }

    public UUID account() {
        return account;
    }

    public int size() {
        return inventory.getSize();
    }

    public void render() {
        inventory.clear();
        actions.clear();
        renderer.accept(this);
    }

    public Menu set(int slot, ItemStack item) {
        if (slot >= 0 && slot < inventory.getSize()) {
            inventory.setItem(slot, item);
        }
        return this;
    }

    public Menu set(int slot, ItemStack item, Action action) {
        if (slot >= 0 && slot < inventory.getSize()) {
            inventory.setItem(slot, item);
            actions.put(slot, action);
        }
        return this;
    }

    public Menu border() {
        int size = inventory.getSize();
        for (int i = 0; i < size; i++) {
            if (i < 9 || i >= size - 9 || i % 9 == 0 || i % 9 == 8) {
                inventory.setItem(i, Ui.filler());
            }
        }
        return this;
    }

    public Action action(int slot) {
        return actions.get(slot);
    }

    public void open(Player p) {
        p.openInventory(inventory);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
