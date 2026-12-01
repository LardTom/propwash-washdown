package de.lardtom.washdown.job;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import de.lardtom.washdown.dirt.CleaningSpeed;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;

public final class JobCommands {
    private static final SuggestionProvider<CommandSourceStack> NAMES = (ctx, builder) -> SharedSuggestionProvider.suggest(
            JobStore.get(ctx.getSource().getServer()).all().stream().map(Job::name), builder);

    private JobCommands() {
    }

    public static boolean mayManage(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return Commands.LEVEL_GAMEMASTERS.check(source.permissions()) || player != null && player.isCreative();
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> job = Commands.literal("job")
                .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
                .then(Commands.literal("top").then(name().executes(ctx -> top(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                .then(Commands.literal("stop").then(name().executes(ctx -> report(ctx, (server, n) -> JobServer.stop(server, ctx.getSource().getPlayer(), n)))))
                .then(Commands.literal("start").requires(JobCommands::mayManage)
                        .then(name().executes(ctx -> report(ctx, (server, n) -> JobServer.start(server, ctx.getSource().getPlayer(), n)))))
                .then(Commands.literal("reset").requires(JobCommands::mayManage).then(name().executes(ctx -> report(ctx, JobServer::reset))))
                .then(Commands.literal("delete").requires(JobCommands::mayManage).then(name().executes(ctx -> report(ctx, JobServer::delete))))
                .then(Commands.literal("snapshot").requires(JobCommands::mayManage).then(name().executes(ctx -> report(ctx, JobServer::snapshot))));
        dispatcher.register(Commands.literal("washdown").then(job));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> name() {
        return Commands.argument("name", StringArgumentType.greedyString()).suggests(NAMES);
    }

    private static int report(CommandContext<CommandSourceStack> ctx, BiFunction<MinecraftServer, String, JobServer.Outcome> action) {
        CommandSourceStack source = ctx.getSource();
        JobServer.Outcome outcome = action.apply(source.getServer(), StringArgumentType.getString(ctx, "name"));
        if (outcome.ok()) {
            source.sendSuccess(outcome::message, true);
            return 1;
        }
        source.sendFailure(outcome.message());
        return 0;
    }

    private static int list(CommandSourceStack source) {
        List<Job> jobs = JobStore.get(source.getServer()).all();
        if (jobs.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("washdown.job.list.empty"), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("washdown.job.list.header", jobs.size(), JobStore.MAX_JOBS), false);
        for (Job job : jobs) {
            String phase = JobServer.phase(job.name());
            Component state = phase == null ? Component.translatable("washdown.job.list.idle")
                    : Component.translatable("washdown.job.list.phase." + phase.toLowerCase(Locale.ROOT));
            int best = job.board().isEmpty() ? -1 : job.board().getFirst().score();
            source.sendSuccess(() -> Component.translatable("washdown.job.list.line", job.name(), job.area().size(), job.snapshot().faces(),
                    best < 0 ? "-" : Integer.toString(best), state), false);
        }
        return jobs.size();
    }

    private static int top(CommandSourceStack source, String raw) {
        Job job = JobStore.get(source.getServer()).find(raw);
        if (job == null) {
            source.sendFailure(Component.translatable("washdown.job.error.unknown", JobNames.sanitize(raw)));
            return 0;
        }
        if (job.board().isEmpty()) {
            source.sendSuccess(() -> Component.translatable("washdown.job.top.empty", job.name()), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("washdown.job.top.header", job.name()), false);
        int rank = 0;
        for (JobEntry entry : job.board()) {
            int place = ++rank;
            source.sendSuccess(() -> Component.translatable("washdown.job.top.line", place, entry.name(), entry.score(), JobServer.clock(entry.ticks()),
                    JobServer.percent(entry.coverage()), String.format(Locale.ROOT, "%.0f", entry.water()), CleaningSpeed.label(entry.speed())), false);
        }
        return job.board().size();
    }
}
