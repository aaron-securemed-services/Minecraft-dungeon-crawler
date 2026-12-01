package dungeoncrawl;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public class DungeonCrawl implements ModInitializer {
    public static final String MOD_ID = "dungeoncrawl";
    public static final Logger LOG = LoggerFactory.getLogger("DungeonCrawl");
    public static final ResourceKey<Level> DUNGEON =
            ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(MOD_ID, "dungeon"));

    /** There is one dungeon and one party in it at a time. */
    private static Run run;

    public static Run run() {
        return run;
    }

    static void onRunEnded(Run ended) {
        if (run == ended) run = null;
    }

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            run = null;
            Store.load(server);
            if (server.getLevel(DUNGEON) == null) {
                LOG.error("The dungeon dimension did not load. /crawl start will not work in this world.");
            }
            // Developer-only automated playthrough; see README.
            if (System.getenv("DUNGEONCRAWL_SELFTEST") != null) SelfTest.begin(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            run = null;
            Store.save();
        });
        ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> Store.save());

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (run != null) run.tick();
            SelfTest.tick(server);
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (run == null) return;
            if (entity instanceof ServerPlayer player) run.onPlayerDeath(player);
            else if (entity.entityTags().contains(Floor.MOB_TAG)) run.onEntityDeath(entity, source);
        });

        // The shopkeeper cannot be hurt, and party members cannot hurt each other.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof WanderingTrader && entity.entityTags().contains(Floor.MOB_TAG)) return false;
            if (run == null || !(entity instanceof ServerPlayer victim)) return true;
            if (!(source.getEntity() instanceof ServerPlayer attacker) || attacker == victim) return true;
            return !(run.isMember(victim.getUUID()) && run.isMember(attacker.getUUID()));
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (run != null && run.isMember(newPlayer.getUUID())) run.onRespawn(newPlayer);
            else Run.sendHome(newPlayer);
        });

        ServerPlayerEvents.JOIN.register(player -> {
            if (run != null && run.isMember(player.getUUID())) {
                run.onRejoin(player);
            } else {
                // Their run ended while they were offline or on the death screen.
                Run.sendHome(player);
                if (player.level().dimension().equals(DUNGEON) && !player.isCreative() && !player.isSpectator()) {
                    Store.get(player.getUUID()).inDungeon = true;
                    Run.sendHome(player);
                }
            }
        });

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
            ItemStack held = player.getItemInHand(hand);
            Loot.Tier tier = Loot.tierOf(held);
            if (tier == null) return InteractionResult.PASS;
            Loot.open(sp, held, tier);
            return InteractionResult.SUCCESS;
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                Commands.literal("crawl")
                        .executes(DungeonCrawl::help)
                        .then(Commands.literal("help").executes(DungeonCrawl::help))
                        .then(Commands.literal("start").executes(DungeonCrawl::start))
                        .then(Commands.literal("join").executes(DungeonCrawl::join))
                        .then(Commands.literal("leave").executes(DungeonCrawl::leave))
                        .then(Commands.literal("stop").executes(DungeonCrawl::stop))
                        .then(Commands.literal("status").executes(DungeonCrawl::status))
                        .then(Commands.literal("stats").executes(DungeonCrawl::stats))
                        .then(Commands.literal("box")
                                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .then(Commands.argument("tier", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            for (Loot.Tier t : Loot.Tier.values()) b.suggest(t.name().toLowerCase());
                                            return b.buildFuture();
                                        })
                                        .executes(DungeonCrawl::box)))
                        .then(Commands.literal("skip")
                                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .executes(DungeonCrawl::skip))));
    }

    private static Component text(String s, ChatFormatting... style) {
        return Component.literal(s).withStyle(style);
    }

    private static int fail(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendFailure(Component.literal(message));
        return 0;
    }

    private static int help(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        src.sendSuccess(() -> text("Dungeon Crawl", ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), false);
        String[][] lines = {
                {"/crawl start", "take everyone online into the dungeon"},
                {"/crawl join", "join a crawl that is already running"},
                {"/crawl leave", "walk out and go back where you were"},
                {"/crawl stop", "end the crawl for everyone (leader or operator)"},
                {"/crawl status", "floor, timer and party"},
                {"/crawl stats", "your level, kills and achievements"},
        };
        for (String[] l : lines) {
            src.sendSuccess(() -> Component.literal(l[0]).withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(" — " + l[1]).withStyle(ChatFormatting.GRAY)), false);
        }
        return 1;
    }

    private static int start(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        MinecraftServer server = src.getServer();
        ServerPlayer leader = src.getPlayer();
        if (leader == null) return fail(ctx, "Only a player can start a crawl.");
        if (run != null) return fail(ctx, "A crawl is already running. Use /crawl join to get in, or /crawl stop to end it.");
        ServerLevel dungeon = server.getLevel(DUNGEON);
        if (dungeon == null) return fail(ctx, "The dungeon dimension is missing. Restart the world with the mod installed.");
        if (dungeon.getDifficulty() == Difficulty.PEACEFUL) {
            return fail(ctx, "The dungeon needs monsters. Set the difficulty to Easy or higher first (/difficulty easy).");
        }
        List<ServerPlayer> party = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isAlive() && !p.isSpectator()) party.add(p);
        }
        if (!party.contains(leader)) return fail(ctx, "You need to be alive and not spectating to start a crawl.");
        run = new Run(server, dungeon, leader);
        run.start(party);
        return party.size();
    }

    private static int join(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return fail(ctx, "Only a player can join a crawl.");
        if (run == null) return fail(ctx, "No crawl is running. Use /crawl start.");
        if (run.isMember(player.getUUID())) return fail(ctx, "You are already in the crawl.");
        if (!player.isAlive() || player.isSpectator()) return fail(ctx, "You need to be alive and not spectating to join.");
        run.join(player);
        return 1;
    }

    private static int leave(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null || run == null || !run.isMember(player.getUUID())) return fail(ctx, "You are not in a crawl.");
        run.leave(player);
        return 1;
    }

    private static int stop(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        if (run == null) return fail(ctx, "No crawl is running.");
        ServerPlayer player = src.getPlayer();
        boolean leader = player != null && player.getUUID().equals(run.leader);
        if (!leader && !Commands.LEVEL_GAMEMASTERS.check(src.permissions())) {
            return fail(ctx, "Only the player who started the crawl, or an operator, can stop it.");
        }
        run.end("Stopped");
        src.sendSuccess(() -> text("The crawl has been stopped.", ChatFormatting.GRAY), true);
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        if (run == null) return fail(ctx, "No crawl is running. Use /crawl start.");
        Run r = run;
        src.sendSuccess(() -> text("Crawl in progress — deepest floor " + r.deepest + " of " + Run.FINAL_FLOOR, ChatFormatting.LIGHT_PURPLE), false);
        for (Run.Member m : r.members.values()) {
            String state = r.online(m) == null ? "offline" : m.ghost ? "ghost" : m.lives + (m.lives == 1 ? " life" : " lives");
            src.sendSuccess(() -> text("  " + m.name + " — floor " + m.floor + ", " + state + ", " + m.kills + " kills", ChatFormatting.GRAY), false);
        }
        return 1;
    }

    private static int stats(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayer();
        if (player == null) return fail(ctx, "Only a player has stats.");
        Store.PlayerData d = Store.get(player.getUUID());
        src.sendSuccess(() -> text("Crawler level " + d.level + " (" + d.xp + "/" + d.xpForNextLevel() + " xp)", ChatFormatting.AQUA), false);
        src.sendSuccess(() -> text("  Kills " + d.kills + " · Deaths " + d.deaths + " · Rooms cleared " + d.roomsCleared
                + " · Boxes opened " + d.boxesOpened, ChatFormatting.GRAY), false);
        src.sendSuccess(() -> text("  Deepest floor " + d.deepestFloor + " · Dungeons cleared " + d.wins, ChatFormatting.GRAY), false);
        src.sendSuccess(() -> text("  Achievements " + d.achievements.size() + "/" + Achievement.values().length + ":", ChatFormatting.GOLD), false);
        for (Achievement a : Achievement.values()) {
            boolean has = d.achievements.contains(a.name());
            src.sendSuccess(() -> text("    " + (has ? "★ " + a.title : "☆ ???"), has ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY), false);
        }
        return 1;
    }

    private static int box(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return fail(ctx, "Only a player can receive a loot box.");
        Loot.Tier tier = Loot.Tier.byName(StringArgumentType.getString(ctx, "tier"));
        if (tier == null) return fail(ctx, "Unknown tier. Use bronze, silver, gold or platinum.");
        Loot.give(player, Loot.box(tier));
        return 1;
    }

    /** Operator shortcut for testing: jump straight to the next floor. */
    private static int skip(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null || run == null || !run.isMember(player.getUUID())) return fail(ctx, "You are not in a crawl.");
        run.skipFloor(player);
        return 1;
    }
}
