package de.lardtom.washdown.dirt;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.WashdownTab;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

public final class DirtRegistry {
    public static final Identifier CANNON_ID = Washdown.id("dirt_cannon");
    public static final Identifier CLUMP_ID = Washdown.id("dirt_clump");
    public static final Identifier SHOT_ID = Washdown.id("dirt.cannon_shot");
    public static final Identifier SPLAT_ID = Washdown.id("dirt.splat");
    public static final int ITEMS = 1;
    public static final int ENTITIES = 1;

    private static volatile EntityType<DirtClump> clump;
    private static volatile Item cannon;
    private static volatile SoundEvent shot;
    private static volatile SoundEvent splat;
    private static boolean initialized;

    private DirtRegistry() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        WashdownTab.init().add(DirtRegistry::creativeStacks);
        DirtServer.init();
    }

    public static synchronized int registerEntities(BiConsumer<ResourceKey<EntityType<?>>, EntityType<?>> sink) {
        if (clump != null) {
            return 0;
        }
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, CLUMP_ID);
        EntityType<DirtClump> type = EntityType.Builder.<DirtClump>of(DirtClump::new, MobCategory.MISC)
                .noLootTable()
                .sized(0.25F, 0.25F)
                .clientTrackingRange(4)
                .updateInterval(10)
                .build(key);
        sink.accept(key, type);
        clump = type;
        return 1;
    }

    public static synchronized int registerItems(BiConsumer<ResourceKey<Item>, Item> sink) {
        if (cannon != null) {
            return 0;
        }
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, CANNON_ID);
        Item item = new DirtCannonItem(new Item.Properties().stacksTo(1).setId(key));
        sink.accept(key, item);
        cannon = item;
        return 1;
    }

    public static synchronized int registerSounds(BiConsumer<Identifier, SoundEvent> sink) {
        if (shot != null) {
            return 0;
        }
        SoundEvent shotEvent = SoundEvent.createVariableRangeEvent(SHOT_ID);
        SoundEvent splatEvent = SoundEvent.createVariableRangeEvent(SPLAT_ID);
        sink.accept(SHOT_ID, shotEvent);
        sink.accept(SPLAT_ID, splatEvent);
        shot = shotEvent;
        splat = splatEvent;
        return 2;
    }

    public static boolean registered() {
        return clump != null && cannon != null && shot != null;
    }

    public static EntityType<DirtClump> clump() {
        if (clump == null) {
            throw new IllegalStateException("Dreckklumpen von " + Washdown.MOD_ID + " ist noch nicht angemeldet");
        }
        return clump;
    }

    public static Item cannon() {
        if (cannon == null) {
            throw new IllegalStateException("Dreckkanone von " + Washdown.MOD_ID + " ist noch nicht angemeldet");
        }
        return cannon;
    }

    public static SoundEvent shotSound() {
        if (shot == null) {
            throw new IllegalStateException("Klänge von " + Washdown.MOD_ID + " fehlen");
        }
        return shot;
    }

    public static SoundEvent splatSound() {
        if (splat == null) {
            throw new IllegalStateException("Klänge von " + Washdown.MOD_ID + " fehlen");
        }
        return splat;
    }

    public static List<ItemStack> creativeStacks() {
        List<ItemStack> stacks = new ArrayList<>();
        if (cannon != null) {
            stacks.add(new ItemStack(cannon));
        }
        return stacks;
    }
}
