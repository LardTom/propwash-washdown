package de.lardtom.washdown.water;

import de.lardtom.washdown.Washdown;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

public final class WaterRegistry {
    public static final Identifier PUMP_ID = Washdown.id("pump");
    public static final Identifier SPRAY_ID = Washdown.id("spray");
    public static final Identifier SPLASH_ID = Washdown.id("splash");
    public static final Identifier DRIP_ID = Washdown.id("drip");
    public static final Identifier PUMP_SOUND_ID = Washdown.id("water.pump");
    public static final Identifier JET_SOUND_ID = Washdown.id("water.jet");

    private static volatile PumpBlock pump;
    private static volatile Item pumpItem;
    private static volatile BlockEntityType<PumpBlockEntity> pumpEntity;
    private static volatile SimpleParticleType spray;
    private static volatile SimpleParticleType splash;
    private static volatile ParticleType<ColorParticleOption> drip;
    private static volatile SoundEvent pumpSound;
    private static volatile SoundEvent jetSound;

    private WaterRegistry() {
    }

    public static synchronized void registerBlocks(BiConsumer<ResourceKey<Block>, Block> sink) {
        if (pump != null) {
            return;
        }
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, PUMP_ID);
        PumpBlock block = new PumpBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(2.0F, 6.0F).sound(SoundType.METAL)
                .noOcclusion().setId(key));
        sink.accept(key, block);
        pump = block;
    }

    public static synchronized void registerItems(BiConsumer<ResourceKey<Item>, Item> sink) {
        if (pumpItem != null) {
            return;
        }
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, PUMP_ID);
        Item item = new BlockItem(pump(), new Item.Properties().useBlockDescriptionPrefix().setId(key));
        sink.accept(key, item);
        pumpItem = item;
    }

    public static synchronized void registerBlockEntities(BiConsumer<ResourceKey<BlockEntityType<?>>, BlockEntityType<?>> sink) {
        if (pumpEntity != null) {
            return;
        }
        ResourceKey<BlockEntityType<?>> key = ResourceKey.create(Registries.BLOCK_ENTITY_TYPE, PUMP_ID);
        BlockEntityType<PumpBlockEntity> type = new BlockEntityType<>(PumpBlockEntity::new, Set.of(pump()));
        sink.accept(key, type);
        pumpEntity = type;
    }

    public static synchronized void registerParticles(BiConsumer<ResourceKey<ParticleType<?>>, ParticleType<?>> sink) {
        if (spray != null) {
            return;
        }
        SimpleParticleType sprayType = new SimpleParticleType(false) {
        };
        SimpleParticleType splashType = new SimpleParticleType(false) {
        };
        ParticleType<ColorParticleOption> dripType = new ParticleType<>(false) {
            @Override
            public com.mojang.serialization.MapCodec<ColorParticleOption> codec() {
                return ColorParticleOption.codec(this);
            }

            @Override
            public StreamCodec<? super RegistryFriendlyByteBuf, ColorParticleOption> streamCodec() {
                return ColorParticleOption.streamCodec(this);
            }
        };
        sink.accept(ResourceKey.create(Registries.PARTICLE_TYPE, SPRAY_ID), sprayType);
        sink.accept(ResourceKey.create(Registries.PARTICLE_TYPE, SPLASH_ID), splashType);
        sink.accept(ResourceKey.create(Registries.PARTICLE_TYPE, DRIP_ID), dripType);
        spray = sprayType;
        splash = splashType;
        drip = dripType;
    }

    public static synchronized void registerSounds(BiConsumer<ResourceKey<SoundEvent>, SoundEvent> sink) {
        if (pumpSound != null) {
            return;
        }
        SoundEvent pumpEvent = SoundEvent.createVariableRangeEvent(PUMP_SOUND_ID);
        SoundEvent jetEvent = SoundEvent.createVariableRangeEvent(JET_SOUND_ID);
        sink.accept(ResourceKey.create(Registries.SOUND_EVENT, PUMP_SOUND_ID), pumpEvent);
        sink.accept(ResourceKey.create(Registries.SOUND_EVENT, JET_SOUND_ID), jetEvent);
        pumpSound = pumpEvent;
        jetSound = jetEvent;
    }

    public static boolean registered() {
        return pump != null && pumpItem != null && pumpEntity != null && spray != null && pumpSound != null;
    }

    public static PumpBlock pump() {
        return require(pump, "Pumpe");
    }

    public static Item pumpItem() {
        return require(pumpItem, "Pumpen-Item");
    }

    public static BlockEntityType<PumpBlockEntity> pumpEntity() {
        return require(pumpEntity, "Pumpen-Block-Entity");
    }

    public static SimpleParticleType spray() {
        return require(spray, "Partikel spray");
    }

    public static SimpleParticleType splash() {
        return require(splash, "Partikel splash");
    }

    public static ParticleType<ColorParticleOption> drip() {
        return require(drip, "Partikel drip");
    }

    public static SoundEvent pumpSound() {
        return require(pumpSound, "Klang Pumpe");
    }

    public static SoundEvent jetSound() {
        return require(jetSound, "Klang Strahl");
    }

    public static List<ItemStack> creativeStacks() {
        List<ItemStack> stacks = new ArrayList<>();
        if (pumpItem != null) {
            stacks.add(new ItemStack(pumpItem));
        }
        return stacks;
    }

    private static <T> T require(T value, String what) {
        if (value == null) {
            throw new IllegalStateException(Washdown.MOD_ID + ": " + what + " nicht angemeldet");
        }
        return value;
    }
}
