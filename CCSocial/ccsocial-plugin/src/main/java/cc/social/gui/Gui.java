package cc.social.gui;

import cc.social.Settings;
import cc.social.core.Lang;
import cc.social.core.ProfileRegistry;
import cc.social.core.SocialService;
import cc.social.model.AccountState;
import cc.social.model.Entries;
import cc.social.model.Op;
import cc.social.platform.Reports;
import cc.social.platform.Titles;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

/**
 * Entry point and shared toolkit of every CCSocial menu. Menus are virtual (never real items), bound to the verified account that
 * opened them, read state from the in-memory cache only (never the database), and are re-rendered in place whenever that state
 * changes. Layout: light-blue glass border, 28 content slots (rows 1-4, columns 1-7), a navigation row (back, filter, previous,
 * page, next, close) on the last row, and an explanatory empty-state item whenever a list has nothing to show.
 */
public final class Gui {
    public static final int[] CONTENT = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
    public static final int PER_PAGE = CONTENT.length;

    final SocialService svc;
    final Supplier<Settings> settings;
    final Titles titles;
    final Reports reports;
    final ProfileRegistry profiles;
    final FriendGui friends;
    final PartyGui party;
    final ProfileGui profile;
    final SettingsGui settingsGui;
    final SearchGui search;

    public Gui(SocialService svc, Supplier<Settings> settings, Titles titles, Reports reports, ProfileRegistry profiles) {
        this.svc = svc;
        this.settings = settings;
        this.titles = titles;
        this.reports = reports;
        this.profiles = profiles;
        this.friends = new FriendGui(this);
        this.party = new PartyGui(this);
        this.profile = new ProfileGui(this);
        this.settingsGui = new SettingsGui(this);
        this.search = new SearchGui(this);
        svc.onChanged(this::refresh);
    }

    Settings s() {
        return settings.get();
    }

    // ------------------------------------------------------------------------------------------------ public entry points

    public void openDashboard(Player p) {
        UUID me = account(p);
        if (me == null) {
            return;
        }
        open(p, new Menu("dashboard", me, 4, "&bSocial", m -> renderDashboard(m, p, me)));
    }

    public void openFriends(Player p) {
        friends.openList(p);
    }

    public void openRequests(Player p) {
        friends.openRequests(p, true);
    }

    public void openParty(Player p) {
        party.open(p);
    }

    public void openPartyInvites(Player p) {
        party.openInvites(p);
    }

    public void openProfile(Player p, UUID subject, String name) {
        profile.open(p, subject, name, () -> openDashboard(p));
    }

    public void openSettings(Player p) {
        settingsGui.open(p);
    }

    public void openBlocked(Player p) {
        settingsGui.openBlocked(p);
    }

    public void openSearch(Player p, String query) {
        search.open(p, query);
    }

    public void openReport(Player p, UUID subject, String name) {
        profile.openReport(p, subject, name, () -> openProfile(p, subject, name));
    }

