package cc.social.gui;

import cc.social.core.ProfileRegistry;
import cc.social.model.AccountState;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * Interactive profile. Shows only what the viewer is allowed to see: online state follows the subject's privacy setting and
 * vanish; gamemode sections come from registered providers and appear only when the subject's "public stats" setting allows
 * the viewer. A blocked relationship in either direction shows a generic "unavailable" screen that never says who blocked whom.
 */
final class ProfileGui {
    private static final int[] SECTION_SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

    private final Gui g;

    ProfileGui(Gui g) {
        this.g = g;
    }

    private static final class Data {
        boolean loaded;
        boolean statsVisible;
        List<ProfileRegistry.Shown> sections = List.of();
    }

    void open(Player p, UUID subject, String name, Runnable back) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        String shown = g.display(name.isEmpty() ? g.svc.knownName(subject).orElse("") : name);
        boolean self = me.equals(subject);
        Data data = new Data();
        Menu menu = new Menu("profile", me, 6, "&6Profile", m -> render(m, p, me, subject, shown, self, data, back));
        g.open(p, menu);
        g.svc.statsVisibleAsync(me, subject).thenAccept(visible -> {
            data.statsVisible = visible;
            data.sections = visible ? g.profiles.sections(me, subject) : List.of();
            data.loaded = true;
            if (p.getOpenInventory() != null && p.getOpenInventory().getTopInventory() != null && p.getOpenInventory().getTopInventory().getHolder() == menu) {
                menu.render();
            }
        });
    }

    private void render(Menu m, Player p, UUID me, UUID subject, String name, boolean self, Data data, Runnable back) {
        m.border();
        AccountState st = g.svc.stateOf(me).orElse(null);
        if (!self && (st == null || st.blockedEitherWay(subject))) {
            m.set(22, Ui.item(Material.BARRIER, "&cProfile unavailable", "&7This profile can't be shown right now."));
            g.backButton(m, 45, "where you were", back);
            g.closeButton(m, 53);
            return;
        }
        boolean online = self || g.online(p, subject);
        List<String> head = new ArrayList<>();
        head.add(online ? "&aOnline" : "&8Offline");
        g.titles.equippedTitleName(subject).ifPresent(t -> head.add("&7Title: &f" + t));
        g.titles.publicRank(subject).ifPresent(r -> head.add("&7Rank: &f" + r));
        if (self) {
            head.add("&7This is how others see you.");
        } else if (st != null && st.isFriend(subject)) {
            head.add("&7Friends since &f" + Ui.date(st.friend(subject).since()));
        }
        m.set(4, g.head(subject, Material.PLAYER_HEAD, "&6" + name, head, true));

        if (!self) {
            renderActions(m, p, me, subject, name, st, online, back);
        }

        if (!data.loaded) {
            m.set(22, Ui.item(Material.CLOCK, "&7Loading...", "&7Fetching statistics."));
        } else if (!data.statsVisible) {
            m.set(22, Ui.item(Material.BARRIER, "&7Statistics are private", "&7This player keeps their statistics", "&7to themselves."));
        } else if (data.sections.isEmpty()) {
            m.set(22, Ui.item(Material.GLASS_PANE, "&7No statistics yet", "&7Gamemode statistics appear here", "&7once a gamemode provides them."));
        } else {
            int i = 0;
            for (ProfileRegistry.Shown s : data.sections) {
                if (i >= SECTION_SLOTS.length) {
                    break;
                }
                List<String> lore = new ArrayList<>();
                for (String l : s.lines()) {
                    lore.add("&7" + l);
                }
                s.action().ifPresent(a -> {
                    lore.add("");
                    lore.add("&e" + Ui.clip(a.label().replaceAll("§.?", ""), 28));
                });
                var act = s.action();
                m.set(SECTION_SLOTS[i++], Ui.item(s.icon(), "&b" + s.title(), lore), act.isEmpty() ? null : (pl, c) -> {
                    g.sound(pl, Ui.Sfx.CLICK);
                    try {
                        act.get().handler().run(pl, subject);
                    } catch (RuntimeException | LinkageError ex) {
                        g.msg(pl, "&cThat action is unavailable right now.");
                    }
                });
            }
        }
        g.backButton(m, 45, "where you were", back);
        if (self) {
            m.set(46, Ui.item(Material.COMPARATOR, "&7Social Settings", "&7Change who can reach you."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.openSettings(pl);
            });
        }
        g.closeButton(m, 53);
    }

    private void renderActions(Menu m, Player p, UUID me, UUID subject, String name, AccountState st, boolean online, Runnable back) {
        boolean friend = st.isFriend(subject);
        if (friend) {
            m.set(10, Ui.item(Material.RED_DYE, "&cRemove Friend", "&7Ends the friendship."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.confirm(pl, "&cRemove friend?", Material.RED_DYE, "&cRemove &f" + name, List.of("&7You will no longer be friends."), () -> {
                    g.apply(pl, g.svc.removeFriend(me, subject));
                    g.openDashboard(pl);
                }, () -> open(pl, subject, name, back));
            });
        } else if (st.hasIncomingFrom(subject)) {
            m.set(10, Ui.item(Material.LIME_DYE, "&aAccept Request", "&7They sent you a friend request."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.apply(pl, g.svc.acceptFriend(me, subject));
            });
        } else if (st.hasOutgoingTo(subject)) {
            m.set(10, Ui.item(Material.MAP, "&eCancel Request", "&7Withdraw your friend request."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.apply(pl, g.svc.cancelFriend(me, subject));
            });
        } else {
            m.set(10, Ui.item(Material.LIME_DYE, "&aAdd Friend", "&7Send a friend request."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.apply(pl, g.svc.requestFriend(me, subject));
            });
        }
        m.set(12, Ui.item(Material.CAKE, "&dInvite to Party", online ? "&7Invite them to your party." : "&8They are not online."), (pl, c) -> {
            g.sound(pl, Ui.Sfx.CLICK);
            g.party.invite(pl, subject, name);
        });
        m.set(14, Ui.item(Material.BARRIER, "&4Block", "&7Stops requests and invitations."), (pl, c) -> {
            g.sound(pl, Ui.Sfx.CLICK);
            g.friends.confirmBlock(pl, subject, name, () -> open(pl, subject, name, back));
        });
        if (g.reports.available()) {
            m.set(16, Ui.item(Material.PAPER, "&6Report", "&7Report this player to staff."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                openReport(pl, subject, name, () -> open(pl, subject, name, back));
            });
        }
    }

    void openReport(Player p, UUID subject, String name, Runnable back) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        List<String> reasons = g.s().reportReasons;
        g.open(p, new Menu("report", me, 4, "&6Report " + Ui.clip(name, 12), m -> {
            m.border();
            String why = g.reports.reason();
            if (why != null) {
                m.set(13, Ui.item(Material.BARRIER, "&cReports unavailable", why));
                g.backButton(m, 27, "the profile", back);
                return;
            }
            m.set(4, Ui.item(Material.PAPER, "&6Choose a reason", "&7Your report goes to the staff", "&7through the server's report system."));
            int[] slots = {10, 11, 12, 13, 14, 15, 16};
            for (int i = 0; i < reasons.size() && i < slots.length; i++) {
                String reason = reasons.get(i);
                m.set(slots[i], Ui.item(Material.WRITABLE_BOOK, "&e" + reason, "&7Click to send this report."), (pl, c) -> {
                    g.sound(pl, Ui.Sfx.CLICK);
                    g.confirm(pl, "&6Send report?", Material.PAPER, "&6Report &f" + name, List.of("&7Reason: &f" + reason), () -> {
                        boolean ok = g.reports.submit(pl, name, reason);
                        g.msg(pl, ok ? "&aYour report was handed to the staff report system." : "&cThe report could not be sent right now.");
                        g.sound(pl, ok ? Ui.Sfx.OK : Ui.Sfx.ERROR);
                        back.run();
                    }, () -> openReport(pl, subject, name, back));
                });
            }
            g.backButton(m, 27, "the profile", back);
            g.closeButton(m, 35);
        }));
    }
}
