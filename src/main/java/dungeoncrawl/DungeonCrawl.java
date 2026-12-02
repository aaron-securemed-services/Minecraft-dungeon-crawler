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
import java.util.UUID;

public class DungeonCrawl implements ModInitializer {
    public static final String MOD_ID = "dungeoncrawl";
    public static final Logger LOG = LoggerFactory.getLogger("DungeonCrawl");
    public static final ResourceKey<Level> DUNGEON =
            ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(MOD_ID, "dungeon"));

    /** Every run in progress. Each has its own strip of the dungeon dimension, so they never meet. */
    private static final List<Run> runs = new ArrayList<>();

    public static List<Run> runs() {
        return runs;
    }

    /** The run this player is a member of, or null. */
    public static Run runOf(UUID player) {
        for (Run r : runs) if (r.isMember(player)) return r;
        return null;
    }

    static void onRunEnded(Run ended) {
        runs.remove(ended);
    }

    /** Runs whose players all left, or that were going when the world closed. They carry on when a member joins. */
    private static final List<Store.SavedRun> paused = new ArrayList<>();

    public static List<Store.SavedRun> paused() {
        return paused;
    }

    /** Everything that should be written to disk: paused runs plus a snapshot of every active one. */
    static List<Store.SavedRun> allSaves() {
        List<Store.SavedRun> out = new ArrayList<>(paused);
        for (Run r : runs) if (!r.over) out.add(r.snapshot());
        return out;
    }

    static void pause(Run run) {
        paused.add(run.snapshot());
        run.shutDown();
        runs.remove(run);
        Store.save();
        LOG.info("Paused the crawl led by {} on floor {}", run.leaderName, run.deepest);
    }

    static void loadPaused() {
        paused.clear();
        paused.addAll(Store.savedRuns());
    }

    private static Store.SavedRun pausedOf(UUID player) {
        for (Store.SavedRun s : paused) {
            for (Store.SavedMember m : s.members) if (m.id.equals(player.toString())) return s;
        }
        return null;
    }

    /** A player has joined the server: put them back into their crawl, resume a paused one, or send them home. */
    static void onJoin(ServerPlayer player) {
        Run r = runOf(player.getUUID());
        if (r != null) {
            r.onRejoin(player);
            return;
        }
        Store.SavedRun saved = pausedOf(player.getUUID());
        ServerLevel dungeon = player.level().getServer().getLevel(DUNGEON);
        if (saved != null && dungeon != null) {
            paused.remove(saved);
            Run resumed = new Run(player.level().getServer(), dungeon, saved);
            runs.add(resumed);
            resumed.onRejoin(player);
            Announcer.say(player, "Welcome back. The dungeon kept your place: floor " + resumed.deepest
                    + ". It has been rebuilt while you were away, and the timer starts fresh.");
            return;
        }
        // Their run ended while they were offline or on the death screen.
        Run.sendHome(player);
        if (player.level().dimension().equals(DUNGEON) && !player.isCreative() && !player.isSpectator()) {
            Store.get(player.getUUID()).inDungeon = true;
            Run.sendHome(player);
        }
    }

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            runs.clear();
            Store.runs = DungeonCrawl::allSaves;
            Store.load(server);
            loadPaused();
            if (server.getLevel(DUNGEON) == null) {
                LOG.error("The dungeon dimension did not load. /crawl start will not work in this world.");
            }
            // Developer-only automated playthrough; see README.
            if (System.getenv("DUNGEONCRAWL_SELFTEST") != null) SelfTest.begin(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            // Save running crawls first so they can be continued next time.
            Store.save();
            runs.clear();
            paused.clear();
        });
        ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> Store.save());

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (Run r : new ArrayList<>(runs)) r.tick();
            SelfTest.tick(server);
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) {
                Run r = runOf(player.getUUID());
                if (r != null) r.onPlayerDeath(player);
            } else if (entity.entityTags().contains(Floor.MOB_TAG)) {
                for (Run r : new ArrayList<>(runs)) if (r.onEntityDeath(entity, source)) break;
            }
        });

        // The shopkeeper cannot be hurt, and party members cannot hurt each other.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof WanderingTrader && entity.entityTags().contains(Floor.MOB_TAG)) return false;
            if (!(entity instanceof ServerPlayer victim)) return true;
            if (!(source.getEntity() instanceof ServerPlayer attacker) || attacker == victim) return true;
            Run r = runOf(victim.getUUID());
            return r == null || !r.isMember(attacker.getUUID());
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            Run r = runOf(newPlayer.getUUID());
            if (r != null) r.onRespawn(newPlayer);
            else Run.sendHome(newPlayer);
        });

        ServerPlayerEvents.JOIN.register(DungeonCrawl::onJoin);

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
            ItemStack held = player.getItemInHand(hand);
            Persona.Spell spell = Persona.spellOf(held);
            if (spell != null) {
                Run r = runOf(sp.getUUID());
                Run.Member m = r == null ? null : r.members.get(sp.getUUID());
                if (m == null || m.ghost || !sp.isAlive()) {
                    sp.sendSystemMessage(Component.literal("Spells only work inside the dungeon.").withStyle(ChatFormatting.GRAY), true);
                    return InteractionResult.FAIL;
                }
                Persona.cast(sp, spell, m.floor);
                return InteractionResult.SUCCESS;
            }
            Loot.Tier tier = Loot.tierOf(held);
            if (tier == null) return InteractionResult.PASS;
            Loot.open(sp, held, tier);
            return InteractionResult.SUCCESS;
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                Commands.literal("crawl")
                        .executes(DungeonCrawl::help)
                        .then(Commands.literal("help").executes(DungeonCrawl::help))
                        .then(Commands.literal("solo").executes(c -> start(c, true)))
                        .then(Commands.literal("party").executes(c -> start(c, false)))
                        .then(Commands.literal("start").executes(c -> start(c, false)))
                        .then(Commands.literal("join")
                                .executes(c -> join(c, null))
                                .then(Commands.argument("player", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            for (Run r : runs) if (!r.solo) b.suggest(r.leaderName);
                                            return b.buildFuture();
                                        })
                                        .executes(c -> join(c, StringArgumentType.getString(c, "player")))))
                        .then(Commands.literal("leave").executes(DungeonCrawl::leave))
                        .then(Commands.literal("stop").executes(DungeonCrawl::stop))
                        .then(Commands.literal("status").executes(DungeonCrawl::status))
                        .then(Commands.literal("stats").executes(DungeonCrawl::stats))
                        .then(Commands.literal("choose").executes(DungeonCrawl::choose))
                        .then(Commands.literal("race")
                                .executes(DungeonCrawl::choose)
                                .then(Commands.argument("race", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            for (Persona.Race r : Persona.Race.values()) b.suggest(r.name().toLowerCase());
                                            return b.buildFuture();
                                        })
                                        .executes(DungeonCrawl::pickRace)))
                        .then(Commands.literal("class")
                                .executes(DungeonCrawl::choose)
                                .then(Commands.argument("class", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            for (Persona.CrawlerClass k : Persona.CrawlerClass.values()) b.suggest(k.name().toLowerCase());
                                            return b.buildFuture();
                                        })
                                        .executes(DungeonCrawl::pickClass)))
                        .then(Commands.literal("spell").executes(DungeonCrawl::spell))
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
                {"/crawl solo", "enter the dungeon alone (" + Run.SOLO_LIVES + " lives, no revives)"},
                {"/crawl party", "take everyone who is not already crawling in with you"},
                {"/crawl join [player]", "join a party crawl that is already running"},
                {"/crawl leave", "walk out and go back where you were"},
                {"/crawl stop", "end your crawl for everyone in it (leader or operator)"},
                {"/crawl choose", "on floor 3 and deeper: pick your race and class"},
                {"/crawl spell", "get your class spell back if you lost it"},
                {"/crawl status", "every crawl in progress"},
                {"/crawl stats", "your level, kills and achievements"},
        };
        for (String[] l : lines) {
            src.sendSuccess(() -> Component.literal(l[0]).withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(" — " + l[1]).withStyle(ChatFormatting.GRAY)), false);
        }
        return 1;
    }

    private static int start(CommandContext<CommandSourceStack> ctx, boolean solo) {
        CommandSourceStack src = ctx.getSource();
        MinecraftServer server = src.getServer();
        ServerPlayer leader = src.getPlayer();
        if (leader == null) return fail(ctx, "Only a player can start a crawl.");
        if (runOf(leader.getUUID()) != null) return fail(ctx, "You are already in a crawl. Use /crawl leave first.");
        ServerLevel dungeon = server.getLevel(DUNGEON);
        if (dungeon == null) return fail(ctx, "The dungeon dimension is missing. Restart the world with the mod installed.");
        if (dungeon.getDifficulty() == Difficulty.PEACEFUL) {
            return fail(ctx, "The dungeon needs monsters. Set the difficulty to Easy or higher first (/difficulty easy).");
        }
        if (!leader.isAlive() || leader.isSpectator()) return fail(ctx, "You need to be alive and not spectating to start a crawl.");
        List<ServerPlayer> party = new ArrayList<>();
        party.add(leader);
        if (!solo) {
            // Everyone who is free comes along; players in another crawl are left alone.
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p != leader && p.isAlive() && !p.isSpectator() && runOf(p.getUUID()) == null) party.add(p);
            }
        }
        Run run = new Run(server, dungeon, leader, solo);
        runs.add(run);
        run.start(party);
        return party.size();
    }

    private static int join(CommandContext<CommandSourceStack> ctx, String leaderName) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return fail(ctx, "Only a player can join a crawl.");
        if (runOf(player.getUUID()) != null) return fail(ctx, "You are already in a crawl.");
        if (!player.isAlive() || player.isSpectator()) return fail(ctx, "You need to be alive and not spectating to join.");
        List<Run> open = new ArrayList<>();
        for (Run r : runs) {
            if (!r.solo && (leaderName == null || r.leaderName.equalsIgnoreCase(leaderName))) open.add(r);
        }
        if (open.isEmpty()) {
            return fail(ctx, leaderName == null
                    ? "There is no party crawl to join. Use /crawl party to start one, or /crawl solo to go alone."
                    : leaderName + " is not leading a party crawl. Solo crawls cannot be joined.");
        }
        if (open.size() > 1) return fail(ctx, "More than one party is crawling. Use /crawl join <leader name>.");
        open.get(0).join(player);
        return 1;
    }

    private static int leave(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        Run run = player == null ? null : runOf(player.getUUID());
        if (run == null) return fail(ctx, "You are not in a crawl.");
        run.leave(player);
        return 1;
    }

    private static int stop(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayer();
        boolean operator = Commands.LEVEL_GAMEMASTERS.check(src.permissions());
        Run mine = player == null ? null : runOf(player.getUUID());
        if (mine != null) {
            if (!operator && !player.getUUID().equals(mine.leader)) {
                return fail(ctx, "Only the player who started the crawl, or an operator, can stop it. Use /crawl leave to go on your own.");
            }
            mine.end("Stopped");
            src.sendSuccess(() -> text("The crawl has been stopped.", ChatFormatting.GRAY), true);
            return 1;
        }
        if (runs.isEmpty()) return fail(ctx, "No crawl is running.");
        if (!operator) return fail(ctx, "You are not in a crawl.");
        // An operator outside the dungeon shuts everything down.
        int stopped = runs.size();
        for (Run r : new ArrayList<>(runs)) r.end("Stopped");
        src.sendSuccess(() -> text("Stopped " + stopped + (stopped == 1 ? " crawl." : " crawls."), ChatFormatting.GRAY), true);
        return stopped;
    }

    private static int status(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        if (runs.isEmpty()) return fail(ctx, "No crawl is running. Use /crawl solo or /crawl party.");
        for (Run r : new ArrayList<>(runs)) {
            src.sendSuccess(() -> text((r.solo ? "Solo crawl — " : "Party crawl led by ") + r.leaderName + (r.solo ? "" : " —")
                    + " deepest floor " + r.deepest + " of " + Run.FINAL_FLOOR, ChatFormatting.LIGHT_PURPLE), false);
            for (Run.Member m : r.members.values()) {
                String state = r.online(m) == null ? "offline" : m.ghost ? "ghost" : m.lives + (m.lives == 1 ? " life" : " lives");
                String who = m.race == null && m.cls == null ? "" : " (" + (m.race == null ? "?" : m.race.title) + " " + (m.cls == null ? "?" : m.cls.title) + ")";
                src.sendSuccess(() -> text("  " + m.name + who + " — floor " + m.floor + ", " + state + ", " + m.kills + " kills", ChatFormatting.GRAY), false);
            }
        }
        for (Store.SavedRun s : paused) {
            src.sendSuccess(() -> text("Paused " + (s.solo ? "solo" : "party") + " crawl of " + s.leaderName + " on floor " + s.deepest
                    + " — it continues when one of its crawlers joins", ChatFormatting.DARK_GRAY), false);
        }
        return runs.size();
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

    private static Run.Member memberOf(ServerPlayer player) {
        Run r = player == null ? null : runOf(player.getUUID());
        return r == null ? null : r.members.get(player.getUUID());
    }

    private static int choose(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        Run.Member m = memberOf(player);
        if (m == null) return fail(ctx, "You are not in a crawl.");
        if (m.floor < Persona.PICK_FLOOR) return fail(ctx, "Races and classes are chosen on floor " + Persona.PICK_FLOOR + ". Keep going.");
        Persona.showMenu(player, m);
        return 1;
    }

    private static int pickRace(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        Run r = player == null ? null : runOf(player.getUUID());
        if (r == null) return fail(ctx, "You are not in a crawl.");
        Persona.Race race = Persona.race(StringArgumentType.getString(ctx, "race"));
        if (race == null) return fail(ctx, "Unknown race. Type /crawl choose to see the list.");
        String problem = r.pickRace(player, race);
        return problem == null ? 1 : fail(ctx, problem);
    }

    private static int pickClass(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        Run r = player == null ? null : runOf(player.getUUID());
        if (r == null) return fail(ctx, "You are not in a crawl.");
        Persona.CrawlerClass cls = Persona.crawlerClass(StringArgumentType.getString(ctx, "class"));
        if (cls == null) return fail(ctx, "Unknown class. Type /crawl choose to see the list.");
        String problem = r.pickClass(player, cls);
        return problem == null ? 1 : fail(ctx, problem);
    }

    private static int spell(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        Run.Member m = memberOf(player);
        if (m == null) return fail(ctx, "You are not in a crawl.");
        if (m.cls == null) return fail(ctx, "You get a spell when you pick a class on floor " + Persona.PICK_FLOOR + ".");
        Persona.giveSpell(player, m.cls.spell);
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
        Run run = player == null ? null : runOf(player.getUUID());
        if (run == null) return fail(ctx, "You are not in a crawl.");
        run.skipFloor(player);
        return 1;
    }
}
