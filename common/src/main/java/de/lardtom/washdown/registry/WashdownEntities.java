package de.lardtom.washdown.registry;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.drone.DroneType;
import de.lardtom.washdown.drone.WashDrone;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import java.util.function.BiConsumer;

public final class WashdownEntities {
    public static final Identifier WD4_ID = Washdown.id(DroneType.WD4.id());
    public static final int TRACKING_RANGE_CHUNKS = 16;

    private static volatile EntityType<WashDrone> wd4;

    private WashdownEntities() {
    }

    public static synchronized int register(BiConsumer<ResourceKey<EntityType<?>>, EntityType<?>> sink) {
        if (wd4 != null) {
            return 0;
        }
        ResourceKey<EntityType<?>> droneKey = ResourceKey.create(Registries.ENTITY_TYPE, WD4_ID);
        EntityType<WashDrone> drone = EntityType.Builder.<WashDrone>of(WashDrone::new, MobCategory.MISC)
                .sized(DroneType.WD4.width(), DroneType.WD4.height())
                .clientTrackingRange(TRACKING_RANGE_CHUNKS)
                .updateInterval(1)
                .build(droneKey);
        sink.accept(droneKey, drone);
        wd4 = drone;
        return 1;
    }

    public static boolean registered() {
        return wd4 != null;
    }

    public static EntityType<WashDrone> wd4() {
        if (wd4 == null) {
            throw new IllegalStateException("Entities von " + Washdown.MOD_ID + " sind noch nicht angemeldet");
        }
        return wd4;
    }
}
