package cc.social.gui;

import cc.social.model.AccountState;
import cc.social.model.Entries;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * Player finder. With no query it lists verified players online that the viewer may see (no vanished, blocked or hidden
 * players). With a query it searches known usernames; results are limited to public names and never reveal who blocked whom.
 */
final class SearchGui {
    private final Gui g;

    SearchGui(Gui g) {
        this.g = g;
    }

    void open(Player p, String query) {
        UUID me = g.account(p);
        if (me == null) {
            return;
        }
        String q = query == null ? "" : query.trim();
        if (!q.isEmpty() && q.length() < g.s().searchMinChars) {
            g.msg(p, "&cType at least " + g.s().searchMinChars + " characters to search.");
            return;
        }
        if (q.isEmpty()) {
            show(p, me, "", null);
            return;
        }
        g.svc.search(q).thenAccept(found -> show(p, me, q, found));
    }

    private void show(Player p, UUID me, String q, List<Entries.Known> found) {
        if (!p.isOnline()) {
            return;
        }
        int[] page = {0};
        g.open(p, new Menu("search", me, 6, q.isEmpty() ? "&bPlayers Online" : "&bSearch: " + Ui.clip(q, 14), m -> {
            m.border();
            AccountState st = g.svc.stateOf(me).orElse(null);
            List<Entries.Known> list = new ArrayList<>();
            if (found == null) {
                for (Player other : org.bukkit.Bukkit.getOnlinePlayers()) {
                    UUID id = g.svc.identity().verified(other).orElse(null);
                    if (id != null && !id.equals(me) && g.online(p, id) && (st == null || !st.blockedEitherWay(id))) {
                        list.add(new Entries.Known(id, other.getName(), g.svc.now()));
                    }
                }
            } else {
                for (Entries.Known k : found) {
                    if (!k.id().equals(me) && (st == null || !st.blockedEitherWay(k.id()))) {
                        list.add(k);
                    }
                }
            }
            list.sort(java.util.Comparator.comparing(k -> k.name().toLowerCase(Locale.ROOT)));
            g.paged(m, p, list, page[0], v -> page[0] = v, k -> {
                boolean friend = st != null && st.isFriend(k.id());
                List<String> lore = new ArrayList<>();
                lore.add(g.online(p, k.id()) ? "&aOnline" : "&8Offline");
                if (friend) {
                    lore.add("&aFriend");
                }
                lore.add("");
                lore.add("&eClick &7to view profile.");
                return g.head(k.id(), Material.PLAYER_HEAD, "&f" + k.name(), lore, friend);
            }, (pl, k, c) -> {
                g.sound(pl, Ui.Sfx.CLICK);
                g.profile.open(pl, k.id(), k.name(), () -> open(pl, q));
            }, Ui.item(Material.GLASS_PANE, q.isEmpty() ? "&7Nobody else is online" : "&7No players found",
                    q.isEmpty() ? "&7Search by name: &e/social find <name>" : "&7Try a different spelling."));
            g.backButton(m, 45, "the dashboard", () -> g.openDashboard(p));
            m.set(46, Ui.item(Material.COMPASS, "&bSearch by name", "&7Type &e/social find <name>", "&7to search every known player."));
            g.closeButton(m, 53);
        }));
    }
}
