package de.lardtom.washdown.job;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.WashdownTab;
import de.lardtom.washdown.drone.WashDrone;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

public final class JobRegistry {
    public static final Identifier MARKER_ID = Washdown.id("job_marker");
    public static final int ITEMS = 1;

    private static volatile Item marker;
    private static boolean initialized;

    private JobRegistry() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        WashdownTab.init().add(JobRegistry::creativeStacks);
        WashDrone.crashSink = JobServer::onCrash;
    }

    public static synchronized int registerItems(BiConsumer<ResourceKey<Item>, Item> sink) {
        if (marker != null) {
            return 0;
        }
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, MARKER_ID);
        Item item = new JobMarkerItem(new Item.Properties().stacksTo(1).setId(key));
        sink.accept(key, item);
        marker = item;
        return 1;
    }

    public static boolean registered() {
        return marker != null;
    }

    public static Item marker() {
        if (marker == null) {
            throw new IllegalStateException("Auftragsstab von " + Washdown.MOD_ID + " ist noch nicht angemeldet");
        }
        return marker;
    }

    public static List<ItemStack> creativeStacks() {
        List<ItemStack> stacks = new ArrayList<>();
        if (marker != null) {
            stacks.add(new ItemStack(marker));
        }
        return stacks;
    }
}
