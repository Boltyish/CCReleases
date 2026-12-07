package cc.social.command;

import cc.social.Settings;
import cc.social.core.Lang;
import cc.social.core.Parties;
import cc.social.core.SocialService;
import cc.social.gui.Gui;
import cc.social.gui.Ui;
import cc.social.model.AccountState;
import cc.social.model.Entries;
import cc.social.model.Op;
import cc.social.model.Status;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/**
 * Executor and tab completer for /social, /friend(s), /party, /pc and /profile. Every command: players only (except
 * {@code /social admin}), verified account only, permission-checked, rate-limited by the service. Tab completion offers only
 * names the player may legitimately know: visible online players, their own friends, requests and blocks, and their party.
 */
public final class SocialCommands implements CommandExecutor, TabCompleter {
    private static final java.util.regex.Pattern NAME = java.util.regex.Pattern.compile("[A-Za-z0-9_.]{2,24}");

    private final SocialService svc;
    private final Gui gui;
    private final AdminCommand admin;

    public SocialCommands(SocialService svc, Gui gui, AdminCommand admin) {
        this.svc = svc;
        this.gui = gui;
        this.admin = admin;
    }

    private Settings s() {
        return svc.settings();
    }

    private void tell(CommandSender to, String msg) {
        to.sendMessage(Ui.color(s().prefix + msg));
    }

    private boolean denied(Player p, String node) {
        if (p.hasPermission(node)) {
            return false;
        }
        tell(p, "&cYou don't have permission to do that.");
        return true;
    }

