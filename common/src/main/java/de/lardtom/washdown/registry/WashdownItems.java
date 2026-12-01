package de.lardtom.washdown.registry;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.drone.DroneItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;

public final class WashdownItems {
    public static final Identifier WD4_ID = Washdown.id("wd4");

    private static volatile Item wd4;

    private WashdownItems() {
    }

    public static synchronized int register(BiConsumer<ResourceKey<Item>, Item> sink) {
        if (!WashdownEntities.registered()) {
            throw new IllegalStateException(Washdown.MOD_ID + ": Entity-Typen vor den Items anmelden");
        }
        if (wd4 != null) {
            return 0;
        }
        ResourceKey<Item> droneKey = ResourceKey.create(Registries.ITEM, WD4_ID);
        Item drone = new DroneItem(WashdownEntities.wd4(), new Item.Properties().stacksTo(1).setId(droneKey));
        sink.accept(droneKey, drone);
        wd4 = drone;
        return 1;
    }

    public static boolean registered() {
        return wd4 != null;
    }

    public static Item wd4() {
        if (wd4 == null) {
            throw new IllegalStateException("Items von " + Washdown.MOD_ID + " fehlen");
        }
        return wd4;
    }

    public static void writeBattery(ItemStack stack, float battery) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putFloat("Battery", battery));
    }

    public static float readBattery(ItemStack stack) {
        float value = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getFloatOr("Battery", 1.0F);
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    public static void writeSerial(ItemStack stack, int serial) {
        if (serial > 0) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt("Serial", serial));
        }
    }

    public static int readSerial(ItemStack stack) {
        return Math.max(0, stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntOr("Serial", 0));
    }

    public static List<ItemStack> creativeStacks() {
        List<ItemStack> stacks = new ArrayList<>();
        Optional.ofNullable(wd4).ifPresent(item -> stacks.add(new ItemStack(item)));
        return stacks;
    }
}
