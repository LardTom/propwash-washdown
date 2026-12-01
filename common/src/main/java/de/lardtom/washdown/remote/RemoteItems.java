package de.lardtom.washdown.remote;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

public final class RemoteItems {
    public static final Identifier REMOTE = Identifier.fromNamespaceAndPath("propwash", "remote");
    public static final Identifier PROPWASH_BOUND = Identifier.fromNamespaceAndPath("propwash", "bound_drone");

    private RemoteItems() {
    }

    public static boolean isRemote(ItemStack stack) {
        return !stack.isEmpty() && REMOTE.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    public static RemoteRules.Held held(ItemStack stack) {
        if (stack.isEmpty()) {
            return RemoteRules.Held.EMPTY;
        }
        return isRemote(stack) ? RemoteRules.Held.REMOTE : RemoteRules.Held.OTHER;
    }

    public static Optional<RemoteBond> stored(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? Optional.empty() : RemoteBond.read(data.copyTag());
    }

    public static Optional<RemoteBond> bond(ItemStack stack) {
        if (!isRemote(stack)) {
            return Optional.empty();
        }
        return RemoteRules.effective(stored(stack), propwashBound(stack));
    }

    public static boolean boundTo(ItemStack stack, UUID drone) {
        return bond(stack).filter(b -> b.targets(drone)).isPresent();
    }

    public static boolean propwashBound(ItemStack stack) {
        DataComponentType<?> type = propwashComponent();
        return type != null && stack.has(type);
    }

    public static void bind(ItemStack stack, RemoteBond bond) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.store(RemoteBond.TAG, RemoteBond.CODEC, bond));
        DataComponentType<?> type = propwashComponent();
        if (type != null) {
            stack.remove(type);
        }
    }

    public static void forget(ItemStack stack) {
        if (stored(stack).isPresent()) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(RemoteBond.TAG));
        }
    }

    private static @Nullable DataComponentType<?> propwashComponent() {
        return BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(PROPWASH_BOUND);
    }
}
