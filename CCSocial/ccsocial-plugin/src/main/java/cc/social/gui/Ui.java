package cc.social.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * CCSocial item and text helpers. Palette (shared with the other CCSMP menus): aqua headings, white values, gray text, green
 * for available/on, red for unavailable/danger, gold for favourites and the selected state, light-blue glass borders. Only
 * vanilla items that existed before 1.16.5 and in 1.8 (so Eaglercraft draws them too); no resource pack; ASCII text only; names
 * and tooltips are wrapped and clipped so a long username can never widen or break a tooltip. Menu items are cosmetic: they
 * are marked so that a stray copy can be recognised and removed, and are never handed to a player.
 */
public final class Ui {
    public static final String AQUA = "&b";
    public static final String WHITE = "&f";
    public static final String GOLD = "&6";
    public static final String GRAY = "&7";
    public static final String DARK = "&8";
    public static final String GREEN = "&a";
    public static final String RED = "&c";
    public static final String PINK = "&d";
    public static final String YELLOW = "&e";

    public static final int WRAP = 30;
    public static final int MAX_LORE = 12;
    public static final int MAX_TITLE = 32;

    private static volatile NamespacedKey mark;

    private Ui() {
    }

    public static void init(NamespacedKey key) {
        mark = key;
    }

    public static boolean isMenuItem(ItemStack it) {
        NamespacedKey k = mark;
        if (k == null || it == null || !it.hasItemMeta()) {
            return false;
        }
        try {
            return it.getItemMeta().getPersistentDataContainer().has(k, PersistentDataType.BYTE);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }

    public static String plain(String s) {
        return ChatColor.stripColor(color(s));
    }

    /** Inventory titles stay within 32 characters including colour codes (1.8 clients, Eaglercraft). */
    public static String title(String legacy) {
        String t = color(legacy);
        if (t.length() <= MAX_TITLE) {
            return t;
        }
        String p = plain(legacy);
        return color("&b" + (p.length() > 28 ? p.substring(0, 28) : p));
    }

    public static ItemStack item(Material m, String name, String... lore) {
        return item(m, 1, false, name, List.of(lore));
    }

    public static ItemStack item(Material m, String name, List<String> lore) {
        return item(m, 1, false, name, lore);
    }

    public static ItemStack glow(Material m, String name, List<String> lore) {
        return item(m, 1, true, name, lore);
    }

    public static ItemStack item(Material m, int amount, boolean glow, String name, List<String> lore) {
        ItemStack it = new ItemStack(m, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = it.getItemMeta();
        if (meta == null) {
            return it;
        }
        style(meta, name, lore, glow);
        it.setItemMeta(meta);
        return it;
    }

    /** A player head (the owner's skin on Java; Eaglercraft shows the default head). With heads disabled in config, {@code fallback} is used instead. */
    public static ItemStack head(boolean heads, Material fallback, UUID owner, String name, List<String> lore, boolean glow) {
        if (!heads || owner == null) {
            return item(fallback, 1, glow, name, lore);
        }
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = it.getItemMeta();
        if (meta instanceof SkullMeta sm) {
            sm.setOwningPlayer(Bukkit.getOfflinePlayer(owner));
            style(sm, name, lore, glow);
            it.setItemMeta(sm);
        }
        return it;
    }

    private static void style(ItemMeta meta, String name, List<String> lore, boolean glow) {
        meta.setDisplayName(color(clip(name, 40)));
        List<String> out = new ArrayList<>();
        for (String l : lore) {
            if (out.size() >= MAX_LORE) {
                break;
            }
            if (l == null || l.isEmpty()) {
                out.add(color("&r"));
                continue;
            }
            for (String w : wrap(l, WRAP)) {
                if (out.size() < MAX_LORE) {
                    out.add(color(w));
                }
            }
        }
        meta.setLore(out);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ADDITIONAL_TOOLTIP, ItemFlag.HIDE_UNBREAKABLE);
        if (glow) {
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        }
        NamespacedKey k = mark;
        if (k != null) {
            try {
                meta.getPersistentDataContainer().set(k, PersistentDataType.BYTE, (byte) 1);
            } catch (RuntimeException ignored) {
                // the marker is a second line of defence; every click is already cancelled
            }
        }
    }

    /** Clips a (coloured) name to {@code max} visible characters. */
    public static String clip(String s, int max) {
        String p = plain(s);
        if (p.length() <= max) {
            return s;
        }
        String lead = leadingCodes(s);
        return lead + p.substring(0, Math.max(1, max - 2)) + "..";
    }

    static String leadingCodes(String s) {
        StringBuilder b = new StringBuilder();
        int i = 0;
        while (i + 1 < s.length() && s.charAt(i) == '&') {
            b.append(s, i, i + 2);
            i += 2;
        }
        return b.toString();
    }

    /** Word-wraps one lore line; continuation lines keep the line's leading colour. */
    public static List<String> wrap(String line, int width) {
        String lead = leadingCodes(line);
        String body = line.substring(lead.length());
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int visible = 0;
        for (String word : body.split(" ", -1)) {
            int len = plain(word).length();
            if (visible > 0 && visible + 1 + len > width) {
                out.add(lead + cur);
                cur = new StringBuilder();
                visible = 0;
            }
            if (visible > 0) {
                cur.append(' ');
                visible++;
            }
            cur.append(word);
            visible += len;
        }
        out.add(lead + cur);
        return out;
    }

    public static ItemStack filler() {
        return item(Material.LIGHT_BLUE_STAINED_GLASS_PANE, " ");
    }

    public static ItemStack dim() {
        return item(Material.GRAY_STAINED_GLASS_PANE, " ");
    }

    /** "2d 3h", "5m", "40s". */
    public static String span(long millis) {
        long s = Math.max(0, millis / 1000);
        if (s >= 86_400) {
            return (s / 86_400) + "d " + ((s % 86_400) / 3600) + "h";
        }
        if (s >= 3600) {
            return (s / 3600) + "h " + ((s % 3600) / 60) + "m";
        }
        if (s >= 60) {
            return (s / 60) + "m " + (s % 60) + "s";
        }
        return s + "s";
    }

    public static String date(long millis) {
        java.time.LocalDate d = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate();
        return d.getYear() + "-" + (d.getMonthValue() < 10 ? "0" : "") + d.getMonthValue() + "-" + (d.getDayOfMonth() < 10 ? "0" : "") + d.getDayOfMonth();
    }

    // ------------------------------------------------------------------------------------------------ sounds

    public enum Sfx { OPEN, CLICK, OK, ERROR, PAGE }

    public static void sound(Player p, boolean enabled, Sfx s) {
        if (!enabled) {
            return;
        }
        try {
            switch (s) {
                case OPEN -> p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.5f, 1.4f);
                case CLICK -> p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
                case PAGE -> p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.6f, 1.0f);
                case OK -> p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.3f);
                case ERROR -> p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1.0f);
            }
        } catch (RuntimeException ignored) {
            // sounds are cosmetic
        }
    }
}
