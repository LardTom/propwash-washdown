package de.lardtom.washdown.dirt;

import de.lardtom.washdown.dirt.net.CannonSettingsC2S;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

public class DirtCannonItem extends Item {
    public static final int USE_TICKS = 72000;
    public static final int FIRE_INTERVAL = 4;
    public static final float SPEED = 1.6F;
    public static final float SPREAD = 1.5F;

    public DirtCannonItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive()) {
            if (level.isClientSide()) {
                DirtHooks.cannonScreen.accept(hand);
            }
            return InteractionResult.SUCCESS;
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return USE_TICKS;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.NONE;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int ticksRemaining) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        int used = this.getUseDuration(stack, entity) - ticksRemaining;
        if (used % FIRE_INTERVAL == 0) {
            fire(server, entity, CannonSettings.read(stack));
        }
    }

    public static DirtClump fire(ServerLevel level, LivingEntity shooter, CannonSettings settings) {
        DirtClump clump = new DirtClump(level, shooter, settings);
        clump.shootFromRotation(shooter, shooter.getXRot(), shooter.getYRot(), 0.0F, SPEED, SPREAD);
        level.addFreshEntity(clump);
        level.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), DirtRegistry.shotSound(), SoundSource.PLAYERS, 0.7F,
                0.85F + level.getRandom().nextFloat() * 0.3F);
        return clump;
    }

    public static void onSettings(ServerPlayer player, CannonSettingsC2S payload) {
        ItemStack stack = player.getItemInHand(payload.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!stack.is(DirtRegistry.cannon())) {
            return;
        }
        CannonSettings.of(payload.kind(), payload.size(), payload.amount()).write(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, builder, flag);
        CannonSettings settings = CannonSettings.read(stack);
        builder.accept(Component.translatable("washdown.dirt.item.settings", Component.translatable(settings.kind().langKey()),
                Component.translatable(settings.size().langKey()), settings.amount()).withStyle(ChatFormatting.YELLOW));
        builder.accept(Component.translatable("washdown.dirt.item.fire", Component.keybind("key.use")).withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable("washdown.dirt.item.open", Component.keybind("key.sneak"), Component.keybind("key.use"))
                .withStyle(ChatFormatting.GRAY));
        builder.accept(Component.translatable(settings.kind().langKey() + ".hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