    /** Re-renders the account's open CCSocial menu, if any. Safe to call often: it only touches a menu that is currently open. */
    public void refresh(UUID account) {
        Player p = Bukkit.getPlayer(account);
        if (p == null || p.getOpenInventory() == null || p.getOpenInventory().getTopInventory() == null) {
            return;
        }
        if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu m && m.account().equals(account)) {
            m.render();
        }
    }

    public void closeAll() {
        MenuListener.closeAll();
    }

    // ------------------------------------------------------------------------------------------------ shared helpers

    /** The verified account behind a player, or null after telling them why not. */
    UUID account(Player p) {
        UUID id = svc.identity().verified(p).orElse(null);
        if (id == null) {
            msg(p, svc.identity().authHealthy() ? "&cPlease log in first, then try again." : "&cAccount verification is unavailable right now, so social features are paused.");
            sound(p, Ui.Sfx.ERROR);
        }
        return id;
    }

    void msg(Player p, String text) {
        if (p.isOnline()) {
            p.sendMessage(Ui.color(s().prefix + text));
        }
    }

    void sound(Player p, Ui.Sfx sfx) {
        Ui.sound(p, s().sounds, sfx);
    }

    void open(Player p, Menu m) {
        m.open(p);
        sound(p, Ui.Sfx.OPEN);
    }

    /** Shows the operation's wording and plays a success or error sound; the menu refreshes through the service's change hook. */
    void apply(Player p, CompletableFuture<Op> f) {
        f.thenAccept(op -> {
            msg(p, Lang.describe(op, s()));
            sound(p, op.ok() ? Ui.Sfx.OK : Ui.Sfx.ERROR);
        });
    }

    String display(String name) {
        return name == null || name.isEmpty() ? "Unknown" : name;
    }

    boolean online(Player viewer, UUID id) {
        return svc.presence().visibleOnline(viewer, id);
    }

    ItemStack head(UUID id, Material fallback, String name, List<String> lore, boolean glow) {
        return Ui.head(s().heads, fallback, id, name, lore, glow);
    }

    ItemStack back(String to) {
        return Ui.item(Material.ARROW, "&e< Back", "&7Return to " + to + ".");
    }

    ItemStack closeItem() {
        return Ui.item(Material.BARRIER, "&cClose", "&7Close this menu.");
    }

    void closeButton(Menu m, int slot) {
        m.set(slot, closeItem(), (pl, c) -> {
            sound(pl, Ui.Sfx.CLICK);
            pl.closeInventory();
        });
    }

    void backButton(Menu m, int slot, String to, Runnable action) {
        m.set(slot, back(to), (pl, c) -> {
            sound(pl, Ui.Sfx.CLICK);
            action.run();
        });
    }

    @FunctionalInterface
    interface Click<T> {
        void on(Player p, T item, ClickType click);
    }

    @FunctionalInterface
    interface PageSetter {
        void set(int page);
    }

    /**
     * Fills the 28 content slots with one page of {@code items} and draws previous / page / next on the bottom row (slots 48-50).
     * A first or last page shows a dimmed placeholder instead of a dead button. {@code empty} is shown when there is nothing to list.
     */
    <T> void paged(Menu m, Player viewer, List<T> items, int page, PageSetter setPage, java.util.function.Function<T, ItemStack> icon, Click<T> click, ItemStack empty) {
        int pages = Math.max(1, (items.size() + PER_PAGE - 1) / PER_PAGE);
        int cur = Math.max(0, Math.min(page, pages - 1));
        if (cur != page) {
            setPage.set(cur);
        }
        if (items.isEmpty()) {
            m.set(22, empty);
        }
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = cur * PER_PAGE + i;
            if (idx >= items.size()) {
                break;
            }
            T item = items.get(idx);
            m.set(CONTENT[i], icon.apply(item), (p, c) -> click.on(p, item, c));
        }
        if (cur > 0) {
            m.set(48, Ui.item(Material.ARROW, "&ePrevious page", "&7Page " + cur + " of " + pages), (p, c) -> {
                sound(p, Ui.Sfx.PAGE);
                setPage.set(cur - 1);
                m.render();
            });
        } else {
            m.set(48, Ui.dim());
        }
        m.set(49, Ui.item(Material.PAPER, "&bPage " + (cur + 1) + " / " + pages, "&7" + items.size() + (items.size() == 1 ? " entry" : " entries")));
        if (cur < pages - 1) {
            m.set(50, Ui.item(Material.ARROW, "&eNext page", "&7Page " + (cur + 2) + " of " + pages), (p, c) -> {
                sound(p, Ui.Sfx.PAGE);
                setPage.set(cur + 1);
                m.render();
            });
        } else {
            m.set(50, Ui.dim());
        }
    }

    /** Standard yes/no screen. Cancel and Back both return through {@code onCancel}. */
    void confirm(Player p, String title, Material icon, String what, List<String> lore, Runnable onConfirm, Runnable onCancel) {
        UUID me = account(p);
        if (me == null) {
            return;
        }
        Menu m = new Menu("confirm", me, 3, title, menu -> {
            menu.border();
            menu.set(13, Ui.item(icon, what, lore));
            menu.set(11, Ui.item(Material.LIME_WOOL, "&aConfirm", "&7Yes, do it."), (pl, c) -> {
                sound(pl, Ui.Sfx.CLICK);
                onConfirm.run();
            });
            menu.set(15, Ui.item(Material.RED_WOOL, "&cCancel", "&7No, go back."), (pl, c) -> {
                sound(pl, Ui.Sfx.CLICK);
                onCancel.run();
            });
            menu.set(18, back("the previous menu"), (pl, c) -> onCancel.run());
        });
        open(p, m);
    }

    // ------------------------------------------------------------------------------------------------ dashboard

    private void renderDashboard(Menu m, Player p, UUID me) {
        m.border();
        AccountState st = svc.stateOf(me).orElse(null);
        List<String> friendsLore = new ArrayList<>();
        List<String> reqLore = new ArrayList<>();
        int incoming = 0;
        if (st == null) {
            friendsLore.add("&7Loading your friends...");
            reqLore.add("&7Loading...");
        } else {
            int online = 0;
            for (Entries.Friend f : st.friends()) {
                if (online(p, f.id())) {
                    online++;
                }
            }
            incoming = st.incoming().size();
            friendsLore.add("&7Online: &a" + online + "&7 / &f" + st.friends().size());
            long favs = st.friends().stream().filter(Entries.Friend::favorite).count();
            if (favs > 0) {
                friendsLore.add("&7Favorites: &6" + favs);
            }
            reqLore.add("&7Incoming: " + (incoming > 0 ? "&e" : "&f") + incoming);
            reqLore.add("&7Outgoing: &f" + st.outgoing().size());
        }
        friendsLore.add("");
        friendsLore.add("&eClick &7to open your friends.");
        reqLore.add("");
        reqLore.add("&eClick &7to review requests.");
        m.set(10, head(me, Material.PLAYER_HEAD, "&aFriends", friendsLore, false), (pl, c) -> {
            sound(pl, Ui.Sfx.CLICK);
            openFriends(pl);
        });
        m.set(12, Ui.item(Material.WRITABLE_BOOK, 1, incoming > 0, incoming > 0 ? "&eFriend Requests &7(" + incoming + ")" : "&bFriend Requests", reqLore), (pl, c) -> {
            sound(pl, Ui.Sfx.CLICK);
            openRequests(pl);
        });
        List<String> partyLore = new ArrayList<>();
        var view = svc.parties().viewOf(me);
        int invites = svc.parties().invitesFor(me).size();
        if (view.isPresent()) {
            partyLore.add("&7In a party of &f" + view.get().size() + "&7/" + view.get().capacity());
            partyLore.add("&7Leader: &f" + display(svc.knownName(view.get().leader()).orElse("")));
        } else {
            partyLore.add("&7You are not in a party.");
        }
        if (invites > 0) {
            partyLore.add("&eInvitations waiting: " + invites);
        }
        partyLore.add("");
        partyLore.add("&eClick &7to manage your party.");
        m.set(14, Ui.item(Material.CAKE, 1, view.isPresent() || invites > 0, "&dParty", partyLore), (pl, c) -> {
            sound(pl, Ui.Sfx.CLICK);
            openParty(pl);
        });
        List<String> profLore = new ArrayList<>();
        titles.equippedTitleName(me).ifPresent(t -> profLore.add("&7Title: &f" + t));
        profLore.add("&7See how others see you and");
        profLore.add("&7manage who can reach you.");
        profLore.add("");
        profLore.add("&eClick &7to open your profile.");
        m.set(16, Ui.item(Material.NAME_TAG, "&6My Profile", profLore), (pl, c) -> {
            sound(pl, Ui.Sfx.CLICK);
            openProfile(pl, me, pl.getName());
        });
        m.set(20, Ui.item(Material.COMPASS, "&bFind Players", "&7Players online now, or search", "&7for anyone by name.", "", "&eClick &7to search."), (pl, c) -> {
            sound(pl, Ui.Sfx.CLICK);
            openSearch(pl, null);
        });
        m.set(24, Ui.item(Material.COMPARATOR, "&7Social Settings", "&7Privacy, invitations and", "&7notifications.", "", "&eClick &7to open settings."), (pl, c) -> {
            sound(pl, Ui.Sfx.CLICK);
            openSettings(pl);
        });
        closeButton(m, 31);
    }
}
