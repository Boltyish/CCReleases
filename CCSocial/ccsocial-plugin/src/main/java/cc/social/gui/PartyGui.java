package cc.social.gui;

import cc.social.api.PartyView;
import cc.social.core.Lang;
import cc.social.core.Parties;
import cc.social.model.AccountState;
import cc.social.model.Entries;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Party overview, member options, the friend invite picker and incoming invitations. */
final class PartyGui {
    private final Gui g;

    PartyGui(Gui g) {
        this.g = g;
    }

    private void say(Player p, Parties.Result r, String name) {
        g.msg(p, Lang.party(r.status(), name, g.s()));
        g.sound(p, r.ok() ? Ui.Sfx.OK : Ui.Sfx.ERROR);
    }

    void invite(Player p, UUID target, String name) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        say(p, g.svc.parties().invite(me, target), name);
    }

    void open(Player p) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        int[] page = {0};
        g.open(p, new Menu("party", me, 6, "&dParty", m -> {
            m.border();
            PartyView v = g.svc.parties().viewOf(me).orElse(null);
            int invites = g.svc.parties().invitesFor(me).size();
            if (v == null) {
                m.set(22, Ui.item(Material.CAKE, "&dYou are not in a party", "&7Parties are temporary groups for", "&7playing together. They end when the",
                        "&7server restarts.", "", "&eCreate one below, or accept an invitation."));
                m.set(20, Ui.item(Material.LIME_DYE, "&aCreate Party", "&7Start a new party. You will be", "&7the leader."), (pl, c) -> {
                    g.sound(pl, Ui.Sfx.CLICK);
                    say(pl, g.svc.parties().create(me), null);
                });
                m.set(24, Ui.item(Material.WRITABLE_BOOK, 1, invites > 0, invites > 0 ? "&eInvitations &7(" + invites + ")" : "&bInvitations",
                        List.of("&7Party invitations you have received.")), (pl, c) -> {
                    g.sound(pl, Ui.Sfx.CLICK);
                    openInvites(pl);
                });
                g.backButton(m, 45, "the dashboard", () -> g.openDashboard(p));
                g.closeButton(m, 53);
                return;
            }
            boolean leader = v.isLeader(me);
            List<UUID> members = new ArrayList<>(v.members());
            members.remove(v.leader());
            members.add(0, v.leader());
            g.paged(m, p, members, page[0], x -> page[0] = x, id -> {
                String name = g.display(g.svc.knownName(id).orElse(""));
                List<String> lore = new ArrayList<>();
                boolean disc = g.svc.parties().isDisconnected(id);
                lore.add(id.equals(v.leader()) ? "&6Party leader" : "&7Member");
                if (disc) {
                    lore.add("&cDisconnected &7- rejoin window: &f" + Ui.span(g.svc.parties().graceLeft(id)));
                } else if (id.equals(me) || g.online(p, id)) {
                    lore.add("&aOnline");
                }
                if (leader && !id.equals(me)) {
                    lore.add("");
                    lore.add("&eClick &7for options.");
                }
                return g.head(id, Material.PLAYER_HEAD, (id.equals(v.leader()) ? "&6" : "&f") + name + (id.equals(me) ? " &7(you)" : ""), lore,
                        id.equals(v.leader()));
            }, (pl, id, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                if (id.equals(me)) {
                    return;
                }
                if (leader) {
                    openMember(pl, id);
                } else {
                    g.profile.open(pl, id, g.svc.knownName(id).orElse(""), () -> open(pl));
                }
            }, Ui.item(Material.GLASS_PANE, "&7Empty", "&7Nobody here."));
            m.set(4, Ui.item(Material.CAKE, "&dYour Party", "&7Members: &f" + v.size() + "&7/" + v.capacity(),
                    g.s().chatEnabled ? "&7Chat: &e/pc <message>" : "&7Party chat is turned off."));
            g.backButton(m, 45, "the dashboard", () -> g.openDashboard(p));
            boolean canInvite = leader || g.s().membersCanInvite;
            if (canInvite) {
                m.set(46, Ui.item(Material.PLAYER_HEAD, "&aInvite Friends", "&7Invite one of your friends who", "&7is online."), (pl, c) -> {
                    g.sound(pl, Ui.Sfx.CLICK);
                    openPicker(pl);
                });
            }
            m.set(52, Ui.item(Material.OAK_DOOR, "&cLeave Party", leader ? "&7Leadership passes to the next member." : "&7You will leave this party."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.confirm(pl, "&cLeave party?", Material.OAK_DOOR, "&cLeave your party", List.of("&7You can be invited again later."), () -> {
                    say(pl, g.svc.parties().leave(me), null);
                    open(pl);
                }, () -> open(pl));
            });
            if (leader) {
                m.set(51, Ui.item(Material.TNT, "&4Disband Party", "&7Ends the party for everyone."), (pl, c) -> {
                    g.sound(pl, Ui.Sfx.CLICK);
                    g.confirm(pl, "&4Disband party?", Material.TNT, "&4Disband the party", List.of("&7Everyone is removed."), () -> {
                        say(pl, g.svc.parties().disband(me), null);
                        open(pl);
                    }, () -> open(pl));
                });
            }
            g.closeButton(m, 53);
        }));
    }

    private void openMember(Player p, UUID target) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        String name = g.display(g.svc.knownName(target).orElse(""));
        g.open(p, new Menu("party-member", me, 3, "&dMember", m -> {
            m.border();
            if (!g.svc.parties().sameParty(me, target) || !g.svc.parties().isLeader(me)) {
                m.set(13, Ui.item(Material.BARRIER, "&cNot available", "&7That member is no longer in", "&7your party."));
                g.backButton(m, 18, "the party", () -> open(p));
                return;
            }
            m.set(4, g.head(target, Material.PLAYER_HEAD, "&f" + name, List.of("&7Party member"), false));
            m.set(10, Ui.item(Material.PLAYER_HEAD, "&6View Profile", "&7See their profile."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.profile.open(pl, target, name, () -> openMember(pl, target));
            });
            m.set(12, Ui.item(Material.GOLDEN_HELMET, "&6Make Leader", "&7Hand the party to them."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.confirm(pl, "&6Promote?", Material.GOLDEN_HELMET, "&6Make &f" + name + " &6leader", List.of("&7You stay in the party as a member."), () -> {
                    say(pl, g.svc.parties().promote(me, target), name);
                    open(pl);
                }, () -> openMember(pl, target));
            });
            m.set(14, Ui.item(Material.RED_DYE, "&cRemove from Party", "&7They can be invited again."), (pl, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.confirm(pl, "&cRemove member?", Material.RED_DYE, "&cRemove &f" + name, List.of("&7They leave the party."), () -> {
                    say(pl, g.svc.parties().kick(me, target), name);
                    open(pl);
                }, () -> openMember(pl, target));
            });
            g.backButton(m, 18, "the party", () -> open(p));
            g.closeButton(m, 26);
        }));
    }

    void openPicker(Player p) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        int[] page = {0};
        g.open(p, new Menu("party-invite", me, 6, "&dInvite Friends", m -> {
            m.border();
            AccountState st = g.svc.stateOf(me).orElse(null);
            List<Entries.Friend> candidates = new ArrayList<>();
            if (st != null) {
                for (Entries.Friend f : st.friends()) {
                    if (g.online(p, f.id()) && !g.svc.parties().sameParty(me, f.id())) {
                        candidates.add(f);
                    }
                }
            }
            candidates.sort(java.util.Comparator.comparing((Entries.Friend f) -> !f.favorite()).thenComparing(f -> g.display(f.name()).toLowerCase(java.util.Locale.ROOT)));
            g.paged(m, p, candidates, page[0], v -> page[0] = v, f -> g.head(f.id(), Material.PLAYER_HEAD, "&a" + g.display(f.name()),
                    List.of("&aOnline", "", "&eClick &7to invite."), f.favorite()), (pl, f, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                invite(pl, f.id(), f.name());
            }, Ui.item(Material.GLASS_PANE, "&7No friends to invite", "&7None of your friends are online", "&7and free.",
                    "&7Others: &e/party invite <name>"));
            g.backButton(m, 45, "the party", () -> open(p));
            g.closeButton(m, 53);
        }));
    }

    void openInvites(Player p) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        int[] page = {0};
        g.open(p, new Menu("party-invites", me, 6, "&dParty Invitations", m -> {
            m.border();
            List<Parties.InviteView> list = g.svc.parties().invitesFor(me);
            long now = g.svc.now();
            g.paged(m, p, list, page[0], v -> page[0] = v, iv -> g.head(iv.inviter(), Material.PLAYER_HEAD,
                    "&f" + g.display(g.svc.knownName(iv.inviter()).orElse("")), List.of("&7Expires in &f" + Ui.span(Math.max(0, iv.expiresAt() - now)), "",
                            "&aLeft-click &7to join", "&cRight-click &7to decline"), true), (pl, iv, c) -> {
                String n = g.svc.knownName(iv.inviter()).orElse("");
                Parties.Result r = c == org.bukkit.event.inventory.ClickType.RIGHT ? g.svc.parties().decline(me, iv.inviter())
                        : g.svc.parties().accept(me, iv.inviter());
                say(pl, r, n);
                if (r.ok() && c != org.bukkit.event.inventory.ClickType.RIGHT) {
                    open(pl);
                } else {
                    m.render();
                }
            }, Ui.item(Material.GLASS_PANE, "&7No invitations", "&7Invitations last " + (g.s().inviteExpiryMillis / 1000) + " seconds."));
            g.backButton(m, 45, "the party", () -> open(p));
            g.closeButton(m, 53);
        }));
    }
}
