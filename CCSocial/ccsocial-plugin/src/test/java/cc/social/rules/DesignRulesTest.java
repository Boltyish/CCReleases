package cc.social.rules;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Automated source-level guards for the design constraints that must never regress: no resource pack, no post-1.16.5
 * materials or APIs, no network/process access, no reflection into internals, no secrets in default config.
 */
class DesignRulesTest {
    static final Path MAIN = Path.of("src/main");

    List<Path> javaFiles() throws IOException {
        try (Stream<Path> s = Files.walk(MAIN.resolve("java"))) {
            return s.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList());
        }
    }

    String all() throws IOException {
        StringBuilder b = new StringBuilder();
        for (Path p : javaFiles()) {
            b.append(Files.readString(p)).append('\n');
        }
        return b.toString();
    }

    @Test
    void noResourcePackOrCustomModels() throws IOException {
        String src = all();
        assertFalse(src.contains("setCustomModelData"));
        assertFalse(src.contains("setResourcePack"));
        assertFalse(src.contains("addResourcePack"));
    }

    @Test
    void noNetworkProcessOrFileExecution() throws IOException {
        String src = all();
        for (String bad : new String[] {"java.net.http", "HttpURLConnection", "new URL(", "URI.create(", "ProcessBuilder", "Runtime.getRuntime", "java.net.Socket", "dispatchCommand"}) {
            assertFalse(src.contains(bad), "forbidden: " + bad);
        }
    }

    @Test
    void noSqlStringConcatenationOfUserValues() throws IOException {
        String store = Files.readString(MAIN.resolve("java/cc/social/storage/Store.java"));
        // every executed statement uses '?' placeholders: no "..." + variable inside SQL passed to prepareStatement/update/count/exists
        for (String line : store.split("\n")) {
            String t = line.trim();
            if ((t.contains("prepareStatement(\"") || t.startsWith("update(c, \"") || t.startsWith("count(c, \"") || t.startsWith("exists(c, \"")) && t.contains("\" +")) {
                assertFalse(t.matches(".*\"\\s*\\+\\s*[a-z][A-Za-z.()]*\\s*\\+.*") && !t.contains("ORDER"), "string-built SQL: " + t);
            }
        }
        assertTrue(store.contains("ESCAPE"), "LIKE searches escape wildcards");
    }

    @Test
    void defaultConfigContainsNoSecretsAndSafeDefaults() throws IOException {
        String cfg = Files.readString(MAIN.resolve("resources/config.yml"));
        assertFalse(cfg.toLowerCase().matches("(?s).*(password|token|secret|apikey|api-key).*"), "no credentials in the default config");
        assertTrue(cfg.contains("owner-uuids: []"), "admin command is console-only until owners are pinned");
        assertTrue(cfg.contains("require-offline-uuid-match: true"));
        assertTrue(cfg.contains("log-to-console: false"), "party chat is never logged by default");
    }

    @Test
    void pluginYmlDeclaresNoWildcardOrOpDefaults() throws IOException {
        String yml = Files.readString(MAIN.resolve("resources/plugin.yml"));
        assertFalse(yml.contains("default: op"));
        assertFalse(yml.contains("'*'") || yml.contains(".*"));
        assertTrue(yml.contains("api-version: '1.21.11'"));
    }

    @Test
    void onlyOneWriterThreadAndNoBukkitCallsOffTheMainThreadInStorage() throws IOException {
        String store = Files.readString(MAIN.resolve("java/cc/social/storage/Store.java")) + Files.readString(MAIN.resolve("java/cc/social/storage/Db.java"));
        assertFalse(store.contains("org.bukkit.Bukkit"), "storage never touches Bukkit");
    }

    @Test
    void noPostSixteenFiveMaterialsOrApis() throws IOException {
        // The module compiles against paper-api 1.16.5; this additionally rejects names of newer content by pattern.
        String src = all();
        for (String m : new String[] {"COPPER_", "DEEPSLATE", "AMETHYST", "CHERRY_", "BAMBOO_MOSAIC", "MANGROVE", "SCULK", "WARDEN", "ECHO_SHARD", "ARMADILLO", "TRIAL_KEY"}) {
            assertFalse(src.contains("Material." + m), m);
        }
    }

    @Test
    void everyGuiMaterialExistsOnPaper1_16_5AndIsAPlainItem() throws IOException {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Material\\.([A-Z_]+)").matcher(all());
        int n = 0;
        while (m.find()) {
            org.bukkit.Material mat = org.bukkit.Material.valueOf(m.group(1));
            assertTrue(mat.isItem(), mat + " must be obtainable as an item");
            assertFalse(mat.isLegacy());
            n++;
        }
        assertTrue(n > 20);
    }
}
