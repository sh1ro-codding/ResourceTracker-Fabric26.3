package net.fabricmc.resourcetracker.client;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.resourcetracker.compat.VersionCompat;
import net.fabricmc.resourcetracker.config.TrackerConfig;
import net.fabricmc.resourcetracker.crafting.CraftingRuntime;
import net.fabricmc.resourcetracker.inventory.ChestStore;
import net.fabricmc.resourcetracker.util.InventoryUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Remembers the contents of containers the player marked and adds them to the tracked stock. */
public final class ChestTracker {
    /** A screen opening later than this after the click is not the clicked block's screen. */
    private static final long CLICK_TIMEOUT_MILLIS = 5_000;
    private static ChestStore store = new ChestStore();
    private static Path file;
    private static String context;
    private static BlockPos clicked;
    private static long clickedAt;
    private static AbstractContainerMenu openMenu;
    private static String openKey;

    private ChestTracker() { }

    public static void initialize() {
        CraftingRuntime.extraStock = ChestTracker::totals;
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                clicked = hit.getBlockPos();
                clickedAt = System.currentTimeMillis();
            }
            return InteractionResult.PASS;
        });
        ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
            String key = keyFor(level, pos, state);
            if (key != null && ready() && store.contains(key)) {
                store.remove(key);
                changed();
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> container) || !ready()) return;
            AbstractContainerMenu menu = container.getMenu();
            if (menu != openMenu) {
                if (client.level == null || clicked == null
                        || System.currentTimeMillis() - clickedAt > CLICK_TIMEOUT_MILLIS) return;
                String key = keyFor(client.level, clicked, client.level.getBlockState(clicked));
                clicked = null;
                if (key == null) return;
                openMenu = menu;
                openKey = key;
            }
            String key = openKey;
            Screens.getWidgets(screen).add(Button.builder(label(key), button -> {
                if (store.contains(key)) store.remove(key);
                else store.put(key, contents(menu));
                button.setMessage(label(key));
                changed();
            }).bounds(width / 2 - 60, 4, 120, 20).build());
            ScreenEvents.afterTick(screen).register(ignored -> refresh(menu, key));
            ScreenEvents.remove(screen).register(ignored -> {
                refresh(menu, key);
                if (store.contains(key)) save();
            });
        });
    }

    private static Map<String, Long> totals() {
        return ready() ? store.totals() : Map.of();
    }

    private static Component label(String key) {
        return Component.translatable(store.contains(key)
                ? "gui.resourcetracker.chest.counted" : "gui.resourcetracker.chest.count");
    }

    private static void refresh(AbstractContainerMenu menu, String key) {
        // State id 0 means the server has not sent the contents yet.
        if (store.contains(key) && menu.getStateId() != 0) store.put(key, contents(menu));
    }

    private static Map<String, Long> contents(AbstractContainerMenu menu) {
        List<ItemStack> stacks = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (!(slot.container instanceof Inventory)) stacks.add(slot.getItem());
        }
        Map<String, Long> counts = new HashMap<>();
        InventoryUtils.countStacks(stacks).forEach((item, count) ->
                counts.merge(VersionCompat.getItemId(item), (long) count, Long::sum));
        return counts;
    }

    private static String keyFor(Level level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof EnderChestBlock) return ChestStore.key(seedHash(level), "ender", 0, 0, 0);
        if (!(state.getBlock() instanceof ChestBlock || state.getBlock() instanceof BarrelBlock
                || state.getBlock() instanceof ShulkerBoxBlock)) return null;
        BlockPos canonical = pos;
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
            if (other.compareTo(pos) < 0) canonical = other;
        }
        return ChestStore.key(seedHash(level), level.dimension().identifier().toString(),
                canonical.getX(), canonical.getY(), canonical.getZ());
    }

    /** The client only gets a hash of the seed; 26.x ships unobfuscated, so the field name is stable. */
    private static long seedHash(Level level) {
        try {
            Field field = BiomeManager.class.getDeclaredField("biomeZoomSeed");
            field.setAccessible(true);
            return field.getLong(level.getBiomeManager());
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Cannot read the world seed hash", exception);
        }
    }

    /** Loads the store of the current server or world. False when there is none. */
    private static boolean ready() {
        String current = Minecraft.getInstance().level == null ? null : TrackerConfig.getActiveContextKey();
        if (current == null) return false;
        if (!Objects.equals(current, context)) {
            Path path = FabricLoader.getInstance().getConfigDir().resolve("resourcetracker-chests")
                    .resolve(current.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
            try {
                store = ChestStore.load(path);
            } catch (IOException exception) {
                // Leave the file untouched rather than overwrite what could not be read.
                System.err.println("[ResourceTracker] Cannot read " + path + ": " + exception);
                return false;
            }
            file = path;
            context = current;
            openMenu = null;
        }
        return true;
    }

    private static void changed() {
        save();
        ResourceTrackerClient.invalidateTargetItemCache();
    }

    private static void save() {
        try {
            Files.createDirectories(file.getParent());
            store.save(file);
        } catch (IOException exception) {
            System.err.println("[ResourceTracker] Cannot save " + file + ": " + exception);
        }
    }
}