    private UUID account(Player p) {
        UUID id = svc.identity().verified(p).orElse(null);
        if (id == null) {
            tell(p, svc.identity().authHealthy() ? "&cPlease log in first, then try again." : "&cAccount verification is unavailable right now, so social features are paused.");
        }
        return id;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (name.equals("social") && a.length >= 1 && a[0].equalsIgnoreCase("admin")) {
            admin.run(sender, java.util.Arrays.copyOfRange(a, 1, a.length));
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("CCSocial: this command is for players. Console: /social admin <status|diagnostics|reload|integrations|storage|migrations>");
            return true;
        }
        if (denied(p, "ccsocial.use")) {
            return true;
        }
        UUID me = account(p);
        if (me == null) {
            return true;
        }
        switch (name) {
            case "friend", "friends" -> friend(p, me, a);
            case "party" -> party(p, me, a);
            case "pc" -> partyChat(p, a);
            case "profile" -> profile(p, me, a, 0);
            default -> social(p, me, a);
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------------ /social

    private void social(Player p, UUID me, String[] a) {
        if (a.length == 0) {
            gui.openDashboard(p);
            return;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "friends" -> friend(p, me, new String[0]);
            case "requests" -> gui.openRequests(p);
            case "party" -> gui.openParty(p);
            case "invites" -> gui.openPartyInvites(p);
            case "settings", "privacy" -> gui.openSettings(p);
            case "blocked" -> gui.openBlocked(p);
            case "profile" -> profile(p, me, a, 1);
            case "find", "search" -> {
                if (denied(p, "ccsocial.profile")) {
                    return;
                }
                gui.openSearch(p, a.length > 1 ? a[1] : null);
            }
            case "block" -> block(p, me, a, 1, true);
            case "unblock" -> block(p, me, a, 1, false);
            case "report" -> {
                if (a.length < 2 || !NAME.matcher(a[1]).matches()) {
                    tell(p, "&7Usage: &e/social report <player>");
                    return;
                }
                target(p, a[1], (id, n) -> gui.openReport(p, id, n));
            }
            case "help", "?" -> help(p);
            default -> {
                tell(p, "&cUnknown option. &7Try &e/social help");
            }
        }
    }

    private void help(Player p) {
        p.sendMessage(Ui.color("&b&lCCSocial &7- commands"));
        for (String l : new String[] {"/social &7- open the social menu", "/friend add <name> &7- send a friend request", "/friend accept|deny [name]",
                "/friend remove <name>  &7/friend list", "/party create|invite|accept|leave ...", "/pc <message> &7- party chat", "/profile [name]",
                "/social settings &7- privacy and notifications", "/social block <name>  &7/social unblock <name>"}) {
            p.sendMessage(Ui.color("&8 - &e" + l));
        }
    }

    // ------------------------------------------------------------------------------------------------ name handling

    /** Resolves a known username (case-insensitive) to its account; tells the player when it is unknown. */
    private void target(Player p, String name, BiConsumer<UUID, String> then) {
        if (!NAME.matcher(name).matches()) {
            tell(p, "&cThat is not a valid player name.");
            return;
        }
        svc.resolve(name).thenAccept(o -> {
            if (!p.isOnline()) {
                return;
            }
            if (o.isEmpty()) {
                tell(p, Lang.describe(Op.of(Status.UNKNOWN_PLAYER), s()));
            } else {
                then.accept(o.get().id(), o.get().name());
            }
        });
    }

    private void result(Player p, CompletableFuture<Op> f) {
        f.thenAccept(op -> {
            if (p.isOnline()) {
                tell(p, Lang.describe(op, s()));
            }
        });
    }

    // ------------------------------------------------------------------------------------------------ /friend

    private void friend(Player p, UUID me, String[] a) {
        if (denied(p, "ccsocial.friends")) {
            return;
        }
        if (a.length == 0 || a[0].equalsIgnoreCase("list")) {
            gui.openFriends(p);
            return;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        String arg = a.length > 1 ? a[1] : null;
        switch (sub) {
            case "add", "request", "invite" -> {
                if (arg == null) {
                    tell(p, "&7Usage: &e/friend add <name>");
                    return;
                }
                target(p, arg, (id, n) -> result(p, svc.requestFriend(me, id)));
            }
            case "accept", "deny", "decline" -> incoming(p, me, sub.equals("accept"), arg);
            case "cancel" -> {
                if (arg == null) {
                    gui.openRequests(p);
                    return;
                }
                target(p, arg, (id, n) -> result(p, svc.cancelFriend(me, id)));
            }
            case "remove", "delete", "unfriend" -> {
                if (arg == null) {
                    tell(p, "&7Usage: &e/friend remove <name>");
                    return;
                }
                target(p, arg, (id, n) -> result(p, svc.removeFriend(me, id)));
            }
            case "favorite", "fav", "star" -> favorite(p, me, arg, true);
            case "unfavorite", "unfav", "unstar" -> favorite(p, me, arg, false);
            case "requests" -> gui.openRequests(p);
            case "block" -> block(p, me, a, 1, true);
            case "unblock" -> block(p, me, a, 1, false);
            case "help", "?" -> help(p);
            default -> tell(p, "&cUnknown option. &7Try &e/friend help");
        }
    }

    private void favorite(Player p, UUID me, String arg, boolean on) {
        if (arg == null) {
            tell(p, "&7Usage: &e/friend " + (on ? "favorite" : "unfavorite") + " <name>");
            return;
        }
        target(p, arg, (id, n) -> result(p, svc.setFavorite(me, id, on)));
    }

    private void incoming(Player p, UUID me, boolean accept, String arg) {
        AccountState st = svc.stateOf(me).orElse(null);
        if (st == null) {
            tell(p, "&cYour social data is still loading. Try again in a moment.");
            return;
        }
        UUID from = null;
        if (arg == null) {
            if (st.incoming().size() == 1) {
                from = st.incoming().get(0).other();
            } else {
                gui.openRequests(p);
                return;
            }
        } else {
            for (Entries.Request r : st.incoming()) {
                if (r.name() != null && r.name().equalsIgnoreCase(arg)) {
                    from = r.other();
                }
            }
            if (from == null) {
                tell(p, Lang.describe(Op.of(Status.NO_SUCH_REQUEST, null, arg), s()));
                return;
            }
        }
        result(p, accept ? svc.acceptFriend(me, from) : svc.denyFriend(me, from));
    }

    private void block(Player p, UUID me, String[] a, int idx, boolean block) {
        if (denied(p, "ccsocial.block")) {
            return;
        }
        if (a.length <= idx) {
            tell(p, "&7Usage: &e/social " + (block ? "block" : "unblock") + " <name>");
            return;
        }
        target(p, a[idx], (id, n) -> result(p, block ? svc.block(me, id) : svc.unblock(me, id)));
    }

    // ------------------------------------------------------------------------------------------------ /party

    private void party(Player p, UUID me, String[] a) {
        if (denied(p, "ccsocial.party")) {
            return;
        }
        Parties parties = svc.parties();
        if (a.length == 0) {
            gui.openParty(p);
            return;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        String arg = a.length > 1 ? a[1] : null;
        switch (sub) {
            case "create" -> say(p, parties.create(me), null);
            case "invite" -> {
                if (arg == null) {
                    gui.openParty(p);
                    return;
                }
                UUID t = onlineByName(p, arg);
                if (t == null) {
                    tell(p, Lang.party(Parties.PStatus.TARGET_NOT_FOUND, arg, s()));
                    return;
                }
                say(p, parties.invite(me, t), arg);
            }
            case "accept", "join", "decline", "deny" -> {
                boolean accept = sub.equals("accept") || sub.equals("join");
                UUID from = null;
                List<Parties.InviteView> ivs = parties.invitesFor(me);
                if (arg == null) {
                    if (ivs.size() == 1) {
                        from = ivs.get(0).inviter();
                    } else {
                        gui.openPartyInvites(p);
                        return;
                    }
                } else {
                    for (Parties.InviteView iv : ivs) {
                        if (svc.knownName(iv.inviter()).map(n -> n.equalsIgnoreCase(arg)).orElse(false)) {
                            from = iv.inviter();
                        }
                    }
                    if (from == null) {
                        tell(p, Lang.party(Parties.PStatus.NO_INVITE, arg, s()));
                        return;
                    }
                }
                say(p, accept ? parties.accept(me, from) : parties.decline(me, from), arg);
            }
            case "leave" -> say(p, parties.leave(me), null);
            case "disband" -> say(p, parties.disband(me), null);
            case "kick", "promote" -> {
                if (arg == null) {
                    tell(p, "&7Usage: &e/party " + sub + " <name>");
                    return;
                }
                UUID t = null;
                var view = parties.viewOf(me);
                if (view.isPresent()) {
                    for (UUID m : view.get().members()) {
                        if (svc.knownName(m).map(n -> n.equalsIgnoreCase(arg)).orElse(false)) {
                            t = m;
                        }
                    }
                }
                if (t == null) {
                    tell(p, Lang.party(Parties.PStatus.NOT_MEMBER, arg, s()));
                    return;
                }
                say(p, sub.equals("kick") ? parties.kick(me, t) : parties.promote(me, t), arg);
            }
            case "list", "info" -> gui.openParty(p);
            case "invites" -> gui.openPartyInvites(p);
            case "chat" -> partyChat(p, java.util.Arrays.copyOfRange(a, 1, a.length));
            case "help", "?" -> help(p);
            default -> tell(p, "&cUnknown option. &7Try &e/party help");
        }
    }

    private void say(Player p, Parties.Result r, String name) {
        tell(p, Lang.party(r.status(), name, s()));
    }

    /** Exact (case-insensitive) match among players this player may see online. */
    private UUID onlineByName(Player viewer, String name) {
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.getName().equalsIgnoreCase(name) && !o.equals(viewer)) {
                UUID id = svc.identity().verified(o).orElse(null);
                if (id != null && svc.presence().visibleOnline(viewer, id)) {
                    return id;
                }
            }
        }
        return null;
    }

    private void partyChat(Player p, String[] a) {
        if (denied(p, "ccsocial.party.chat")) {
            return;
        }
        if (a.length == 0) {
            tell(p, "&7Usage: &e/pc <message>");
            return;
        }
        var out = svc.partyChat(p, String.join(" ", a));
        switch (out.result()) {
            case SENT -> { }
            case NOT_VERIFIED -> tell(p, "&cPlease log in first, then try again.");
            case NOT_IN_PARTY -> tell(p, Lang.party(Parties.PStatus.NOT_IN_PARTY, null, s()));
            case DISABLED -> tell(p, "&cParty chat is unavailable right now" + (out.detail().isEmpty() ? "." : " (" + out.detail() + ")."));
            case MUTED -> tell(p, "&cYou can't send party messages while muted.");
            case RATE_LIMITED -> tell(p, "&cSlow down a little.");
            case EMPTY -> tell(p, "&7Usage: &e/pc <message>");
        }
    }

    // ------------------------------------------------------------------------------------------------ /profile

    private void profile(Player p, UUID me, String[] a, int idx) {
        if (denied(p, "ccsocial.profile")) {
            return;
        }
        if (a.length <= idx) {
            gui.openProfile(p, me, p.getName());
            return;
        }
        target(p, a[idx], (id, n) -> gui.openProfile(p, id, n));
    }

    // ------------------------------------------------------------------------------------------------ tab completion

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] a) {
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (!(sender instanceof Player p)) {
            return name.equals("social") && a.length >= 1 && a[0].equalsIgnoreCase("admin") && a.length == 2 ? filter(AdminCommand.SUBS, a[1])
                    : name.equals("social") && a.length == 1 ? filter(List.of("admin"), a[0]) : List.of();
        }
        UUID me = svc.identity().verified(p).orElse(null);
        if (me == null || !p.hasPermission("ccsocial.use")) {
            return List.of();
        }
        AccountState st = svc.stateOf(me).orElse(null);
        String cur = a.length == 0 ? "" : a[a.length - 1];
        switch (name) {
            case "friend", "friends" -> {
                if (a.length == 1) {
                    return filter(List.of("add", "accept", "deny", "cancel", "remove", "favorite", "unfavorite", "list", "requests", "block", "unblock", "help"), cur);
                }
                if (a.length == 2 && st != null) {
                    return switch (a[0].toLowerCase(Locale.ROOT)) {
                        case "add", "request", "invite" -> filter(svc.visibleOnlineNames(p), cur);
                        case "accept", "deny", "decline" -> filter(st.incoming().stream().map(Entries.Request::name).toList(), cur);
                        case "cancel" -> filter(st.outgoing().stream().map(Entries.Request::name).toList(), cur);
                        case "remove", "delete", "unfriend", "favorite", "fav", "star", "unfavorite", "unfav", "unstar" ->
                                filter(st.friends().stream().map(Entries.Friend::name).toList(), cur);
                        case "block" -> filter(svc.visibleOnlineNames(p), cur);
                        case "unblock" -> filter(st.blocked().stream().map(Entries.Blocked::name).toList(), cur);
                        default -> List.of();
                    };
                }
            }
            case "party" -> {
                if (a.length == 1) {
                    return filter(List.of("create", "invite", "accept", "decline", "leave", "kick", "promote", "disband", "list", "invites", "chat", "help"), cur);
                }
                if (a.length == 2) {
                    return switch (a[0].toLowerCase(Locale.ROOT)) {
                        case "invite" -> filter(svc.visibleOnlineNames(p), cur);
                        case "accept", "join", "decline", "deny" -> filter(svc.parties().invitesFor(me).stream()
                                .map(iv -> svc.knownName(iv.inviter()).orElse("")).filter(n -> !n.isEmpty()).toList(), cur);
                        case "kick", "promote" -> filter(svc.parties().viewOf(me).map(v -> v.members().stream().filter(m -> !m.equals(me))
                                .map(m -> svc.knownName(m).orElse("")).filter(n -> !n.isEmpty()).toList()).orElse(List.of()), cur);
                        default -> List.of();
                    };
                }
            }
            case "profile" -> {
                if (a.length == 1) {
                    return filter(svc.visibleOnlineNames(p), cur);
                }
            }
            case "social" -> {
                if (a.length == 1) {
                    List<String> subs = new ArrayList<>(List.of("friends", "requests", "party", "invites", "settings", "blocked", "profile", "find", "block", "unblock", "report", "help"));
                    if (admin.allowed(p)) {
                        subs.add("admin");
                    }
                    return filter(subs, cur);
                }
                if (a.length == 2) {
                    switch (a[0].toLowerCase(Locale.ROOT)) {
                        case "admin" -> {
                            return admin.allowed(p) ? filter(AdminCommand.SUBS, cur) : List.of();
                        }
                        case "profile", "find", "block", "report" -> {
                            return filter(svc.visibleOnlineNames(p), cur);
                        }
                        case "unblock" -> {
                            return st == null ? List.of() : filter(st.blocked().stream().map(Entries.Blocked::name).toList(), cur);
                        }
                        default -> {
                            return List.of();
                        }
                    }
                }
            }
            default -> {
            }
        }
        return List.of();
    }

    private static List<String> filter(List<String> options, String prefix) {
        String low = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : options) {
            if (o != null && o.toLowerCase(Locale.ROOT).startsWith(low)) {
                out.add(o);
            }
        }
        return out;
    }
}
