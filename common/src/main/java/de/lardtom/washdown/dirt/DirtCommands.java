package de.lardtom.washdown.dirt;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.Arrays;

public final class DirtCommands {
    public static final int MAX_RADIUS = 128;
    public static final int MAX_FILL = 32768;

    private DirtCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("washdown").then(Commands.literal("dirt").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("clear")
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, MAX_RADIUS))
                                .executes(ctx -> clear(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius")))))
                .then(Commands.literal("fill")
                        .then(Commands.argument("from", BlockPosArgument.blockPos())
                                .then(Commands.argument("to", BlockPosArgument.blockPos())
                                        .then(Commands.argument("kind", StringArgumentType.word())
                                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                        Arrays.stream(DirtKind.values()).map(DirtKind::id), builder))
                                                .then(Commands.argument("amount", IntegerArgumentType.integer(0, DirtFace.MAX_AMOUNT))
                                                        .executes(DirtCommands::fill))))))));
    }

    public static int clear(CommandSourceStack source, int radius) {
        ServerLevel level = source.getLevel();
        BlockPos center = BlockPos.containing(source.getPosition());
        int faces = clear(level, center, radius);
        source.sendSuccess(() -> Component.translatable("washdown.dirt.command.cleared", faces, radius), true);
        return faces;
    }

    public static int clear(ServerLevel level, BlockPos center, int radius) {
        DirtStore store = DirtStore.get(level);
        int faces = DirtOps.clear(store.map(), center, Math.clamp(radius, 1, MAX_RADIUS));
        if (faces > 0) {
            store.setDirty();
        }
        return faces;
    }

    private static int fill(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        BlockPos from = BlockPosArgument.getLoadedBlockPos(ctx, "from");
        BlockPos to = BlockPosArgument.getLoadedBlockPos(ctx, "to");
        String id = StringArgumentType.getString(ctx, "kind");
        int amount = IntegerArgumentType.getInteger(ctx, "amount");
        DirtKind kind = DirtKind.byId(id);
        if (kind == null) {
            source.sendFailure(Component.translatable("washdown.dirt.command.unknown_kind", id));
            return 0;
        }
        long volume = (long) (Math.abs(from.getX() - to.getX()) + 1) * (Math.abs(from.getY() - to.getY()) + 1) * (Math.abs(from.getZ() - to.getZ()) + 1);
        if (volume > MAX_FILL) {
            source.sendFailure(Component.translatable("washdown.dirt.command.too_big", volume, MAX_FILL));
            return 0;
        }
        int faces = fill(source.getLevel(), from, to, kind, amount);
        source.sendSuccess(() -> Component.translatable("washdown.dirt.command.filled", faces, Component.translatable(kind.langKey()), amount), true);
        return faces;
    }

    public static int fill(ServerLevel level, BlockPos from, BlockPos to, DirtKind kind, int amount) {
        DirtStore store = DirtStore.get(level);
        int faces = DirtOps.fill(store.map(), new LevelSurface(level), from, to, kind, amount);
        if (faces > 0) {
            store.setDirty();
        }
        return faces;
    }
}
