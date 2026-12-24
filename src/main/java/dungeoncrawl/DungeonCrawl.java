package dungeoncrawl;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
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
    /** Set while the server shuts down, after the crawls were saved. */
    private static boolean stopping;
    private static final List<net.minecraft.world.entity.Entity> strays = new ArrayList<>();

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
            Announcer.say(player, saved.floor != null
                    ? "Welcome back. The dungeon kept your place: floor " + resumed.deepest + ", rooms you cleared stay cleared, and "
                            + Floor.clock(saved.floor.ticksLeft / 20) + " left on the clock. Monsters in half-fought rooms have regrouped."
                    : "Welcome back. The dungeon kept your place: floor " + resumed.deepest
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
            Locker.init(server);
            Bombs.clear();
            Persona.clearDomes();
            Companions.clear();
            Monsters.load();
            loadPaused();
            // Developer-only: write the player cheat sheet from the mod's data, then stop.
            if ("1".equals(System.getenv("DUNGEONCRAWL_CHEATSHEET"))) {
                try {
                    CheatSheet.write(server);
                } catch (Exception e) {
                    LOG.error("CHEATSHEET failed", e);
                }
                server.halt(false);
                return;
            }
            if (server.getLevel(DUNGEON) == null) {
                LOG.error("The dungeon dimension did not load. /crawl start will not work in this world.");
            }
            // Developer-only automated playthrough; see README.
            if (System.getenv("DUNGEONCRAWL_SELFTEST") != null) SelfTest.begin(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            // Save running crawls first so they can be continued next time.
            Store.save();
            stopping = true;
        });
        // Minecraft saves the world once more after SERVER_STOPPING; that save must still include the crawls,
        // so they are only forgotten once the server has fully stopped.
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            runs.clear();
            paused.clear();
            stopping = false;
        });
        ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> {
            if (!stopping) Store.save();
        });

        // Monsters and traders left in the world by a floor that is no longer running (the game was closed
        // mid-fight, or the floor collapsed while its chunks were unloaded) are cleared away when they load.
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> Atmosphere.onChunkLoad(level, chunk));
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (!world.dimension().equals(DUNGEON) || !entity.entityTags().contains(Floor.MOB_TAG)) return;
            for (String t : entity.entityTags()) {
                if (!t.startsWith(Floor.GEN_PREFIX)) continue;
                for (Run r : runs) for (Floor f : r.floors.values()) if (!f.closed && f.genTag.equals(t)) {
                    Wilds.onLoad(entity);
                    return;
                }
            }
            strays.add(entity);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!strays.isEmpty()) {
                for (net.minecraft.world.entity.Entity e : strays) if (!e.isRemoved()) e.discard();
                strays.clear();
            }
            for (Run r : new ArrayList<>(runs)) r.tick();
            Bombs.tick(server);
            Companions.tick(server);
            Persona.tick(server);
            SelfTest.tick(server);
            Demo.tick();
            Organize.tick(server);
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
            // Arcane Shield blocks everything except falling out of the world and /kill.
            if (Persona.shielded(victim) && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                Persona.shieldBlocked(victim);
                return false;
            }
            if (!(source.getEntity() instanceof ServerPlayer attacker) || attacker == victim) return true;
            Run r = runOf(victim.getUUID());
            return r == null || !r.isMember(attacker.getUUID());
        });

        // Spells are skills, not items: take them out before death drops anything. They come back on
        // respawn (or straight away if a totem saves you).
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer player && runOf(player.getUUID()) != null) {
                Persona.removeSpellItems(player);
                Run r = runOf(player.getUUID());
                r.afterDeathCheck(player);
            }
            return true;
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            Run r = runOf(newPlayer.getUUID());
            if (r != null) r.onRespawn(newPlayer);
            else Run.sendHome(newPlayer);
        });

        ServerPlayerEvents.JOIN.register(DungeonCrawl::onJoin);
        ServerPlayerEvents.JOIN.register(Look::offer);
        ServerPlayerEvents.LEAVE.register(Look::forget);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> Companions.onEntityLoad(entity));
        ServerPlayerEvents.JOIN.register(Demo::onJoin);

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
            ItemStack held = player.getItemInHand(hand);
            if (Journal.isJournal(held) && sp.isShiftKeyDown()) {
                // Sneak + right-click: the stat window instead of the book.
                Stats.openWindow(sp);
                return InteractionResult.SUCCESS;
            }
            if (Journal.isJournal(held)) {
                // Rewrite the pages first, then let the game open the book as usual.
                Journal.refresh(sp, held);
                return InteractionResult.PASS;
            }
            Persona.Spell spell = Persona.spellOf(held);
            if (spell != null) {
                Run r = runOf(sp.getUUID());
                Run.Member m = r == null ? null : r.members.get(sp.getUUID());
                if (m == null || m.ghost || !sp.isAlive()) {
                    sp.sendSystemMessage(Component.literal("Spells only work inside the dungeon.").withStyle(ChatFormatting.GRAY), true);
                    return InteractionResult.FAIL;
                }
                Persona.cast(sp, m, spell);
                return InteractionResult.SUCCESS;
            }
            Arsenal.Weapon weapon = Arsenal.typeOf(held);
            if (weapon != null) {
                Run r = runOf(sp.getUUID());
                Run.Member m = r == null ? null : r.members.get(sp.getUUID());
                if (m == null || m.ghost || !sp.isAlive() || !sp.level().dimension().equals(DUNGEON)) {
                    sp.sendSystemMessage(Component.literal("Magic weapons only work inside the dungeon.").withStyle(ChatFormatting.GRAY), true);
                    return InteractionResult.FAIL;
                }
                Arsenal.fire(sp, m, held, weapon);
                return InteractionResult.SUCCESS;
            }
            Bombs.Bomb bomb = Bombs.typeOf(held);
            if (bomb != null) {
                Run r = runOf(sp.getUUID());
                Run.Member m = r == null ? null : r.members.get(sp.getUUID());
                if (m == null || m.ghost || !sp.isAlive() || !sp.level().dimension().equals(DUNGEON)) {
                    sp.sendSystemMessage(Component.literal("Bombs only work inside the dungeon.").withStyle(ChatFormatting.GRAY), true);
                    return InteractionResult.FAIL;
                }
                Bombs.throwBomb(sp, held, bomb, m.floor);
                return InteractionResult.SUCCESS;
            }
            Persona.Spell tome = Persona.tomeOf(held);
            if (tome != null) {
                Persona.learn(sp, held, tome, runOf(sp.getUUID()) != null);
                return InteractionResult.SUCCESS;
            }
            if (Locker.use(sp, held)) return InteractionResult.SUCCESS;
            if (Alchemy.isKit(held)) {
                Alchemy.useKit(sp, held);
                return InteractionResult.SUCCESS;
            }
            if (Alchemy.isManaDraught(held)) {
                Run r = runOf(sp.getUUID());
                Alchemy.drinkMana(sp, held, r == null ? null : r.members.get(sp.getUUID()));
                return InteractionResult.SUCCESS;
            }
            Loot.Tier tier = Loot.tierOf(held);
            if (tier == null) return InteractionResult.PASS;
            Loot.open(sp, held, tier);
            return InteractionResult.SUCCESS;
        });

        // The barrel in start and safe rooms opens your personal locker.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer sp) || !level.dimension().equals(DUNGEON)) return InteractionResult.PASS;
            var state = level.getBlockState(hit.getBlockPos());
            if (state.is(net.minecraft.world.level.block.Blocks.LEVER)) {
                if (hand == net.minecraft.world.InteractionHand.MAIN_HAND) Wilds.onLever(sp, hit.getBlockPos());
                return InteractionResult.PASS;
            }
            boolean barrel = state.is(net.minecraft.world.level.block.Blocks.BARREL);
            boolean stand = state.is(net.minecraft.world.level.block.Blocks.BREWING_STAND);
            boolean altar = state.is(net.minecraft.world.level.block.Blocks.ENCHANTING_TABLE);
            Workshop.Table table = Workshop.Table.byBlock(state);
            if (!barrel && !stand && !altar && table == null) return InteractionResult.PASS;
            if (runOf(sp.getUUID()) == null) return InteractionResult.FAIL;
            if (hand != net.minecraft.world.InteractionHand.MAIN_HAND) return InteractionResult.SUCCESS;
            if (altar) {
                Stats.openWindow(sp);
            } else if (table != null) {
                Workshop.showMenu(sp, table);
            } else if (barrel) {
                Hud.hide(sp);
                Locker.openFor(sp);
            } else if (Store.get(sp.getUUID()).alchemy) {
                Alchemy.showMenu(sp);
            } else {
                Announcer.info(sp, "This brewing stand needs an Alchemy Table. The Quartermaster sells one for 25 emeralds.");
            }
            return InteractionResult.SUCCESS;
        });

        // Talking to a trader: move the side panel out of the trade window's way straight away.
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (player instanceof ServerPlayer sp && entity instanceof WanderingTrader && entity.entityTags().contains(Floor.MOB_TAG)) Hud.hide(sp);
            if (player instanceof ServerPlayer sp && hand == net.minecraft.world.InteractionHand.MAIN_HAND
                    && Wilds.useOnKiwi(sp, entity, player.getItemInHand(hand))) return InteractionResult.SUCCESS;
            return InteractionResult.PASS;
        });

        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (source.getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker && attacker.entityTags().contains(Floor.MOB_TAG) && !blocked) {
                Monsters.onHit(attacker, entity);
            }
            if (!entity.entityTags().contains(Floor.MOB_TAG)) return;
            for (Run r : runs) r.onMobDamaged(entity);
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
                        .then(Commands.literal("spells").executes(DungeonCrawl::spell))
                        .then(Commands.literal("hud").executes(DungeonCrawl::hud))
                        .then(Commands.literal("version").executes(DungeonCrawl::version))
                        .then(Commands.literal("look").executes(DungeonCrawl::look))
                        .then(Commands.literal("journal").executes(DungeonCrawl::journal))
                        .then(Commands.literal("map").executes(DungeonCrawl::map))
                        .then(Commands.literal("organize").executes(DungeonCrawl::organize))
                        .then(Commands.literal("sort").executes(DungeonCrawl::organize))
                        .then(Commands.literal("monsters").executes(DungeonCrawl::monsters))
                        .then(Commands.literal("companion")
                                .executes(DungeonCrawl::companions)
                                .then(Commands.literal("add")
                                        .then(Commands.argument("type", StringArgumentType.word())
                                                .suggests((c, b) -> {
                                                    for (String t : Companions.TYPES) b.suggest(t);
                                                    return b.buildFuture();
                                                })
                                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                                        .executes(c -> companionResult(c, Companions.add(c.getSource().getPlayerOrException(),
                                                                StringArgumentType.getString(c, "type"), StringArgumentType.getString(c, "name")))))))
                                .then(Commands.literal("remove")
                                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                                .executes(c -> companionResult(c, Companions.remove(c.getSource().getPlayerOrException(),
                                                        StringArgumentType.getString(c, "name"))))))
                                .then(Commands.literal("skin")
                                        .then(Commands.argument("name", StringArgumentType.string())
                                                .then(Commands.argument("skin", StringArgumentType.greedyString())
                                                        .executes(c -> companionResult(c, Companions.setSkin(c.getSource().getPlayerOrException(),
                                                                StringArgumentType.getString(c, "name"), StringArgumentType.getString(c, "skin"))))))))
                        .then(Commands.literal("workshop")
                                .then(Commands.literal("make")
                                        .then(Commands.argument("recipe", StringArgumentType.word())
                                                .suggests((c, b) -> {
                                                    for (Workshop.Recipe r : Workshop.RECIPES) b.suggest(r.id());
                                                    return b.buildFuture();
                                                })
                                                .executes(DungeonCrawl::workshopMake)))
                                .then(Commands.literal("armorer")
                                        .then(Commands.literal("repair").executes(c -> workshopArmorer(c, false)))
                                        .then(Commands.literal("reinforce").executes(c -> workshopArmorer(c, true))))
                                .then(Commands.argument("table", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            for (Workshop.Table t : Workshop.Table.values()) b.suggest(t.id());
                                            return b.buildFuture();
                                        })
                                        .executes(DungeonCrawl::workshopMenu)))
                        .then(Commands.literal("alchemy").executes(DungeonCrawl::alchemyMenu))
                        .then(Commands.literal("brew")
                                .then(Commands.argument("potion", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            for (Alchemy.Recipe r : Alchemy.RECIPES) b.suggest(r.id());
                                            return b.buildFuture();
                                        })
                                        .executes(DungeonCrawl::brew)))
                        .then(Commands.literal("stat")
                                .then(Commands.argument("stat", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            for (Stats.Stat st : Stats.Stat.values()) b.suggest(st.name().toLowerCase());
                                            return b.buildFuture();
                                        })
                                        .executes(c -> spendStat(c, 1))
                                        .then(Commands.argument("amount", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 45))
                                                .executes(c -> spendStat(c, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "amount"))))))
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
                                .executes(DungeonCrawl::skip))
                        .then(Commands.literal("timer")
                                .executes(DungeonCrawl::timerInfo)
                                .then(Commands.argument("percent", com.mojang.brigadier.arguments.IntegerArgumentType.integer(25, 400))
                                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                        .executes(DungeonCrawl::timerSet)))));
    }

    /** Lists how long each floor lasts before it collapses. */
    private static int timerInfo(CommandContext<CommandSourceStack> ctx) {
        StringBuilder sb = new StringBuilder("Collapse timers (" + Store.timerPercent() + "% of normal):");
        for (int n = 1; n <= Run.FINAL_FLOOR; n++) {
            int g = Floor.gridFor(n);
            sb.append("\n Floor ").append(n).append(": ").append(g * g).append(" rooms, ").append(Floor.clock(Floor.secondsFor(n)));
        }
        sb.append("\nOperators: /crawl timer <25-400> changes it for floors built from now on.");
        ctx.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }

    private static int timerSet(CommandContext<CommandSourceStack> ctx) {
        int pct = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "percent");
        Store.setTimerPercent(pct);
        ctx.getSource().sendSuccess(() -> Component.literal("Collapse timers set to " + pct + "% of normal. Floor 1 now lasts "
                + Floor.clock(Floor.secondsFor(1)) + ", floor " + Run.FINAL_FLOOR + " " + Floor.clock(Floor.secondsFor(Run.FINAL_FLOOR))
                + ". Floors already built keep their clock."), true);
        return 1;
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
                {"/crawl spell", "get your spell items back if you lost them"},
                {"/crawl stats", "your stats, points to spend, achievements"},
                {"/crawl hud", "turn the side panel on or off"},
                {"/crawl organize", "merge duplicates and sort your backpack (or click the hopper in your crafting grid)"},
                {"/crawl alchemy", "brew potions (needs an Alchemy Table, in a safe room)"},
                {"/crawl workshop <table>", "use your sapper, armorer or kitchen table (or click it in a safe room)"},
                {"/crawl monsters", "every kind of monster the dungeon knows"},
                {"/crawl look", "get the custom 3D weapons, bombs, loot boxes and sounds, if you said no before"},
                {"/crawl version", "which version of the mod is running"},
                {"/crawl journal", "get your Crawler's Journal: progress level by level"},
                {"/crawl map", "get this floor's Crawler's Map: only the rooms you've found"},
                {"/crawl companion", "add, name, dress and remove your companions"},
                {"/crawl status", "every crawl in progress"},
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
        src.sendSuccess(() -> text("Level " + d.level + " (" + d.xp + "/" + d.xpForNextLevel() + " xp) · " + d.unspentPoints() + " points to spend", ChatFormatting.AQUA), false);
        src.sendSuccess(() -> text(" Kills " + d.kills + " · Deaths " + d.deaths + " · Rooms " + d.roomsCleared
                + " · Deepest " + d.deepestFloor + " · Wins " + d.wins, ChatFormatting.GRAY), false);
        Stats.showSheet(player, canSpendPoints(player));
        if (src.getPlayer() == player) Stats.openWindow(player);
        List<String> earned = new ArrayList<>();
        for (Achievement a : Achievement.values()) if (d.achievements.contains(a.name())) earned.add(a.title);
        src.sendSuccess(() -> Component.literal("Achievements " + d.achievements.size() + "/" + Achievement.values().length + " (hover to list)")
                .withStyle(st -> st.withColor(ChatFormatting.GOLD).withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(
                        Component.literal(earned.isEmpty() ? "None yet." : String.join("\n", earned))))), false);
        if (!d.learnedSpells.isEmpty()) {
            List<String> known = new ArrayList<>();
            for (Persona.Spell sp : Persona.Spell.values()) if (d.learnedSpells.contains(sp.name())) known.add(sp.title + " (lv " + Persona.spellLevel(d, sp) + ")");
            src.sendSuccess(() -> text("Spells learned: " + String.join(", ", known), ChatFormatting.AQUA), false);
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
        Persona.giveSpells(player, m.cls);
        if (m.cls == null && Store.get(player.getUUID()).learnedSpells.isEmpty()) {
            return fail(ctx, "You get your first spell when you pick a class on floor " + Persona.PICK_FLOOR + ", or by reading a spell tome.");
        }
        return 1;
    }

    private static int monsters(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        src.sendSuccess(() -> text("Custom monsters (" + Monsters.all().size() + "):", ChatFormatting.AQUA), false);
        for (Monsters.Def d : Monsters.all()) {
            src.sendSuccess(() -> Component.literal(" " + d.name).withColor(Monsters.color(d))
                    .append(Component.literal(" floors " + d.minFloor + "-" + d.maxFloor + (d.abilities.isEmpty() ? "" : ", " + String.join(", ", d.abilities)))
                            .withStyle(ChatFormatting.GRAY)), false);
        }
        return Monsters.all().size();
    }

    private static int companionResult(CommandContext<CommandSourceStack> ctx, String problem) {
        if (problem != null) return fail(ctx, problem);
        return companions(ctx);
    }

    private static int companions(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return fail(ctx, "Only a player has companions.");
        Store.PlayerData d = Store.get(player.getUUID());
        CommandSourceStack src = ctx.getSource();
        src.sendSuccess(() -> text("Companions (" + d.companions.size() + "/" + Companions.MAX + ")", ChatFormatting.AQUA, ChatFormatting.BOLD), false);
        for (Store.CompanionDef c : d.companions) {
            src.sendSuccess(() -> text(" " + c.name + " — " + c.type + (c.skin.isEmpty() ? "" : ", skin " + c.skin), ChatFormatting.WHITE), false);
        }
        src.sendSuccess(() -> text(" /crawl companion add <fighter|cat|raptor> <name>", ChatFormatting.GRAY), false);
        src.sendSuccess(() -> text(" /crawl companion skin <name> <skin>   (see SKINS.md)", ChatFormatting.GRAY), false);
        src.sendSuccess(() -> text(" /crawl companion remove <name>", ChatFormatting.GRAY), false);
        return 1;
    }

    private static int organize(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return fail(ctx, "Only a player has an inventory to organize.");
        Organize.organize(player);
        return 1;
    }

    private static int map(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return fail(ctx, "Only a crawler can carry a map.");
        Run r = runOf(player.getUUID());
        Run.Member m = r == null ? null : r.members.get(player.getUUID());
        Floor f = m == null ? null : r.floors.get(m.floor);
        if (f == null || f.closed) return fail(ctx, "You need to be on a dungeon floor for a map.");
        if (Minimap.give(player, f)) {
            ctx.getSource().sendSuccess(() -> text("Here's the Crawler's Map for floor " + f.number + ". Hold it in your off-hand (press F) to keep it on screen.", ChatFormatting.GRAY), false);
        } else {
            ctx.getSource().sendSuccess(() -> text("You already have this floor's map. It fills in as your party finds rooms.", ChatFormatting.GRAY), false);
        }
        return 1;
    }

    private static int journal(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return fail(ctx, "Only a player has a journal.");
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (Journal.isJournal(inv.getItem(i))) {
                Journal.refresh(player, inv.getItem(i));
                ctx.getSource().sendSuccess(() -> text("Your Crawler's Journal is up to date. Hold it and right-click to read.", ChatFormatting.GRAY), false);
                return 1;
            }
        }
        Loot.give(player, Journal.create(player));
        ctx.getSource().sendSuccess(() -> text("Here's your Crawler's Journal. Hold it and right-click to read.", ChatFormatting.GRAY), false);
        return 1;
    }

    public static String version() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
    }

    /** Offers the custom look again, for someone who said no the first time. */
    private static int look(CommandContext<CommandSourceStack> c) {
        ServerPlayer player = c.getSource().getPlayer();
        if (player == null) return 0;
        if (Look.has(player)) {
            Announcer.info(player, "You already have the custom look.");
        } else {
            Look.offer(player);
            Announcer.info(player, "Offering the custom look. If nothing pops up, set Server Resource Packs to Prompt or Enabled for this server (Multiplayer, Edit) and rejoin.");
        }
        return 1;
    }

    private static int version(CommandContext<CommandSourceStack> ctx) {
        ctx.getSource().sendSuccess(() -> text("Dungeon Crawl " + version() + " for Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().name(),
                ChatFormatting.LIGHT_PURPLE), false);
        return 1;
    }

    /** Brewing works in a start or safe room, once you own an Alchemy Table. */
    private static String brewProblem(ServerPlayer player) {
        if (player == null) return "Only a player can brew.";
        if (!Store.get(player.getUUID()).alchemy) return "You need an Alchemy Table first. The Quartermaster sells one for 25 emeralds.";
        Run r = runOf(player.getUUID());
        Run.Member m = r == null ? null : r.members.get(player.getUUID());
        Floor f = m == null ? null : r.floors.get(m.floor);
        Floor.Room room = f == null ? null : f.roomAt(player.blockPosition());
        if (room == null || !room.isHaven()) return "Brew at the brewing stand in a start or safe room.";
        return null;
    }

    /** Tables only work in a start or safe room. */
    private static String havenProblem(ServerPlayer player) {
        if (player == null) return "Only a player can use a table.";
        Run r = runOf(player.getUUID());
        Run.Member m = r == null ? null : r.members.get(player.getUUID());
        Floor f = m == null ? null : r.floors.get(m.floor);
        Floor.Room room = f == null ? null : f.roomAt(player.blockPosition());
        if (room == null || !room.isHaven()) return "Use your tables in a start or safe room.";
        return null;
    }

    private static int workshopMenu(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        String problem = havenProblem(player);
        if (problem != null) return fail(ctx, problem);
        Workshop.Table t = Workshop.Table.byId(StringArgumentType.getString(ctx, "table"));
        if (t == null) return fail(ctx, "Tables: sapper, armorer, kitchen.");
        Workshop.showMenu(player, t);
        return 1;
    }

    private static int workshopMake(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        String problem = havenProblem(player);
        if (problem != null) return fail(ctx, problem);
        Workshop.Recipe r = Workshop.recipe(StringArgumentType.getString(ctx, "recipe"));
        if (r == null) return fail(ctx, "Unknown recipe. Click a table in a safe room for the list.");
        String why = Workshop.make(player, r);
        return why == null ? 1 : fail(ctx, why);
    }

    private static int workshopArmorer(CommandContext<CommandSourceStack> ctx, boolean reinforce) {
        ServerPlayer player = ctx.getSource().getPlayer();
        String problem = havenProblem(player);
        if (problem != null) return fail(ctx, problem);
        String why = reinforce ? Workshop.reinforce(player) : Workshop.repair(player);
        return why == null ? 1 : fail(ctx, why);
    }

    private static int alchemyMenu(CommandContext<CommandSourceStack> ctx) {
        String problem = brewProblem(ctx.getSource().getPlayer());
        if (problem != null) return fail(ctx, problem);
        Alchemy.showMenu(ctx.getSource().getPlayer());
        return 1;
    }

    private static int brew(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        String problem = brewProblem(player);
        if (problem != null) return fail(ctx, problem);
        Alchemy.Recipe r = Alchemy.recipe(StringArgumentType.getString(ctx, "potion"));
        if (r == null) return fail(ctx, "Unknown potion. Type /crawl alchemy for the list.");
        String why = Alchemy.brew(player, r);
        return why == null ? 1 : fail(ctx, why);
    }

    private static int hud(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return fail(ctx, "Only a player has a HUD.");
        Store.PlayerData d = Store.get(player.getUUID());
        d.hud = !d.hud;
        if (!d.hud) Hud.hide(player);
        ctx.getSource().sendSuccess(() -> text("Side panel " + (d.hud ? "on" : "off") + ". Type /crawl hud to switch it back.", ChatFormatting.GRAY), false);
        return 1;
    }

    /** Stat points can be spent once you have a race and class, in a start or safe room. */
    static boolean canSpendPoints(ServerPlayer player) {
        Run r = runOf(player.getUUID());
        Run.Member m = r == null ? null : r.members.get(player.getUUID());
        if (m == null || !m.picked() || m.ghost) return false;
        Floor f = r.floors.get(m.floor);
        Floor.Room room = f == null ? null : f.roomAt(player.blockPosition());
        return room != null && room.isHaven();
    }

    private static int spendStat(CommandContext<CommandSourceStack> ctx, int amount) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return fail(ctx, "Only a player has stats.");
        Stats.Stat stat = Stats.stat(StringArgumentType.getString(ctx, "stat"));
        if (stat == null) return fail(ctx, "Unknown stat. Use strength, constitution, dexterity, intelligence or charisma.");
        if (!canSpendPoints(player)) {
            return fail(ctx, "Stat points are spent in a start or safe room, after you've picked a race and class on floor " + Persona.PICK_FLOOR + ".");
        }
        Store.PlayerData d = Store.get(player.getUUID());
        String problem = Stats.spend(d, stat, amount);
        if (problem != null) return fail(ctx, problem);
        Stats.apply(player);
        ctx.getSource().sendSuccess(() -> text(stat.title + " is now " + Stats.value(d, stat) + ". " + d.unspentPoints() + " point"
                + (d.unspentPoints() == 1 ? "" : "s") + " left.", ChatFormatting.GREEN), false);
        if (d.unspentPoints() > 0) Stats.showSheet(player, true);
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
