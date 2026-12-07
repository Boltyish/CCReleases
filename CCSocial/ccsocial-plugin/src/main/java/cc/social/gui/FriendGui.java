package cc.social.gui;

import cc.social.model.AccountState;
import cc.social.model.Entries;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Friend list, friend actions and the incoming / outgoing request screens. */
final class FriendGui {
    private enum Filter {
        ALL("All friends", Material.BOOK), ONLINE("Online only", Material.LIME_DYE), FAVORITES("Favorites", Material.GOLD_NUGGET);

        final String label;
        final Material icon;

        Filter(String label, Material icon) {
            this.label = label;
            this.icon = icon;
        }

        Filter next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    private final Gui g;

    FriendGui(Gui g) {
        this.g = g;
    }

    // ------------------------------------------------------------------------------------------------ list

    void openList(Player p) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        int[] page = {0};
        Filter[] filter = {Filter.ALL};
        g.open(p, new Menu("friends", me, 6, "&bFriends", m -> {
            m.border();
            AccountState st = g.svc.stateOf(me).orElse(null);
            List<Entries.Friend> all = st == null ? List.of() : st.friends();
            List<Entries.Friend> shown = new ArrayList<>();
            for (Entries.Friend f : all) {
                boolean on = g.online(p, f.id());
                if (filter[0] == Filter.ONLINE && !on) {
                    continue;
                }
                if (filter[0] == Filter.FAVORITES && !f.favorite()) {
                    continue;
                }
                shown.add(f);
            }
            shown.sort(Comparator.comparing((Entries.Friend f) -> !f.favorite())
                    .thenComparing(f -> !g.online(p, f.id()))
                    .thenComparing(f -> f.name() == null ? "" : f.name().toLowerCase(java.util.Locale.ROOT)));
            String emptyMsg = st == null ? "&7Loading your friends..." : all.isEmpty()
                    ? "&7You have no friends yet.|&7Use &e/friend add <name>&7 or find|&7someone with &bFind Players&7." : filter[0] == Filter.ONLINE
                    ? "&7None of your friends are online." : "&7You have no favorites yet.|&7Open a friend and choose &6Favorite&7.";
            g.paged(m, p, shown, page[0], v -> page[0] = v, f -> friendIcon(p, f), (pl, f, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                openActions(pl, f.id(), f.name());
            }, Ui.item(Material.GLASS_PANE, "&7Nothing to show", emptyMsg.split("\\|")));
            g.backButton(m, 45, "the dashboard", () -> g.openDashboard(p));
            m.set(46, Ui.item(filter[0].icon, "&bFilter: &f" + filter[0].label, "&7Click to switch between", "&7all / online / favorites."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                filter[0] = filter[0].next();
                page[0] = 0;
                m.render();
            });
            int in = st == null ? 0 : st.incoming().size();
            m.set(52, Ui.item(Material.WRITABLE_BOOK, 1, in > 0, in > 0 ? "&eRequests &7(" + in + ")" : "&bRequests",
                    List.of("&7Incoming and outgoing", "&7friend requests.")), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                openRequests(pl, true);
            });
            g.closeButton(m, 53);
        }));
    }

    private org.bukkit.inventory.ItemStack friendIcon(Player viewer, Entries.Friend f) {
        boolean on = g.online(viewer, f.id());
        List<String> lore = new ArrayList<>();
        lore.add(on ? "&aOnline" : "&8Offline");
        if (f.favorite()) {
            lore.add("&6★ Favorite");
        }
        lore.add("&7Friends since &f" + Ui.date(f.since()));
        lore.add("");
        lore.add("&eClick &7for options.");
        return g.head(f.id(), Material.PLAYER_HEAD, (on ? "&a" : "&7") + g.display(f.name()), lore, f.favorite());
    }

    // ------------------------------------------------------------------------------------------------ one friend

    void openActions(Player p, UUID friend, String name) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        String shown = g.display(name);
        g.open(p, new Menu("friend-actions", me, 3, "&bFriend", m -> {
            m.border();
            AccountState st = g.svc.stateOf(me).orElse(null);
            Entries.Friend f = st == null ? null : st.friend(friend);
            if (f == null) {
                m.set(13, Ui.item(Material.BARRIER, "&cNot a friend", "&7You are no longer friends with", "&f" + shown + "&7."));
                g.backButton(m, 18, "your friends", () -> openList(p));
                return;
            }
            boolean on = g.online(p, friend);
            m.set(4, g.head(friend, Material.PLAYER_HEAD, (on ? "&a" : "&7") + shown, List.of(on ? "&aOnline" : "&8Offline",
                    "&7Friends since &f" + Ui.date(f.since())), f.favorite()));
            m.set(10, Ui.item(Material.PLAYER_HEAD, "&6View Profile", "&7See their profile and stats."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.profile.open(pl, friend, shown, () -> openActions(pl, friend, shown));
            });
            m.set(12, Ui.item(Material.CAKE, "&dInvite to Party", on ? "&7Invite them to your party." : "&8They are not online."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.party.invite(pl, friend, shown);
            });
            m.set(14, f.favorite() ? Ui.glow(Material.GOLD_INGOT, "&6Favorited", List.of("&7Click to remove from favorites."))
                    : Ui.item(Material.GOLD_NUGGET, "&6Favorite", "&7Pin them to the top of your list."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.apply(pl, g.svc.setFavorite(me, friend, !f.favorite()));
            });
            m.set(16, Ui.item(Material.RED_DYE, "&cRemove Friend", "&7Ends the friendship for both of you."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.confirm(pl, "&cRemove friend?", Material.RED_DYE, "&cRemove &f" + shown,
                        List.of("&7You will no longer be friends.", "&7You can send a new request later."), () -> {
                            g.apply(pl, g.svc.removeFriend(me, friend));
                            openList(pl);
                        }, () -> openActions(pl, friend, shown));
            });
            m.set(22, Ui.item(Material.BARRIER, "&4Block", "&7Removes the friendship and stops", "&7requests and invitations."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                confirmBlock(pl, friend, shown, () -> openActions(pl, friend, shown));
            });
            g.backButton(m, 18, "your friends", () -> openList(p));
            g.closeButton(m, 26);
        }));
    }

    void confirmBlock(Player p, UUID target, String name, Runnable cancel) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        g.confirm(p, "&4Block player?", Material.BARRIER, "&4Block &f" + g.display(name),
                List.of("&7This ends any friendship and removes", "&7pending requests. They cannot send you", "&7requests or invitations.",
                        "&7They are not told that you blocked them."), () -> {
                    g.apply(p, g.svc.block(me, target));
                    g.openDashboard(p);
                }, cancel);
    }

    // ------------------------------------------------------------------------------------------------ requests

    void openRequests(Player p, boolean incoming) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        int[] page = {0};
        boolean[] in = {incoming};
        g.open(p, new Menu("requests", me, 6, "&bFriend Requests", m -> {
            m.border();
            AccountState st = g.svc.stateOf(me).orElse(null);
            List<Entries.Request> list = st == null ? List.of() : in[0] ? st.incoming() : st.outgoing();
            long now = g.svc.now();
            g.paged(m, p, list, page[0], v -> page[0] = v, r -> {
                List<String> lore = new ArrayList<>();
                lore.add("&7Expires in &f" + Ui.span(Math.max(0, r.expiresAt() - now)));
                lore.add("");
                if (in[0]) {
                    lore.add("&aLeft-click &7to accept");
                    lore.add("&cRight-click &7to decline");
                } else {
                    lore.add("&eClick &7to cancel this request");
                }
                return g.head(r.other(), Material.PLAYER_HEAD, "&f" + g.display(r.name()), lore, in[0]);
            }, (pl, r, c) -> {
                String n = g.display(r.name());
                if (in[0]) {
                    if (c == org.bukkit.event.inventory.ClickType.RIGHT) {
                        g.apply(pl, g.svc.denyFriend(me, r.other()));
                    } else {
                        g.apply(pl, g.svc.acceptFriend(me, r.other()));
                    }
                } else {
                    g.apply(pl, g.svc.cancelFriend(me, r.other()));
                }
            }, Ui.item(Material.GLASS_PANE, "&7Nothing here", in[0] ? new String[] {"&7No one is waiting on you."}
                    : new String[] {"&7You have no pending requests.", "&7Send one with &e/friend add <name>&7."}));
            g.backButton(m, 45, "your friends", () -> openList(p));
            int inN = st == null ? 0 : st.incoming().size();
            int outN = st == null ? 0 : st.outgoing().size();
            m.set(46, Ui.item(Material.WRITABLE_BOOK, 1, in[0], "&eIncoming &7(" + inN + ")", List.of("&7People who want to be your friend.")), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                in[0] = true;
                page[0] = 0;
                m.render();
            });
            m.set(47, Ui.item(Material.MAP, 1, !in[0], "&bOutgoing &7(" + outN + ")", List.of("&7Requests you have sent.")), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                in[0] = false;
                page[0] = 0;
                m.render();
            });
            g.closeButton(m, 53);
        }));
    }
}
