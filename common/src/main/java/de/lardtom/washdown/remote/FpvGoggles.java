package de.lardtom.washdown.remote;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

public final class FpvGoggles {
    public static final String NAMESPACE = "propwash";
    public static final Set<String> PATHS = Set.of("goggles_analog", "goggles_digital", "goggles_creative");

    private FpvGoggles() {
    }

    public static boolean worn(LivingEntity entity) {
        return goggles(entity.getItemBySlot(EquipmentSlot.HEAD));
    }

    public static boolean goggles(ItemStack stack) {
        return !stack.isEmpty() && goggles(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    public static boolean goggles(Identifier id) {
        return NAMESPACE.equals(id.getNamespace()) && PATHS.contains(id.getPath());
    }
}
