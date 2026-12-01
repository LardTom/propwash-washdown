package de.lardtom.washdown.drone;

import de.lardtom.washdown.registry.WashdownItems;
import de.lardtom.washdown.sim.CopterSpec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Consumer;

public class DroneItem extends Item {
    private final EntityType<WashDrone> droneType;

    public DroneItem(EntityType<WashDrone> droneType, Item.Properties properties) {
        super(properties);
        this.droneType = droneType;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        double top = shape.isEmpty() ? 0.0 : shape.max(Direction.Axis.Y);
        Vec3 spot = new Vec3(pos.getX() + 0.5, pos.getY() + top, pos.getZ() + 0.5);
        WashDrone drone = this.droneType.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
        if (drone == null) {
            return InteractionResult.FAIL;
        }
        drone.snapTo(spot, context.getRotation(), 0.0F);
        drone.initFromItem(context.getRotation(), WashdownItems.readBattery(context.getItemInHand()));
        drone.setSerial(WashdownItems.readSerial(context.getItemInHand()));
        if (!level.noCollision(drone, drone.getBoundingBox())) {
            return InteractionResult.FAIL;
        }
        if (level instanceof ServerLevel serverLevel) {
            ItemStack stack = context.getItemInHand();
            EntityType.<WashDrone>createDefaultStackConfig(serverLevel, stack, player).apply(drone);
            serverLevel.addFreshEntity(drone);
            serverLevel.gameEvent(player, GameEvent.ENTITY_PLACE, spot);
            stack.consume(1, player);
        }
        if (player != null) {
            player.awardStat(Stats.ITEM_USED.get(this));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, builder, flag);
        int serial = WashdownItems.readSerial(stack);
        if (serial > 0) {
            builder.accept(Component.translatable("washdown.item.drone.serial", DroneSerials.label(CopterSpec.WD4_LABEL, serial)).withStyle(ChatFormatting.YELLOW));
        }
        builder.accept(Component.translatable("washdown.item.drone.about").withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("washdown.item.drone.fly").withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("washdown.item.drone.stop", Component.keybind("key.propwash.drone_exit")).withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("washdown.item.drone.cameras", Component.keybind("key.washdown.camera")).withStyle(ChatFormatting.GRAY));
    }
}
