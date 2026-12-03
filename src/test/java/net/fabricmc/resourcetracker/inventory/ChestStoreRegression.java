package net.fabricmc.resourcetracker.inventory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class ChestStoreRegression {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("chests");
        Path file = directory.resolve("chests.json");
        check(ChestStore.load(file).totals().isEmpty(), "missing file is empty");

        ChestStore store = new ChestStore();
        store.put("overworld 1,2,3", Map.of("minecraft:sand", 64L));
        store.put("overworld 1,2,3", Map.of("minecraft:sand", 10L));
        store.put("the_nether 1,2,3", Map.of("minecraft:sand", 5L));
        check(store.totals().equals(Map.of("minecraft:sand", 15L)), "re-save replaces, dimensions add");
        store.save(file);
        check(!ChestStore.key(1, "overworld", 1, 2, 3).equals(ChestStore.key(2, "overworld", 1, 2, 3)),
                "same position on another server behind the proxy");
        check(ChestStore.load(file).totals().equals(store.totals()), "round trip");

        store.remove("the_nether 1,2,3");
        check(!store.contains("the_nether 1,2,3") && store.totals().get("minecraft:sand") == 10L, "remove");

        for (String broken : new String[] {"{not json", "{\"a\":null}", "[1]"}) {
            Files.writeString(file, broken);
            check(ChestStore.load(file).totals().isEmpty(), "broken file loads empty: " + broken);
            check(Files.readString(directory.resolve("chests.json.bak")).equals(broken), "broken file kept: " + broken);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
