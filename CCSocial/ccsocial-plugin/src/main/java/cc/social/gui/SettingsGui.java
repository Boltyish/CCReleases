package cc.social.gui;

import cc.social.api.Audience;
import cc.social.api.PrivacySetting;
import cc.social.model.AccountState;
import cc.social.model.Entries;
import cc.social.model.Privacy;
import java.util.List;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Privacy and notification settings, plus the blocked-players list. */
final class SettingsGui {
    private final Gui g;

    SettingsGui(Gui g) {
        this.g = g;
    }

    private static String audience(Audience a) {
        return switch (a) {
            case EVERYONE -> "&aEveryone";
            case FRIENDS -> "&eFriends only";
            case NOBODY -> "&cNobody";
        };
    }

    private static String toggle(boolean b) {
        return b ? "&aOn" : "&cOff";
    }

    private static Audience next(Audience a, boolean allowFriends) {
        return switch (a) {
            case EVERYONE -> allowFriends ? Audience.FRIENDS : Audience.NOBODY;
            case FRIENDS -> Audience.NOBODY;
            case NOBODY -> Audience.EVERYONE;
        };
    }

    void open(Player p) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        g.open(p, new Menu("settings", me, 5, "&7Social Settings", m -> {
            m.border();
            Privacy pr = g.svc.stateOf(me).map(AccountState::privacy).orElse(g.s().defaults);
            // Friend requests are "everyone" or "nobody": a "friends only" request audience would be meaningless.
            audienceItem(m, me, 10, Material.WRITABLE_BOOK, "&bFriend Requests", "Who can send you friend requests.", PrivacySetting.FRIEND_REQUESTS, pr.friendRequests(), false);
            audienceItem(m, me, 11, Material.CAKE, "&dParty Invitations", "Who can invite you to a party.", PrivacySetting.PARTY_INVITES, pr.partyInvites(), true);
            audienceItem(m, me, 12, Material.LIME_DYE, "&aOnline Status", "Who can see that you are online.", PrivacySetting.ONLINE_STATUS, pr.onlineStatus(), true);
            audienceItem(m, me, 13, Material.BOOK, "&6Public Statistics", "Who can see your gamemode statistics.", PrivacySetting.PUBLIC_STATS, pr.publicStats(), true);
            toggleItem(m, me, 28, Material.BELL, "&eFriend Joins", "Notice when a friend comes online.", PrivacySetting.NOTIFY_FRIEND_JOIN, pr.notifyFriendJoin());
            toggleItem(m, me, 29, Material.WRITABLE_BOOK, "&eRequest Notices", "Notice when you get a friend request.", PrivacySetting.NOTIFY_REQUESTS, pr.notifyRequests());
            toggleItem(m, me, 30, Material.CAKE, "&eParty Invite Notices", "Notice when you get a party invitation.", PrivacySetting.NOTIFY_PARTY_INVITES, pr.notifyPartyInvites());
            m.set(25, Ui.item(Material.BARRIER, "&4Blocked Players", "&7See and manage who you blocked.", "", "&eClick &7to open."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                openBlocked(pl);
            });
            m.set(22, Ui.item(Material.PAPER, "&7About these settings", "&7Settings save instantly.", "&7Blocking always overrides them."));
            g.backButton(m, 36, "the dashboard", () -> g.openDashboard(p));
            g.closeButton(m, 44);
        }));
    }

    private void audienceItem(Menu m, UUID me, int slot, Material icon, String title, String desc, PrivacySetting setting, Audience cur, boolean allowFriends) {
        m.set(slot, Ui.item(icon, title, List.of("&7" + desc, "", "&7Now: " + audience(cur), "", "&eClick &7to change."))
                , (pl, c) -> {
                    g.sound(pl, Ui.Sfx.CLICK);
                    g.apply(pl, g.svc.setPrivacy(me, setting, next(cur, allowFriends).name()));
                });
    }

    private void toggleItem(Menu m, UUID me, int slot, Material icon, String title, String desc, PrivacySetting setting, boolean cur) {
        m.set(slot, Ui.item(icon, title, List.of("&7" + desc, "", "&7Now: " + toggle(cur), "", "&eClick &7to switch.")), (pl, c) -> {
            g.sound(pl, Ui.Sfx.CLICK);
            g.apply(pl, g.svc.setPrivacy(me, setting, String.valueOf(!cur)));
        });
    }

    void openBlocked(Player p) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        int[] page = {0};
        g.open(p, new Menu("blocked", me, 6, "&4Blocked Players", m -> {
            m.border();
            List<Entries.Blocked> list = g.svc.stateOf(me).map(AccountState::blocked).orElse(List.of());
            g.paged(m, p, list, page[0], v -> page[0] = v, b -> g.head(b.id(), Material.PLAYER_HEAD, "&c" + g.display(b.name()),
                    List.of("&7Blocked on &f" + Ui.date(b.since()), "", "&eClick &7to unblock."), false), (pl, b, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.confirm(pl, "&aUnblock?", Material.LIME_DYE, "&aUnblock &f" + g.display(b.name()),
                        List.of("&7They can send requests again", "&7(subject to your settings)."), () -> {
                            g.apply(pl, g.svc.unblock(me, b.id()));
                            openBlocked(pl);
                        }, () -> openBlocked(pl));
            }, Ui.item(Material.GLASS_PANE, "&7Nobody blocked", "&7Block someone from their profile", "&7or with &e/social block <name>&7."));
            g.backButton(m, 45, "settings", () -> open(p));
            g.closeButton(m, 53);
        }));
    }
}
