package net.fabricmc.resourcetracker.inventory;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** Last seen contents of the containers the player marked, for one server. */
public final class ChestStore {
    private static final Gson GSON = new Gson();
    private final Map<String, Map<String, Long>> chests = new TreeMap<>();

    /** Servers behind one proxy share an address, so the world's hashed seed tells them apart. */
    // shortcut: worlds cloned with one seed still collide, add a manual world label if a real network does that.
    public static String key(long seedHash, String dimension, int x, int y, int z) {
        return seedHash + " " + dimension + " " + x + "," + y + "," + z;
    }

    /** Replaces the snapshot of one container. */
    public void put(String key, Map<String, Long> contents) {
        chests.put(key, Map.copyOf(contents));
    }

    public void remove(String key) {
        chests.remove(key);
    }

    public boolean contains(String key) {
        return chests.containsKey(key);
    }

    public Map<String, Long> totals() {
        Map<String, Long> totals = new HashMap<>();
        chests.values().forEach(contents -> contents.forEach((item, count) -> totals.merge(item, count, Long::sum)));
        return totals;
    }

    /** A missing file is an empty store. A broken one is moved aside so a later save cannot destroy it. */
    public static ChestStore load(Path file) throws IOException {
        ChestStore store = new ChestStore();
        try {
            Map<String, Map<String, Long>> saved = GSON.fromJson(Files.readString(file),
                    new TypeToken<Map<String, Map<String, Long>>>() { }.getType());
            if (saved != null) saved.forEach(store::put);
        } catch (NoSuchFileException ignored) {
            // Nothing marked yet.
        } catch (RuntimeException broken) {
            Files.move(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
            store.chests.clear();
        }
        return store;
    }

    public void save(Path file) throws IOException {
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, GSON.toJson(chests));
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
