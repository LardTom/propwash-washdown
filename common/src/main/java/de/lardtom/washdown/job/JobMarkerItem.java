package de.lardtom.washdown.job;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

public class JobMarkerItem extends Item {
    public static final String TAG = "WashdownJob";

    public record Corners(@Nullable BlockPos a, @Nullable BlockPos b, String dimension) {
        public static final Corners NONE = new Corners(null, null, "");

        public boolean complete() {
            return this.a != null && this.b != null;
        }
    }

    public JobMarkerItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer server) {
            if (player.isSecondaryUseActive()) {
                JobServer.openOverview(server);
            } else {
                JobServer.markCorner(server, context.getItemInHand(), context.getClickedPos());
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server) {
            JobServer.openOverview(server);
        }
        return InteractionResult.SUCCESS;
    }

    public static Corners corners(ItemStack stack) {
        CompoundTag root = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag tag = root.getCompoundOrEmpty(TAG);
        if (tag.isEmpty()) {
            return Corners.NONE;
        }
        BlockPos a = tag.getLong("A").map(BlockPos::of).orElse(null);
        BlockPos b = tag.getLong("B").map(BlockPos::of).orElse(null);
        return new Corners(a, a == null ? null : b, tag.getStringOr("Dimension", ""));
    }

    public static void write(ItemStack stack, Corners corners) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> {
            if (corners.a() == null) {
                root.remove(TAG);
                return;
            }
            CompoundTag tag = new CompoundTag();
            tag.putLong("A", corners.a().asLong());
            if (corners.b() != null) {
                tag.putLong("B", corners.b().asLong());
            }
            tag.putString("Dimension", corners.dimension());
            root.put(TAG, tag);
        });
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, builder, flag);
        Corners corners = corners(stack);
        if (corners.a() != null) {
            builder.accept(Component.translatable("washdown.job.item.corner", 1, pos(corners.a())).withStyle(ChatFormatting.YELLOW));
        }
        if (corners.b() != null) {
            builder.accept(Component.translatable("washdown.job.item.corner", 2, pos(corners.b())).withStyle(ChatFormatting.YELLOW));
        }
        builder.accept(Component.translatable("washdown.job.item.mark", Component.keybind("key.use")).withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("washdown.job.item.open", Component.keybind("key.sneak"), Component.keybind("key.use"))
                .withStyle(ChatFormatting.GRAY));
    }

    static String pos(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }
}
