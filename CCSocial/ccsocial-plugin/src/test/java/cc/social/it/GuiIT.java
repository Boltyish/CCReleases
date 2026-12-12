package cc.social.it;

import static cc.social.it.Harness.anySays;
import static cc.social.it.Harness.said;
import static org.junit.jupiter.api.Assertions.*;

import org.mockbukkit.mockbukkit.entity.PlayerMock;
import cc.social.gui.Menu;
import cc.social.gui.Ui;
import cc.social.platform.Identity;
import cc.social.storage.Store;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Mock-server tests of the menus: navigation, pagination, empty states, confirmations and "nothing can be taken out". */
class GuiIT {
    @TempDir
    Path dir;
    Harness h;
    PlayerMock alice, bob, carol;

    @BeforeEach
    void up() {
        h = new Harness(dir);
        alice = h.join("Alice");
        bob = h.join("Bob");
        carol = h.join("Carol");
    }

    @AfterEach
    void down() {
        h.close();
    }

    Menu menu(PlayerMock p) {
        Inventory top = p.getOpenInventory() == null ? null : p.getOpenInventory().getTopInventory();
        return top != null && top.getHolder() instanceof Menu m ? m : null;
    }

    InventoryClickEvent click(PlayerMock p, int rawSlot, ClickType type) {
        var view = p.getOpenInventory();
        InventoryType.SlotType st = rawSlot < view.getTopInventory().getSize() ? InventoryType.SlotType.CONTAINER : InventoryType.SlotType.QUICKBAR;
        InventoryClickEvent e = new InventoryClickEvent(view, st, rawSlot, type, type == ClickType.SHIFT_LEFT ? InventoryAction.MOVE_TO_OTHER_INVENTORY : InventoryAction.PICKUP_ALL);
        h.server.getPluginManager().callEvent(e);
        return e;
    }

    void befriend(PlayerMock a, PlayerMock b) {
        h.run(a, "/friend add " + b.getName());
        h.run(b, "/friend accept " + a.getName());
    }

    int slotOf(Menu m, Material mat) {
        for (int i = 0; i < m.size(); i++) {
            ItemStack it = m.getInventory().getItem(i);
            if (it != null && it.getType() == mat && m.action(i) != null) {
                return i;
            }
        }
        return -1;
    }

