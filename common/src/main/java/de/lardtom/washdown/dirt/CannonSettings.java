package de.lardtom.washdown.dirt;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public record CannonSettings(DirtKind kind, Size size, int amount) {
    public static final int MIN_AMOUNT = 1;
    public static final int DEFAULT_AMOUNT = 12;
    public static final CannonSettings DEFAULT = new CannonSettings(DirtKind.DIRT, Size.MEDIUM, DEFAULT_AMOUNT);
    private static final String TAG = "WashdownDirt";

    public enum Size {
        SMALL("small", 0.45, 0.16F),
        MEDIUM("medium", 0.9, 0.24F),
        LARGE("large", 1.6, 0.34F);

        private static final Size[] VALUES = values();

        private final String id;
        private final double radius;
        private final float clump;

        Size(String id, double radius, float clump) {
            this.id = id;
            this.radius = radius;
            this.clump = clump;
        }

        public String id() {
            return this.id;
        }

        public double radius() {
            return this.radius;
        }

        public float clump() {
            return this.clump;
        }

        public String langKey() {
            return "washdown.dirt.size." + this.id;
        }

        public static Size byIndex(int index) {
            return index >= 0 && index < VALUES.length ? VALUES[index] : MEDIUM;
        }

        public static Size byId(String id) {
            for (Size size : VALUES) {
                if (size.id.equals(id)) {
                    return size;
                }
            }
            return MEDIUM;
        }
    }

    public CannonSettings {
        kind = kind == null ? DirtKind.DIRT : kind;
        size = size == null ? Size.MEDIUM : size;
        amount = Math.clamp(amount, MIN_AMOUNT, DirtFace.MAX_AMOUNT);
    }

    public static CannonSettings of(int kindCode, int sizeIndex, int amount) {
        int code = kindCode >= 0 && kindCode < DirtKind.values().length ? kindCode : 0;
        return new CannonSettings(DirtKind.byCode(code), Size.byIndex(sizeIndex), amount);
    }

    public static CannonSettings read(ItemStack stack) {
        CompoundTag root = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag tag = root.getCompoundOrEmpty(TAG);
        if (tag.isEmpty()) {
            return DEFAULT;
        }
        DirtKind kind = DirtKind.byId(tag.getStringOr("Kind", DirtKind.DIRT.id()));
        return new CannonSettings(kind == null ? DirtKind.DIRT : kind, Size.byId(tag.getStringOr("Size", Size.MEDIUM.id())),
                tag.getIntOr("Amount", DEFAULT_AMOUNT));
    }

    public void write(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> {
            CompoundTag tag = new CompoundTag();
            tag.putString("Kind", this.kind.id());
            tag.putString("Size", this.size.id());
            tag.putInt("Amount", this.amount);
            root.put(TAG, tag);
        });
    }
}