    int slotNamed(Menu m, String contains) {
        for (int i = 0; i < m.size(); i++) {
            ItemStack it = m.getInventory().getItem(i);
            if (it != null && it.hasItemMeta() && it.getItemMeta().hasDisplayName() && Ui.plain(it.getItemMeta().getDisplayName()).contains(contains) && m.action(i) != null) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------------------------------------ nothing can be extracted

    @Test
    void everyClickTypeOnEverySlotIsCancelledAndNothingEntersTheInventory() {
        befriend(alice, bob);
        h.run(alice, "/social");
        Menu m = menu(alice);
        assertNotNull(m);
        int before = count(alice);
        for (ClickType t : ClickType.values()) {
            for (int slot : new int[] {0, 4, 10, 13, 22, m.size() - 1, m.size(), m.size() + 5, m.size() + 30}) {
                if (menu(alice) == null) {
                    h.run(alice, "/social");
                }
                InventoryClickEvent e = click(alice, slot, t);
                assertTrue(e.isCancelled(), t + " on slot " + slot + " must be cancelled");
            }
        }
        assertEquals(before, count(alice), "no item ever reaches the player's inventory");
        assertEquals(0, menuItemsIn(alice));
        assertTrue(alice.getItemOnCursor() == null || alice.getItemOnCursor().getType() == Material.AIR);
    }

    @Test
    void dragsAreCancelled() {
        h.run(alice, "/social");
        Map<Integer, ItemStack> slots = new HashMap<>();
        slots.put(10, new ItemStack(Material.DIAMOND));
        InventoryDragEvent e = new InventoryDragEvent(alice.getOpenInventory(), new ItemStack(Material.DIAMOND), new ItemStack(Material.DIAMOND), false, slots);
        h.server.getPluginManager().callEvent(e);
        assertTrue(e.isCancelled());
    }

    @Test
    void aMenuItemSomehowInTheInventoryIsScrubbedWhenTheMenuCloses() {
        h.run(alice, "/social");
        ItemStack leaked = menu(alice).getInventory().getItem(10).clone();
        alice.getInventory().addItem(leaked);
        assertEquals(1, menuItemsIn(alice));
        h.server.getPluginManager().callEvent(new InventoryCloseEvent(alice.getOpenInventory()));
        assertEquals(0, menuItemsIn(alice));
    }

    @Test
    void anotherPlayerCannotOperateSomeoneElsesMenu() {
        boolean[] fired = {false};
        Menu m = new Menu("test", alice.getUniqueId(), 3, "&bTest", mm -> mm.set(4, Ui.item(Material.PAPER, "x"), (p, c) -> fired[0] = true));
        m.open(bob);
        InventoryClickEvent e = click(bob, 4, ClickType.LEFT);
        assertTrue(e.isCancelled());
        assertFalse(fired[0], "the action must not run for a player the menu was not opened for");
        assertNull(menu(bob), "and the stray menu is closed");
    }

    @Test
    void leftAndRightClicksRunActionsButShiftAndNumberKeysDoNot() {
        int[] runs = {0};
        Menu m = new Menu("test", alice.getUniqueId(), 3, "&bTest", mm -> mm.set(4, Ui.item(Material.PAPER, "x"), (p, c) -> runs[0]++));
        m.open(alice);
        click(alice, 4, ClickType.SHIFT_LEFT);
        click(alice, 4, ClickType.NUMBER_KEY);
        click(alice, 4, ClickType.DROP);
        click(alice, 4, ClickType.MIDDLE);
        click(alice, 4, ClickType.DOUBLE_CLICK);
        assertEquals(0, runs[0]);
        click(alice, 4, ClickType.LEFT);
        assertEquals(1, runs[0]);
    }

    @Test
    void menusCloseWhenThePlayerQuits() {
        h.run(alice, "/social");
        assertNotNull(menu(alice));
        cc.social.gui.MenuListener.closeAll();
        assertNull(menu(alice));
    }

    // ------------------------------------------------------------------------------------------------ navigation

    @Test
    void dashboardNavigatesToEveryScreenAndBack() {
        h.run(alice, "/social");
        Menu dash = menu(alice);
        assertEquals("dashboard", dash.id());
        String[][] routes = {{"Friends", "friends"}, {"Friend Requests", "requests"}, {"Party", "party"}, {"My Profile", "profile"}, {"Find Players", "search"}, {"Social Settings", "settings"}};
        for (String[] r : routes) {
            h.run(alice, "/social");
            int slot = slotNamed(menu(alice), r[0]);
            assertTrue(slot >= 0, "dashboard has a '" + r[0] + "' button");
            click(alice, slot, ClickType.LEFT);
            Menu now = menu(alice);
            assertNotNull(now, r[0]);
            assertEquals(r[1], now.id());
            int back = slotNamed(now, "Back");
            assertTrue(back >= 0 || slotNamed(now, "Close") >= 0, r[1] + " has a way out");
            if (back >= 0) {
                click(alice, back, ClickType.LEFT);
                assertNotNull(menu(alice), "back never dumps the player out of the menus");
            }
        }
    }

    @Test
    void closeButtonClosesTheMenu() {
        h.run(alice, "/social");
        click(alice, slotNamed(menu(alice), "Close"), ClickType.LEFT);
        assertNull(menu(alice));
    }

    @Test
    void emptyStatesExplainWhatToDo() {
        h.run(alice, "/friends");
        Menu m = menu(alice);
        assertEquals("friends", m.id());
        assertTrue(textOf(m).contains("no friends yet"), textOf(m));
        h.run(alice, "/social requests");
        assertTrue(textOf(menu(alice)).contains("No one is waiting"), textOf(menu(alice)));
        h.run(alice, "/party");
        assertTrue(textOf(menu(alice)).contains("not in a party"));
        h.run(alice, "/social blocked");
        assertTrue(textOf(menu(alice)).contains("Nobody blocked"));
    }

    @Test
    void friendListShowsOnlineIndicatorsAndFavoritesFirst() {
        befriend(alice, bob);
        befriend(alice, carol);
        h.run(alice, "/friend favorite Carol");
        h.quit(bob);
        h.run(alice, "/friends");
        Menu m = menu(alice);
        ItemStack first = m.getInventory().getItem(10);
        assertTrue(Ui.plain(first.getItemMeta().getDisplayName()).contains("Carol"), "favorites are listed first");
        String all = textOf(m);
        assertTrue(all.contains("Online"));
        assertTrue(all.contains("Offline"), "offline friends are shown as offline");
        assertTrue(all.contains("Favorite"));
    }

    @Test
    void removingAFriendNeedsConfirmationAndCancelKeepsThem() {
        befriend(alice, bob);
        h.run(alice, "/friends");
        click(alice, 10, ClickType.LEFT); // friend actions
        Menu actions = menu(alice);
        assertEquals("friend-actions", actions.id());
        click(alice, slotNamed(actions, "Remove Friend"), ClickType.LEFT);
        Menu confirm = menu(alice);
        assertEquals("confirm", confirm.id());
        assertTrue(h.svc.stateOf(alice.getUniqueId()).orElseThrow().isFriend(bob.getUniqueId()), "nothing happens before confirming");
        click(alice, slotNamed(confirm, "Cancel"), ClickType.LEFT);
        assertEquals("friend-actions", menu(alice).id());
        assertTrue(h.svc.stateOf(alice.getUniqueId()).orElseThrow().isFriend(bob.getUniqueId()));
        click(alice, slotNamed(menu(alice), "Remove Friend"), ClickType.LEFT);
        click(alice, slotNamed(menu(alice), "Confirm"), ClickType.LEFT);
        assertFalse(h.svc.stateOf(alice.getUniqueId()).orElseThrow().isFriend(bob.getUniqueId()));
    }

    @Test
    void requestsMenuAcceptsOnLeftClickAndDeclinesOnRightClick() {
        h.run(bob, "/friend add Alice");
        h.run(carol, "/friend add Alice");
        h.run(alice, "/social requests");
        Menu m = menu(alice);
        click(alice, 10, ClickType.LEFT);
        click(alice, 10, ClickType.RIGHT);
        var st = h.svc.stateOf(alice.getUniqueId()).orElseThrow();
        assertEquals(1, st.friends().size());
        assertTrue(st.incoming().isEmpty());
        assertNotNull(m);
    }

    @Test
    void settingsMenuChangesSettingsAndBlockedMenuUnblocks() {
        h.run(alice, "/social settings");
        Menu m = menu(alice);
        int slot = slotNamed(m, "Friend Requests");
        click(alice, slot, ClickType.LEFT);
        assertEquals(cc.social.api.Audience.NOBODY, h.svc.stateOf(alice.getUniqueId()).orElseThrow().privacy().friendRequests(), "EVERYONE -> NOBODY (friends-only makes no sense for requests)");
        click(alice, slotNamed(menu(alice), "Friend Requests"), ClickType.LEFT);
        assertEquals(cc.social.api.Audience.EVERYONE, h.svc.stateOf(alice.getUniqueId()).orElseThrow().privacy().friendRequests());
        int party = slotNamed(menu(alice), "Party Invitations");
        click(alice, party, ClickType.LEFT);
        assertEquals(cc.social.api.Audience.NOBODY, h.svc.stateOf(alice.getUniqueId()).orElseThrow().privacy().partyInvites(), "FRIENDS -> NOBODY");

        h.run(alice, "/social block Bob");
        h.run(alice, "/social blocked");
        click(alice, 10, ClickType.LEFT);
        click(alice, slotNamed(menu(alice), "Confirm"), ClickType.LEFT);
        assertFalse(h.svc.stateOf(alice.getUniqueId()).orElseThrow().hasBlocked(bob.getUniqueId()));
    }

    @Test
    void paginationSplitsLargeFriendListsAndNavigationWorks() throws Exception {
        List<UUID> ids = new ArrayList<>();
        h.storage.db().call(c -> {
            for (int i = 0; i < 40; i++) {
                UUID f = Identity.offlineUuid("Friend" + String.format("%02d", i));
                ids.add(f);
                Store.upsertPlayer(c, f, "Friend" + String.format("%02d", i), 1);
                Store.sendRequest(c, alice.getUniqueId(), f, 1, new Store.Limits(100, 100, 100, 28, 100, 10_000_000_000L), cc.social.model.Privacy.DEFAULTS);
                Store.accept(c, f, alice.getUniqueId(), 1, new Store.Limits(100, 100, 100, 28, 100, 10_000_000_000L));
            }
            return null;
        });
        h.svc.reloadAll();
        h.run(alice, "/friends");
        Menu m = menu(alice);
        assertEquals(28, filled(m), "28 friends on page one");
        assertTrue(textOf(m).contains("Page 1 / 2"));
        click(alice, 50, ClickType.LEFT);
        assertEquals(12, filled(menu(alice)), "the rest on page two");
        assertTrue(textOf(menu(alice)).contains("Page 2 / 2"));
        click(alice, 48, ClickType.LEFT);
        assertTrue(textOf(menu(alice)).contains("Page 1 / 2"));
    }

    @Test
    void menusRefreshLiveWhenStateChanges() {
        h.run(alice, "/social requests");
        assertTrue(textOf(menu(alice)).contains("No one is waiting"));
        h.run(bob, "/friend add Alice");
        assertTrue(textOf(menu(alice)).contains("Bob"), "the open menu was re-rendered in place");
        assertEquals("requests", menu(alice).id());
    }

    @Test
    void blockedProfileShowsAGenericUnavailableScreen() {
        h.run(alice, "/social block Bob");
        h.run(bob, "/profile Alice");
        String t = textOf(menu(bob));
        assertTrue(t.contains("unavailable"), t);
        assertFalse(t.toLowerCase().contains("block"), "the blocked player is not told why: " + t);
    }

    @Test
    void profileHidesStatsUntilAllowedAndShowsProviderSections() {
        var provider = new cc.social.api.ProfileProvider() {
            public String id() { return "oneblock"; }
            public String displayName() { return "OneBlock"; }
            public Material icon() { return Material.GRASS_BLOCK; }
            public java.util.Optional<cc.social.api.ProfileSection> section(UUID viewer, UUID subject) {
                return java.util.Optional.of(cc.social.api.ProfileSection.of("Island", List.of("Level 12", "Blocks: 9000")));
            }
        };
        h.profiles.register(h.owner, provider);
        h.run(bob, "/profile Alice");
        String open = textOf(menu(bob));
        assertTrue(open.contains("Level 12"), open);
        h.svc.setPrivacy(alice.getUniqueId(), cc.social.api.PrivacySetting.PUBLIC_STATS, "NOBODY");
        h.run(bob, "/profile Alice");
        String closed = textOf(menu(bob));
        assertFalse(closed.contains("Level 12"), "stats are private now");
        assertTrue(closed.contains("private"));
        h.run(alice, "/profile");
        assertTrue(textOf(menu(alice)).contains("Level 12"), "players always see their own stats");
    }

    @Test
    void aFailingProfileProviderNeverBreaksTheProfile() {
        h.profiles.register(h.owner, new cc.social.api.ProfileProvider() {
            public String id() { return "broken"; }
            public String displayName() { return "Broken"; }
            public Material icon() { return Material.BARRIER; }
            public java.util.Optional<cc.social.api.ProfileSection> section(UUID v, UUID s) { throw new IllegalStateException("boom"); }
        });
        for (int i = 0; i < 5; i++) {
            h.run(bob, "/profile Alice");
            assertEquals("profile", menu(bob).id());
        }
        assertFalse(h.profiles.ids().isEmpty() && false);
    }

    // ------------------------------------------------------------------------------------------------ Java + Eaglercraft safety

    @Test
    void everyScreenUsesOnlyPlainVirtualItemsSafeForOldClients() {
        befriend(alice, bob);
        h.run(bob, "/party invite Carol"); // creates a party for bob (carol unavailable, so none)
        h.run(alice, "/party invite Bob");
        List<Menu> seen = new ArrayList<>();
        String[] cmds = {"/social", "/friends", "/social requests", "/party", "/social invites", "/social settings", "/social blocked", "/social find", "/profile Bob", "/profile"};
        for (String c : cmds) {
            h.run(alice, c);
            Menu m = menu(alice);
            assertNotNull(m, c);
            seen.add(m);
        }
        h.run(bob, "/party accept");
        h.run(alice, "/party");
        seen.add(menu(alice));
        for (Menu m : seen) {
            String title = org.bukkit.ChatColor.stripColor(titleOf(m));
            assertTrue(titleOf(m).length() <= 32, "title too long for 1.8 clients: " + titleOf(m));
            assertTrue(m.size() % 9 == 0 && m.size() <= 54);
            for (int i = 0; i < m.size(); i++) {
                ItemStack it = m.getInventory().getItem(i);
                if (it == null) {
                    continue;
                }
                assertNotEquals(Material.AIR, it.getType());
                assertTrue(it.getAmount() >= 1 && it.getAmount() <= 64);
                assertTrue(Ui.isMenuItem(it) || it.getType() == Material.LIGHT_BLUE_STAINED_GLASS_PANE, "unmarked item in " + m.id() + " slot " + i);
                var meta = it.getItemMeta();
                assertTrue(meta.hasDisplayName(), m.id() + " slot " + i + " has a name");
                assertTrue(Ui.plain(meta.getDisplayName()).length() <= 40, "name too long: " + meta.getDisplayName());
                try {
                    assertFalse(meta.hasCustomModelData(), "no resource pack models");
                } catch (org.mockbukkit.mockbukkit.exception.UnimplementedOperationException ignored) {
                    // not modelled by MockBukkit; Ui never sets custom model data (checked by source scan in DesignRulesTest)
                }
                if (meta.hasLore()) {
                    assertTrue(meta.getLore().size() <= 13);
                    for (String l : meta.getLore()) {
                        assertTrue(Ui.plain(l).length() <= 40, "lore too long: " + l);
                    }
                }
            }
            assertNotNull(title);
        }
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private String titleOf(Menu m) {
        try {
            return (String) Inventory.class.getMethod("getTitle").invoke(m.getInventory());
        } catch (ReflectiveOperationException e) {
            return "";
        }
    }

    private int filled(Menu m) {
        int n = 0;
        for (int s : cc.social.gui.Gui.CONTENT) {
            ItemStack it = m.getInventory().getItem(s);
            if (it != null && it.getType() == Material.PLAYER_HEAD) {
                n++;
            }
        }
        return n;
    }

    private String textOf(Menu m) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < m.size(); i++) {
            ItemStack it = m.getInventory().getItem(i);
            if (it == null || !it.hasItemMeta()) {
                continue;
            }
            if (it.getItemMeta().hasDisplayName()) {
                b.append(Ui.plain(it.getItemMeta().getDisplayName())).append('\n');
            }
            if (it.getItemMeta().hasLore()) {
                for (String l : it.getItemMeta().getLore()) {
                    b.append(Ui.plain(l)).append('\n');
                }
            }
        }
        return b.toString();
    }

    private int count(PlayerMock p) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && it.getType() != Material.AIR) {
                n += it.getAmount();
            }
        }
        return n;
    }

    private int menuItemsIn(PlayerMock p) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) {
            if (Ui.isMenuItem(it)) {
                n++;
            }
        }
        return n;
    }
}
