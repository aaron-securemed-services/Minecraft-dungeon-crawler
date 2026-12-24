package dungeoncrawl;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.UUID;

/**
 * Developer-only end-to-end test. When the server is started with the environment variable
 * DUNGEONCRAWL_SELFTEST set, a fake player plays through all ten floors, then solo, side-by-side and
 * party scenarios with a second fake player, logging "SELFTEST ..." lines and shutting the server down with a PASS or FAIL result.
 * It does nothing in normal play.
 */
final class SelfTest {
    private static final ArrayDeque<Runnable> steps = new ArrayDeque<>();
    private static int wait;
    private static int failures;
    private static UUID id;
    private static UUID buddyId;
    private static final java.util.List<UUID> fakes = new ArrayList<>();
    private static MinecraftServer server;

    static int begin(MinecraftServer s) {
        server = s;
        failures = 0;
        fakes.clear();
        try {
            id = spawnFake("Tester");
        } catch (Throwable t) {
            log("FAIL creating fake player: " + t);
            t.printStackTrace();
            return 0;
        }
        String mode = System.getenv("DUNGEONCRAWL_SELFTEST");
        if ("restart1".equals(mode)) {
            // Part 1 of the real restart test: a solo crawl reaches floor 2, then the server shuts down normally.
            step(2, () -> cmd("crawl solo"));
            step(5, () -> run().skipFloor(p()));
            step(60, () -> {
                check(run() != null && run().solo && run().deepest == 2, "solo crawl on floor 2 before the restart");
                log(failures == 0 ? "RESULT PASS" : "RESULT FAIL (" + failures + ")");
                server.halt(false);
            });
            return 1;
        }
        if ("restart2".equals(mode)) {
            // Part 2: the world opens again and the crawler is put back on floor 2.
            step(5, () -> {
                if (run() == null) DungeonCrawl.onJoin(p());
                check(run() != null && run().solo && run().deepest == 2, "crawl continues on floor 2 after a real restart");
                check(p().level().dimension().equals(DungeonCrawl.DUNGEON), "crawler is back in the dungeon");
                log(failures == 0 ? "RESULT PASS" : "RESULT FAIL (" + failures + ")");
                server.halt(false);
            });
            return 1;
        }
        step(2, () -> cmd("crawl party"));
        if ("wild".equals(System.getenv("DUNGEONCRAWL_SELFTEST"))) {
            wildOnly();
            return 1;
        }
        if ("atmos".equals(System.getenv("DUNGEONCRAWL_SELFTEST"))) {
            atmosOnly();
            return 1;
        }
        step(5, () -> {
            check(run() != null && !run().solo && run().maxLives == Run.PARTY_LIVES, "party run started");
            check(p().level().dimension().equals(DungeonCrawl.DUNGEON), "player in dungeon dim");
            check(p().gameMode() == GameType.ADVENTURE, "adventure mode");
            check(p().getItemBySlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND).is(net.minecraft.world.item.Items.SHIELD), "starter shield in off-hand");
            check(p().getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(net.minecraft.world.item.Items.LEATHER_CHESTPLATE), "starter armour worn");
            planFloor(1);
        });
        return 1;
    }

    /** Skips down all 18 floors and checks every corner of each floor has its theme's atmosphere (DUNGEONCRAWL_SELFTEST=atmos). */
    private static void atmosOnly() {
        for (int n = 1; n <= Run.FINAL_FLOOR; n++) {
            final int number = n;
            if (n > 1) step(5, () -> run().skipFloor(p()));
            step(60, () -> {
                if (number == Persona.PICK_FLOOR) {
                    cmd("crawl race ogrekin");
                    cmd("crawl class duelist");
                }
                Floor f = floor();
                int bad = 0;
                String where = "";
                for (Floor.Room[] row : f.rooms) for (Floor.Room r : row) {
                    var b = biomeAt(f, r.center());
                    if (!b.is(Atmosphere.key(f.theme))) {
                        bad++;
                        where = r.center() + " is " + b.unwrapKey().map(k -> k.identifier().toString()).orElse("?");
                    }
                }
                check(bad == 0, "floor " + f.number + " (" + f.theme.name().toLowerCase() + ", grid " + f.grid + ", origin " + f.origin + ") every room has its atmosphere" + (bad > 0 ? ": " + bad + " wrong, e.g. " + where : ""));
                int dim = 15;
                for (int x = 3; x < Floor.ROOM - 3; x += 2) for (int z = 3; z < Floor.ROOM - 3; z += 2) {
                    BlockPos at = f.start.min.offset(x, 1, z);
                    if (f.level.getBlockState(at).isAir()) dim = Math.min(dim, f.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, at));
                }
                check(dim >= 5, "floor " + f.number + " start room is lit everywhere at walking height: darkest spot " + dim);
            });
        }
        step(5, () -> {
            log(failures == 0 ? "RESULT PASS" : "RESULT FAIL (" + failures + ")");
            server.halt(false);
        });
    }

    /** A quick run of just the floor 5 and 6 checks (DUNGEONCRAWL_SELFTEST=wild). */
    private static void wildOnly() {
        step(5, () -> run().skipFloor(p()));
        step(60, () -> run().skipFloor(p()));
        step(60, () -> {
            cmd("crawl race ogrekin");
            cmd("crawl class duelist");
            run().skipFloor(p());
        });
        step(60, () -> run().skipFloor(p()));
        // Each part queues its own follow-up steps, so the next part is queued only after them.
        step(80, () -> {
            seaQuarter(floor());
            step(40, () -> run().skipFloor(p()));
            int[] waits = {0};
            step(80, () -> {
                // The tests build a whole floor at once, and creatures only move when its light has been worked out.
                BlockPos home = floor().start.center();
                boolean ready = !floor().level.getChunkSource().getLightEngine().hasLightWork() && floor().level.isPositionEntityTicking(home);
                if (!ready && waits[0]++ < 2000) throw new Retry();
                huntingGrounds(floor());
                step(5, () -> tp(floor().bossRoom.center().offset(3, 0, 3)));
                int[] polls = {0};
                step(5, () -> {
                    if (!floor().bossRoom.activated && polls[0]++ < 200) throw new Retry();
                    kiwiCheck(floor(), floor().bossRoom);
                    step(5, () -> {
                        log(failures == 0 ? "RESULT PASS" : "RESULT FAIL (" + failures + ")");
                        server.halt(false);
                    });
                });
            });
        });
    }

    private static UUID spawnFake(String name) throws ReflectiveOperationException {
        // The same name gets the same id every launch, so the restart test finds its crawl again.
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(("DungeonCrawlTest:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8)), name);
        ServerPlayer player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        Connection conn = new Connection(PacketFlow.SERVERBOUND);
        Field f = Connection.class.getDeclaredField("channel");
        f.setAccessible(true);
        f.set(conn, new EmbeddedChannel());
        server.getPlayerList().placeNewPlayer(conn, player, CommonListenerCookie.createInitial(profile, false));
        player.setGameMode(GameType.SURVIVAL);
        fakes.add(profile.id());
        return profile.id();
    }

    private static int countItem(net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < p().getInventory().getContainerSize(); i++) if (p().getInventory().getItem(i).is(item)) n += p().getInventory().getItem(i).getCount();
        return n;
    }

    private static void look(double x, double y, double z, float yaw, float pitch) {
        p().teleportTo((net.minecraft.server.level.ServerLevel) p().level(), x, y, z, java.util.Set.of(), yaw, pitch, false);
    }

    private static Run.Member member() {
        return run().members.get(id);
    }

    private static Run run() {
        return DungeonCrawl.runOf(id);
    }

    private static ServerPlayer buddy() {
        return server.getPlayerList().getPlayer(buddyId);
    }

    private static void buddyCmd(String c) {
        server.getCommands().performPrefixedCommand(buddy().createCommandSourceStack(), c);
    }

    private static ServerPlayer p() {
        return server.getPlayerList().getPlayer(id);
    }

    private static void cmd(String c) {
        server.getCommands().performPrefixedCommand(p().createCommandSourceStack(), c);
    }

    private static void log(String s) {
        DungeonCrawl.LOG.info("SELFTEST {}", s);
    }

    private static void check(boolean ok, String what) {
        if (!ok) failures++;
        log((ok ? "ok   " : "FAIL ") + what);
    }

    private static void step(int delay, Runnable r) {
        steps.add(() -> wait = delay);
        steps.add(r);
    }

    private static Floor floor() {
        Run run = run();
        return run.floors.get(run.members.get(id).floor);
    }

    private static void tp(BlockPos c) {
        p().teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
    }

    /** The stored biome, loading the chunk first: Level.getBiome on an unloaded chunk just guesses from the generator. */
    private static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biomeAt(Floor f, net.minecraft.core.BlockPos pos) {
        return f.level.getChunk(pos).getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(pos.getX()),
                net.minecraft.core.QuartPos.fromBlock(pos.getY()), net.minecraft.core.QuartPos.fromBlock(pos.getZ()));
    }

    private static void planFloor(int n) {
        step(3, () -> {
            Floor f = floor();
            check(f != null && f.number == n, "on floor " + n + " layout " + (f == null ? "?" : f.describe()));
            check(f.roomAt(p().blockPosition()) == f.start, "standing in start room");
            check(f.roomCount() == Floor.gridFor(n) * Floor.gridFor(n) && f.totalTicks == Floor.secondsFor(n) * 20,
                    "floor " + n + " has " + f.roomCount() + " rooms and " + Floor.clock(f.totalTicks / 20) + " on the clock");
            check(f.level.getBlockState(f.start.center()).isAir() && !f.level.getBlockState(f.start.center().below()).isAir(), "start room built");
            check(biomeAt(f, f.start.center()).is(Atmosphere.key(f.theme)) && biomeAt(f, f.bossRoom.center()).is(Atmosphere.key(f.theme)),
                    "floor " + n + " has its " + f.theme.name().toLowerCase() + " atmosphere");
            if (n == 1) newFeatures(f);
            if (n == 5) seaQuarter(f);
            if (n == 6) huntingGrounds(f);
            if (n == 4) {
                // Stat points are spent in a start or safe room once race and class are picked.
                Store.PlayerData d = Store.get(id);
                int before = d.str;
                double dmg = p().getAttributeValue(Attributes.ATTACK_DAMAGE);
                cmd("crawl stat strength 2");
                check(d.unspentPoints() == 0 || d.str == before + 2, "spent stat points: str " + d.str + ", unspent " + d.unspentPoints());
                if (d.str == before + 2) check(p().getAttributeValue(Attributes.ATTACK_DAMAGE) > dmg, "strength adds damage");
            }
            if (n == 3) {
                // Race picks: one first pick, two changes, then a refusal.
                cmd("crawl race ogrekin");
                check(member().race == Persona.Race.OGREKIN, "picked a race on floor 3");
                check(Math.abs(p().getAttributeValue(Attributes.SCALE) - 1.45) < 0.01, "ogrekin is big: scale " + p().getAttributeValue(Attributes.SCALE));
                check(server.getScoreboard().getPlayersTeam("Tester") != null, "title team set");
                cmd("crawl race sprite");
                cmd("crawl race stoneborn");
                cmd("crawl race holdout");
                check(member().race == Persona.Race.STONEBORN && member().raceChanges == 2, "two race changes allowed, third refused");
                check(Math.abs(p().getAttributeValue(Attributes.SCALE) - 0.8) < 0.01, "stoneborn is small");
                check(member().cls == null, "class not picked yet");
            }
            if (n == 4) {
                cmd("crawl race sprite");
                check(member().race == Persona.Race.STONEBORN, "race locked after floor 3");
                boolean hasSpell = false;
                for (int i = 0; i < p().getInventory().getContainerSize(); i++) {
                    if (Persona.spellOf(p().getInventory().getItem(i)) == Persona.Spell.IRON_SKIN) hasSpell = true;
                }
                check(hasSpell, "bulwark has the Iron Skin spell item");
                member().mana = 100;
                check(Persona.cast(p(), member(), Persona.Spell.IRON_SKIN), "spell cast");
                check(p().hasEffect(MobEffects.RESISTANCE), "iron skin gives resistance");
                check(!Persona.cast(p(), member(), Persona.Spell.IRON_SKIN), "spell on cooldown");
                check(p().getMaxHealth() >= 20 + 4 + 8, "race and class health bonuses: " + p().getMaxHealth());
            }
            if (n == 2) {
                // Death and respawn.
                p().hurtServer(f.level, p().damageSources().genericKill(), Float.MAX_VALUE);
                step(3, () -> {
                    check(!p().isAlive(), "player died");
                    check(run().members.get(id).lives == run().maxLives - 1, "lost a life");
                    p().connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
                    // A real client says when it has loaded the world after respawning; until then the server doesn't
                    // move the player's loaded area along with them. The fake player has to say it too.
                    p().connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
                });
                step(5, () -> {
                    int spells = 0;
                    for (int i = 0; i < p().getInventory().getContainerSize(); i++) if (Persona.spellOf(p().getInventory().getItem(i)) != null) spells++;
                    check(spells == 1, "learned spell kept through death, not duplicated: " + spells);
                    int dropped = f.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p().getBoundingBox().inflate(600),
                            e -> Persona.spellOf(e.getItem()) != null).size();
                    check(dropped == 0, "no spell items dropped on death");
                    check(p().isAlive() && p().level().dimension().equals(DungeonCrawl.DUNGEON), "respawned into dungeon");
                    check(floor().roomAt(p().blockPosition()) == floor().start, "respawned at floor start");
                    check(p().gameMode() == GameType.ADVENTURE, "still adventure");
                    rooms(n);
                });
            } else {
                rooms(n);
            }
        });
    }

    private static void rooms(int n) {
        Floor f = floor();
        ArrayList<Floor.Room> order = new ArrayList<>();
        for (Floor.Room[] row : f.rooms) for (Floor.Room r : row) if (r != f.bossRoom) order.add(r);
        order.add(f.bossRoom);
        for (Floor.Room r : order) {
            step(1, () -> tp(r.center().offset(3, 0, 3)));
            int[] polls = {0};
            step(7, () -> {
                // Chunks around a freshly teleported player take a moment; give the room time to wake up.
                if (!r.activated && polls[0]++ < 200) {
                    if (polls[0] == 199) log("DEBUG pos=" + p().blockPosition() + " room=" + (f.roomAt(p().blockPosition()) == r) + " center=" + r.center()
                            + " here=" + run().playersOnFloor(n, true).size() + " alive=" + p().isAlive() + " ticking=" + f.level.isPositionEntityTicking(r.center())
                            + " level=" + (p().level() == f.level) + " closed=" + f.closed + " age=" + f.age);
                    throw new Retry();
                }
                check(r.activated, "room " + r.type + " activated, mobs=" + r.mobs.size() + " traders=" + f.traders.size());
                if (r.isCombat()) check(!r.mobs.isEmpty(), "combat room has mobs");
                if (n == 1 && !r.mobs.isEmpty()) {
                    Mob first = f.loaded(r.mobs.iterator().next());
                    if (first != null) {
                        first.hurtServer(f.level, f.level.damageSources().playerAttack(p()), 1f);
                        check(first.getCustomName() != null && first.getCustomName().getString().contains("■"), "monster shows a health bar: "
                                + (first.getCustomName() == null ? "none" : first.getCustomName().getString()));
                    }
                }
                if (n == 6 && r == f.bossRoom) kiwiCheck(f, r);
                for (UUID mobId : new ArrayList<>(r.mobs)) {
                    Mob m = f.loaded(mobId);
                    check(m != null, "mob is loaded");
                    if (m != null) m.hurtServer(f.level, f.level.damageSources().playerAttack(p()), 1.0e6f);
                }
            });
            step(3, () -> {
                if (r.isCombat()) check(r.cleared, "room " + r.type + " cleared");
            });
        }
        step(2, () -> {
            check(f.stairsOpen, "stairs open");
            if (n == 1) {
                Minimap.update(f);
                check(mapPixel(f, f.bossRoom.center().offset(3, 0, 3)) != 0, "guardian room on the map once visited");
            }
            if (n == 2) {
                boolean hasMap = false;
                for (int i = 0; i < p().getInventory().getContainerSize(); i++) {
                    if (p().getInventory().getItem(i).is(net.minecraft.world.item.Items.COMPASS)) hasMap = true;
                }
                check(hasMap, "district boss gave a stairwell map");
                check(Store.get(id).followers > 0, "followers gained: " + Store.get(id).followers);
            }
            check(f.clearedRooms() == f.combatRooms(), "all rooms cleared " + f.clearedRooms() + "/" + f.combatRooms());
            check(f.monstersKilled == f.totalMonsters, "monster count reaches zero: " + f.monstersKilled + "/" + f.totalMonsters);
            if (n == 3) {
                int opened = 0;
                for (int guard = 0; guard < 200; guard++) {
                    boolean found = false;
                    for (int i = 0; i < p().getInventory().getContainerSize(); i++) {
                        ItemStack s = p().getInventory().getItem(i);
                        Loot.Tier t = Loot.tierOf(s);
                        if (t != null) {
                            Loot.open(p(), s, t);
                            opened++;
                            found = true;
                            break;
                        }
                    }
                    if (!found) break;
                }
                check(opened > 0, "opened " + opened + " loot boxes");
                for (Loot.Tier t : Loot.Tier.values()) {
                    ItemStack s = Loot.box(t);
                    Loot.open(p(), s, t);
                }
                p().getInventory().clearContent();
            }
            tp(f.bossRoom.center());
        });
        if (n == 3) {
            // The stairs refuse a crawler without a class.
            step(8, () -> {
                check(run().members.get(id).floor == 3, "stairs refuse without a class");
                cmd("crawl class hexer");
                check(member().cls == Persona.CrawlerClass.HEXER, "picked hexer");
                cmd("crawl class duelist");
                cmd("crawl class bulwark");
                cmd("crawl class brawler");
                check(member().cls == Persona.CrawlerClass.BULWARK && member().classChanges == 2, "two class changes, third refused");
                check(member().kitGiven, "class kit given once");
                tp(f.bossRoom.center().offset(4, 0, 4));
            });
            step(3, () -> tp(f.bossRoom.center()));
        }
        step(8, () -> {
            if (n >= Run.FINAL_FLOOR) {
                check(run() == null, "run ended in victory");
                check(!p().level().dimension().equals(DungeonCrawl.DUNGEON), "sent home after victory");
                check(p().gameMode() == GameType.SURVIVAL, "gamemode restored");
                check(!Store.get(id).inDungeon, "inDungeon cleared");
                check(Store.get(id).wins == 1, "win recorded; level=" + Store.get(id).level + " ach=" + Store.get(id).achievements.size());
                check(Math.abs(p().getAttributeValue(Attributes.SCALE) - 1.0) < 0.01, "size back to normal at home");
                check(server.getScoreboard().getPlayersTeam("Tester") == null, "title removed at home");
                check(p().getMaxHealth() == 20, "health back to normal at home: " + p().getMaxHealth());
                wipeTest();
            } else {
                check(run() != null && run().members.get(id).floor == n + 1, "descended to floor " + (n + 1));
                planFloor(n + 1);
            }
        });
    }

    /** Big Tina's fight, ended the peaceful way: the potion on Kiwi. */
    private static void kiwiCheck(Floor f, Floor.Room r) {
                // Big Tina's fight, ended the peaceful way: the potion on Kiwi.
                Mob tina = f.loaded(f.bossId);
                check(tina != null && tina.entityTags().contains(Wilds.TINA), "Big Tina is the floor 6 guardian");
                Mob kiwi = f.loaded(f.kiwiId);
                check(kiwi != null && kiwi.entityTags().contains(Wilds.RAPTOR), "Kiwi, a raptor, is with her");
                ItemStack potion = Wilds.takeItAllBack();
                check(potion.get(net.minecraft.core.component.DataComponents.CONSUMABLE) == null, "the potion can't be drunk");
                p().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, potion);
                check(kiwi != null && Wilds.useOnKiwi(p(), kiwi, p().getMainHandItem()), "used the potion on Kiwi");
                check(f.stairsOpen && r.mobs.isEmpty() && f.loaded(f.bossId) == null, "the show is over: stairs open, room empty");
                check(Store.get(id).achievements.contains(Achievement.RECITAL.name()), "Encore achievement");
                long pandas = f.level.getEntitiesOfClass(net.minecraft.world.entity.animal.panda.Panda.class, p().getBoundingBox().inflate(40)).size();
                check(pandas == 2, "Kiwi and Tina are bears again: " + pandas);
    }

    /** Floor 5: the flooded Sea Quarter, the submarine's pump lever and the water items. */
    private static void seaQuarter(Floor f) {
        int sea = 0;
        Floor.Room sub = null;
        for (Floor.Room[] row : f.rooms) for (Floor.Room r : row) {
            if (r.sea) sea++;
            if (r.pool == Wilds.SUB) sub = r;
        }
        check(sea >= 3 && f.bossRoom.pool == Wilds.ISLAND, "Sea Quarter has " + sea + " rooms, boss on an island");
        int[][] depth = Wilds.depths(Wilds.ISLAND);
        BlockPos deep = null;
        for (int x = 0; x < Floor.ROOM && deep == null; x++) for (int z = 0; z < Floor.ROOM; z++) if (depth[x][z] == 3) { deep = f.bossRoom.min.offset(x, 0, z); break; }
        check(deep != null && f.level.getBlockState(deep).is(net.minecraft.world.level.block.Blocks.WATER)
                && f.level.getBlockState(deep.below(2)).is(net.minecraft.world.level.block.Blocks.WATER)
                && !f.level.getBlockState(deep.below(3)).isAir(), "boss room pool is three deep with a floor");
        check(f.level.getBlockState(f.bossRoom.center().below()).is(net.minecraft.world.level.block.Blocks.CRYING_OBSIDIAN), "stairs pad is on the island");
        check(sub != null && sub.district, "the submarine is a district room");
        if (sub != null) {
            BlockPos lever = Wilds.pumpLever(f, sub);
            check(f.level.getBlockState(lever).is(net.minecraft.world.level.block.Blocks.LEVER), "pump lever on the submarine");
            check(Wilds.onLever(p(), lever) && f.drained, "pump lever drains the Sea Quarter");
            check(f.level.getBlockState(deep).isAir(), "drained pool is empty");
            check(Wilds.onLever(p(), lever) && !f.drained, "pump lever floods it again");
            check(f.level.getBlockState(deep).is(net.minecraft.world.level.block.Blocks.WATER), "pool refilled");
        }
        boolean scroll = false, belt = false;
        for (var o : Loot.shopOffers(5, f.level)) {
            if ("scroll".equals(Wilds.kindOf(o.getResult()))) scroll = true;
            if ("belt".equals(Wilds.kindOf(o.getResult()))) belt = true;
        }
        check(scroll && belt, "Quartermaster sells the water scroll and the belt");
        check(Alchemy.recipe("water_breathing") != null, "water breathing recipe");
        check(Wilds.belt().get(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS).modifiers().size() == 3, "belt has its modifiers");
        // A chum bomb lands next to a monster: it forgets its target.
        Mob shark = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(f.level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        BlockPos c = f.start.center();
        shark.snapTo(c.getX() + 3.5, c.getY(), c.getZ() + 0.5, 0, 0);
        f.tag(shark);
        f.level.addFreshEntity(shark);
        shark.setTarget(p());
        tp(c);
        p().setYRot(-90f);
        p().setXRot(60f);
        p().getInventory().setItem(0, Bombs.item(Bombs.Bomb.CHUM, 1));
        Bombs.throwBomb(p(), p().getInventory().getItem(0), Bombs.Bomb.CHUM, 5);
        step(30, () -> {
            check(shark.getTarget() == null, "chum bomb distracts monsters");
            shark.discard();
        });
    }

    /** Floor 6: raptors that bite, Hunters that hunt, the prize counter, and a raptor companion. */
    private static void huntingGrounds(Floor f) {
        check(f.theme.title.equals("The Hunting Grounds") && f.theme.boss == net.minecraft.world.entity.EntityTypes.RAVAGER, "floor 6 is the Hunting Grounds, Big Tina guards it");
        BlockPos c = f.start.center();
        // A raptor in the open next to the player bites.
        Mob raptor = net.minecraft.world.entity.EntityTypes.CHICKEN.create(f.level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        raptor.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 180, 0);
        f.tag(raptor);
        Wilds.makeRaptor(raptor, 6, 2.6);
        f.level.addFreshEntity(raptor);
        Mob bait = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(f.level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        bait.snapTo(c.getX() + 0.5, c.getY(), c.getZ() - 0.9, 0, 0);
        bait.setNoAi(true);
        f.level.addFreshEntity(bait);
        float before = bait.getHealth();
        raptor.setTarget(bait);
        // The crawler waits far overhead, or the raptor turns on them instead (and can't bite in the safe room).
        tp(c.above(200));
        boolean shop = false, prize = false;
        for (var o : Loot.shopOffers(6, f.level)) {
            if ("takeback".equals(Wilds.kindOf(o.getResult()))) shop = true;
            if (o.getCostA().is(net.minecraft.world.item.Items.RABBIT_FOOT)) prize = true;
        }
        check(shop && prize, "floor 6 Quartermaster sells the potion and runs the prize counter");
        boolean pawn = false;
        for (var o : Loot.pawnOffers()) if (o.getCostA().is(net.minecraft.world.item.Items.RABBIT_FOOT)) pawn = true;
        check(pawn, "Pawnbroker buys Hunter's Hands");
        check(Companions.add(p(), "raptor", "Mongo") == null, "added a raptor companion");
        step(60, () -> {
            check(bait.getHealth() < before, "a raptor bites: health " + before + " -> " + bait.getHealth() + ", raptor at " + raptor.blockPosition() + " target " + raptor.getTarget());
            raptor.discard();
            bait.discard();
            tp(c);
            p().resetFallDistance();
            p().setHealth(p().getMaxHealth());
            var mongo = Companions.entityOf(id, "Mongo", server);
            check(mongo instanceof net.minecraft.world.entity.animal.chicken.Chicken ch
                    && Math.abs(ch.getAttributeValue(Attributes.SCALE) - Companions.raptorSize(6)) < 0.01, "Mongo is a raptor, sized for floor 6");
            Companions.remove(p(), "Mongo");
            // Skip the grace period: Hunters arrive and come after the crawler (out of the safe room: they don't hunt in there).
            Floor.Room out = null;
            for (Floor.Room[] row : f.rooms) for (Floor.Room r : row) if (!r.isHaven() && r != f.bossRoom && out == null) out = r;
            tp(out.center().offset(3, 0, 3));
        });
        int[] waits = {0};
        step(20, () -> {
            // Hunters only start from a room nearby that has finished loading, which takes real time, not ticks.
            int[] at = f.cellOf(p().blockPosition());
            boolean ready = false;
            for (Floor.Room[] row : f.rooms) for (Floor.Room r : row) {
                int away = Math.abs(at[0] - r.cx) + Math.abs(at[1] - r.cz);
                if (!r.isHaven() && away >= 2 && away <= 5 && f.level.isPositionEntityTicking(r.center())) ready = true;
            }
            if (!ready && waits[0]++ < 2000) throw new Retry();
            f.age = 7200 - 1;
        });
        step(3, () -> {
            check(f.huntersSpawned == 1 && f.extras.size() == 1, "a Hunter arrived after the grace period: " + f.huntersSpawned);
            UUID hid = f.extras.keySet().iterator().next();
            Mob h = f.loaded(hid);
            check(h != null && h.entityTags().contains(Wilds.HUNTER), "Hunter is on the floor");
            if (h != null) {
                h.hurtServer(f.level, f.level.damageSources().playerAttack(p()), 1.0e6f);
            }
        });
        step(3, () -> {
            check(f.extras.isEmpty(), "Hunter gone after its death");
            boolean hand = false;
            for (var e : f.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p().getBoundingBox().inflate(150)))
                if ("hand".equals(Wilds.kindOf(e.getItem()))) hand = true;
            check(hand, "Hunter dropped its hand");
            check(Store.get(id).achievements.contains(Achievement.TURNABOUT.name()), "Turnabout achievement");
        });
    }

    private static byte mapPixel(Floor f, BlockPos at) {
        var d = f.level.getMapData(f.mapId);
        int step = 1 << d.scale;
        int x = Math.floorDiv(at.getX() - d.centerX, step) + 64, z = Math.floorDiv(at.getZ() - d.centerZ, step) + 64;
        return d.colors[x + z * 128];
    }

    /** Bombs, recipes, lockers, tomes, side panel and the Pawnbroker, checked on floor 1. */
    private static void newFeatures(Floor f) {
        // Potions stack like bread; spells don't.
        {
            var inv = p().getInventory();
            ItemStack vanilla = net.minecraft.world.item.alchemy.PotionContents.createItemStack(net.minecraft.world.item.Items.POTION, net.minecraft.world.item.alchemy.Potions.HEALING);
            inv.setItem(9, vanilla.copy());
            inv.setItem(10, vanilla.copy());
            inv.setItem(11, Persona.spellItem(Persona.Spell.values()[0]));
            inv.setItem(12, Persona.spellItem(Persona.Spell.values()[0]));
            Stacking.tidy(p());
            check(inv.getItem(9).getCount() == 2 && inv.getItem(10).isEmpty() && inv.getItem(9).getMaxStackSize() == Stacking.MAX, "two potions merge into one stack of up to 16");
            check(inv.getItem(11).getCount() == 1 && inv.getItem(12).getCount() == 1 && inv.getItem(11).getMaxStackSize() == 1, "spells stay one per slot");
            check(Loot.potion(net.minecraft.world.item.alchemy.Potions.HEALING, true).getMaxStackSize() == Stacking.MAX, "shop and loot potions stack");
            for (int i = 9; i <= 12; i++) inv.setItem(i, ItemStack.EMPTY);
        }
        // Organize: merges duplicates, tops up the hotbar, sorts the backpack by kind, never keeps the button.
        {
            var inv = p().getInventory();
            java.util.List<ItemStack> saved = new java.util.ArrayList<>();
            for (int i = 0; i < 36; i++) { saved.add(inv.getItem(i).copy()); inv.setItem(i, ItemStack.EMPTY); }
            inv.setItem(0, new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 10));
            inv.setItem(20, new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 60));
            inv.setItem(12, new ItemStack(net.minecraft.world.item.Items.BREAD, 3));
            inv.setItem(30, new ItemStack(net.minecraft.world.item.Items.BREAD, 4));
            inv.setItem(35, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
            inv.setItem(15, new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 30));
            Organize.tick(server);
            var menu = p().inventoryMenu;
            boolean shown = Organize.isButton(menu.getResultSlot().getItem());
            check(shown || p().isCreative(), "Organize button sits in the empty crafting output");
            if (shown) menu.clicked(net.minecraft.world.inventory.InventoryMenu.RESULT_SLOT, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, p());
            else Organize.organize(p());
            check(inv.getItem(0).getCount() == 64, "hotbar stack topped up from the backpack");
            check(inv.getItem(9).is(net.minecraft.world.item.Items.IRON_SWORD), "weapons sort first");
            check(inv.getItem(10).is(net.minecraft.world.item.Items.BREAD) && inv.getItem(10).getCount() == 7, "duplicate bread merged");
            check(inv.getItem(11).is(net.minecraft.world.item.Items.COBBLESTONE) && inv.getItem(11).getCount() == 36 && inv.getItem(12).isEmpty(), "blocks merged after food, rest of backpack empty");
            boolean leaked = Organize.isButton(menu.getCarried());
            for (int i = 0; i < inv.getContainerSize(); i++) leaked |= Organize.isButton(inv.getItem(i));
            check(!leaked, "Organize button never ends up in the inventory");
            for (int i = 0; i < 36; i++) inv.setItem(i, saved.get(i));
        }
        // The Crawler's Map: handed out on arrival, showing only what the party has found.
        check(f.mapId != null && Minimap.has(p(), f), "Crawler's Map handed out");
        check(f.mapId != null && f.level.getMapData(f.mapId).locked, "map is locked (no real terrain painted)");
        check(mapPixel(f, f.start.center()) != 0, "start room is on the map");
        check(mapPixel(f, f.bossRoom.center().offset(3, 0, 3)) == 0, "unexplored guardian room is blank on the map");
        for (var key : Bombs.recipeKeys()) check(server.getRecipeManager().byKey(key).isPresent(), "recipe loaded: " + key.identifier());
        net.minecraft.core.BlockPos c = f.start.center();
        check(f.level.getBlockState(c.offset(0, 0, -4)).is(net.minecraft.world.level.block.Blocks.CRAFTING_TABLE), "crafting table in the start room");
        check(f.level.getBlockState(c.offset(0, 0, 4)).is(net.minecraft.world.level.block.Blocks.BARREL), "locker barrel in the start room");

        // Side panel.
        java.util.List<net.minecraft.network.chat.Component> lines = Hud.lines(p(), run(), member(), f);
        boolean mana = false;
        for (var l : lines) if (l.getString().startsWith("Mana")) mana = true;
        check(mana && lines.size() <= 15, "side panel shows mana (" + lines.size() + " lines)");

        // Bombs: a blast hurts a monster and trains the skill.
        int xpBefore = Store.get(id).explosivesXp;
        Mob dummy = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(f.level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        dummy.snapTo(c.getX() - 4.5, c.getY(), c.getZ() - 1.5, 0, 0);
        f.tag(dummy);
        dummy.setNoAi(true);
        f.level.addFreshEntity(dummy);
        float hp = dummy.getHealth();
        ItemStack bomb = Bombs.item(Bombs.Bomb.LOBBER, 2);
        p().getInventory().setItem(0, bomb);
        p().getInventory().setSelectedSlot(0);
        p().teleportTo(c.getX() - 4.5, c.getY(), c.getZ() - 4.5);
        p().setXRot(30f);
        p().setYRot(0f);
        Bombs.throwBomb(p(), p().getInventory().getItem(0), Bombs.Bomb.LOBBER, 1);
        check(p().getInventory().getItem(0).getCount() == 1, "throwing uses up a bomb");
        step(30, () -> {
            check(dummy.isRemoved() || dummy.getHealth() < hp, "lobber bomb hurt the monster: " + dummy.getHealth() + "/" + hp);
            check(Store.get(id).explosivesXp > xpBefore, "explosives skill trained");
            dummy.discard();
            p().getInventory().setItem(0, ItemStack.EMPTY);
            p().teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);

            // Locker and bedroll.
            Store.PlayerData d = Store.get(id);
            ItemStack deed = Locker.deed(1);
            check(Locker.use(p(), deed) && d.lockerSize == 9, "locker deed gives 9 slots");
            Locker.containerFor(id).setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
            Store.save();
            Locker.forget(id);
            check(Locker.containerFor(id).getItem(0).is(net.minecraft.world.item.Items.DIAMOND_SWORD), "locker keeps items through a save");
            check(Locker.use(p(), Locker.bedroll()) && d.bedroll, "bedroll unpacked");

            // Spell tomes: learnable only if the mana fits.
            Persona.learn(p(), Persona.tome(Persona.Spell.MENDING), Persona.Spell.MENDING, true);
            check(d.learnedSpells.contains("MENDING"), "learned Mending from a tome");
            Persona.learn(p(), Persona.tome(Persona.Spell.CLOCKWORK_HOUNDS), Persona.Spell.CLOCKWORK_HOUNDS, true);
            check(!d.learnedSpells.contains("CLOCKWORK_HOUNDS"), "Clockwork Hounds refused: not enough max mana");
            member().mana = 15;
            check(Persona.cast(p(), member(), Persona.Spell.MENDING) && member().mana < 15, "casting costs mana");
            check(Loot.pawnOffers().size() > 20, "Pawnbroker buys gear");
            check(f.traders.size() == 2, "Quartermaster and Pawnbroker in the start room");

            // Bought items install themselves; a duplicate is refunded.
            int emeraldsBefore = countItem(net.minecraft.world.item.Items.EMERALD);
            p().getInventory().setItem(22, Locker.deed(2));
            p().getInventory().setItem(23, Locker.bedroll());
            Locker.autoInstall(p());
            check(d.lockerSize == 27 && p().getInventory().getItem(22).isEmpty(), "locker upgrade installed itself and left the inventory");
            check(p().getInventory().getItem(23).isEmpty() && countItem(net.minecraft.world.item.Items.EMERALD) == emeraldsBefore + 20,
                    "duplicate bedroll refunded: " + (countItem(net.minecraft.world.item.Items.EMERALD) - emeraldsBefore));

            // Blink Step never lands inside a wall or over a hole.
            look(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0f, -60f);
            Vec3 blink = Persona.blinkTarget(p(), 12);
            check(blink != null, "blink found a spot");
            if (blink != null) {
                net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.containing(blink);
                check(f.level.getBlockState(at).isAir() && f.level.getBlockState(at.above()).isAir()
                        && !f.level.getBlockState(at.below()).isAir() && Math.abs(blink.y - p().getY()) < 0.01,
                        "blink spot is open floor at the same height: " + at);
            }
            look(c.getX() + 0.5, c.getY(), c.getZ() + 6.5, 0f, 0f);
            Vec3 wall = Persona.blinkTarget(p(), 12);
            check(wall == null || f.roomAt(net.minecraft.core.BlockPos.containing(wall)) != null || !f.level.getBlockState(net.minecraft.core.BlockPos.containing(wall)).isSolid(),
                    "blink toward a wall stops before it");
            p().teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
            // Alchemy: buy the table, brew a potion from monster parts.
            check(f.level.getBlockState(c.offset(-3, 0, -4)).is(net.minecraft.world.level.block.Blocks.BREWING_STAND), "brewing stand in the start room");
            Alchemy.useKit(p(), Alchemy.kit());
            check(d.alchemy, "alchemy table unlocked");
            p().getInventory().setItem(20, new ItemStack(net.minecraft.world.item.Items.ROTTEN_FLESH, 3));
            p().getInventory().setItem(21, new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE, 1));
            Alchemy.Recipe healing = Alchemy.recipe("healing");
            check(Alchemy.canBrew(p(), healing) && Alchemy.brew(p(), healing) == null, "brewed a healing potion");
            check(!Alchemy.canBrew(p(), healing), "brewing used up the parts");
            boolean potion = false;
            for (int i = 0; i < p().getInventory().getContainerSize(); i++) if (p().getInventory().getItem(i).is(net.minecraft.world.item.Items.POTION)) potion = true;
            check(potion, "potion in inventory");
            member().mana = 0;
            Alchemy.drinkMana(p(), Alchemy.manaDraught(), member());
            check(member().mana >= 15, "mana draught refills mana");
            check(f.totalMonsters > 0 && f.totalMonsters - f.monstersKilled > 0, "monster count: " + (f.totalMonsters - f.monstersKilled) + " of " + f.totalMonsters);
            check(DungeonCrawl.version().startsWith("0."), "version: " + DungeonCrawl.version());
            tablesAndFriends(f, c, d);
        });
    }

    /** 0.7.0: safe-room tables, floor themes, the bigger shop, journal, companions and data-driven monsters. */
    private static void tablesAndFriends(Floor f, net.minecraft.core.BlockPos c, Store.PlayerData d) {
        check(f.level.getBlockState(c.offset(3, 0, -4)).is(net.minecraft.world.level.block.Blocks.FLETCHING_TABLE), "sapper's table spot in the start room");
        check(f.level.getBlockState(c.offset(-3, 0, 4)).is(net.minecraft.world.level.block.Blocks.SMITHING_TABLE), "armorer's table spot in the start room");
        check(f.level.getBlockState(c.offset(3, 0, 4)).is(net.minecraft.world.level.block.Blocks.SMOKER), "kitchen spot in the start room");
        // Buying a table installs it; buying it twice refunds.
        p().getInventory().setItem(22, Workshop.item(Workshop.Table.SAPPER));
        Locker.autoInstall(p());
        check(Workshop.level(d, Workshop.Table.SAPPER) == 1 && p().getInventory().getItem(22).isEmpty(), "sapper's table installs itself");
        int emeraldsBefore = Workshop.count(p(), net.minecraft.world.item.Items.EMERALD);
        p().getInventory().setItem(22, Workshop.item(Workshop.Table.SAPPER));
        Locker.autoInstall(p());
        check(Workshop.count(p(), net.minecraft.world.item.Items.EMERALD) == emeraldsBefore + Workshop.Table.SAPPER.price, "second sapper's table refunded");
        Workshop.install(p(), Workshop.Table.KITCHEN);
        Workshop.install(p(), Workshop.Table.ARMORER);
        // Sapper's table: a batch of bombs; locked recipes say so.
        p().getInventory().setItem(23, new ItemStack(net.minecraft.world.item.Items.GUNPOWDER, 2));
        p().getInventory().setItem(24, new ItemStack(net.minecraft.world.item.Items.IRON_NUGGET, 2));
        check(Workshop.make(p(), Workshop.recipe("lobber")) == null, "sapper's table packs lobbers");
        int lobbers = 0;
        for (int i = 0; i < p().getInventory().getContainerSize(); i++) if (Bombs.typeOf(p().getInventory().getItem(i)) == Bombs.Bomb.LOBBER) lobbers += p().getInventory().getItem(i).getCount();
        check(lobbers >= 2, "got a batch of lobbers: " + lobbers);
        check(Workshop.make(p(), Workshop.recipe("fuse_stick")) != null, "fuse sticks locked at table level 1");
        check(Workshop.bombMultiplier(d) > 1, "sapper's table boosts bombs");
        // Kitchen: a meal with a buff.
        p().getInventory().setItem(25, new ItemStack(net.minecraft.world.item.Items.BONE, 3));
        check(Workshop.make(p(), Workshop.recipe("broth")) == null, "kitchen cooks bone broth");
        ItemStack broth = ItemStack.EMPTY;
        for (int i = 0; i < p().getInventory().getContainerSize(); i++) {
            ItemStack s = p().getInventory().getItem(i);
            if (s.getHoverName().getString().equals("Bone Broth")) broth = s;
        }
        check(!broth.isEmpty() && broth.has(net.minecraft.core.component.DataComponents.CONSUMABLE) && broth.has(net.minecraft.core.component.DataComponents.FOOD), "bone broth is food with effects");
        // Armorer's table: repair and reinforce the held sword.
        ItemStack sword = new ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        sword.setDamageValue(100);
        p().getInventory().setItem(p().getInventory().getSelectedSlot(), sword);
        p().getInventory().setItem(26, Loot.coins(20));
        p().getInventory().setItem(27, new ItemStack(net.minecraft.world.item.Items.IRON_NUGGET, 10));
        check(Workshop.repair(p()) == null && p().getMainHandItem().getDamageValue() == 0, "armorer repairs the sword");
        check(Workshop.reinforce(p()) == null, "armorer reinforces the sword");
        var sharp = f.level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
        check(net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(sharp, p().getMainHandItem()) == 1, "sword has Sharpness 1");
        check(Workshop.reinforce(p()) != null, "level 1 table can't go past Sharpness 1");
        Workshop.onFloorCleared(p());
        check(Workshop.level(d, Workshop.Table.ARMORER) == 2, "tables level up when a floor is cleared");
        // Floor themes: one per floor, and the tutorial floors have the diner safe rooms.
        java.util.Set<Theme> seen = new java.util.HashSet<>();
        for (int n = 1; n <= Run.FINAL_FLOOR; n++) seen.add(Theme.forFloor(n));
        check(seen.size() == Run.FINAL_FLOOR, "every floor has its own theme: " + seen.size());
        check(f.theme.dinerSafeRooms() && (f.level.getBlockState(c.offset(-1, -1, -1)).is(net.minecraft.world.level.block.Blocks.CONCRETE.red())
                        || f.level.getBlockState(c.offset(-1, -1, -1)).is(net.minecraft.world.level.block.Blocks.CONCRETE.white())), "diner floor in the floor 1 start room");
        // Shop: armour sets.
        var offers = Loot.shopOffers(9, f.level);
        boolean chain = false, nether = false;
        for (var o : offers) {
            if (o.getResult().is(net.minecraft.world.item.Items.CHAINMAIL_CHESTPLATE)) chain = true;
            if (o.getResult().is(net.minecraft.world.item.Items.NETHERITE_HELMET)) nether = true;
        }
        check(chain && nether, "Quartermaster sells armour sets on floor 9");
        boolean table = false;
        for (var o : Loot.shopOffers(1, f.level)) if (Workshop.tableOf(o.getResult()) != null) table = true;
        check(table, "Quartermaster sells safe-room tables");
        // Journal.
        Journal.ensure(p());
        boolean journal = false;
        for (int i = 0; i < p().getInventory().getContainerSize(); i++) if (Journal.isJournal(p().getInventory().getItem(i))) journal = true;
        check(journal, "crawler's journal in inventory");
        // Companions.
        check(Companions.add(p(), "fighter", "Testy") == null, "added a fighter companion");
        check(Companions.add(p(), "cat", "Whiskers") == null, "added a cat companion");
        check(Companions.add(p(), "cat", "Third") != null, "only two companions");
        check(Companions.count(id) == 2, "both companions spawned: " + Companions.count(id));
        check(Companions.setSkin(p(), "Testy", "player:Steve") == null, "companion skin set");
        // Monsters from monsters.json.
        check(Monsters.all().size() >= 10, "monsters loaded: " + Monsters.all().size());
        Monsters.Def def = Monsters.pick(1, f.theme.name(), f.level.getRandom());
        check(def != null, "a custom monster can spawn on floor 1");
        if (def != null) {
            net.minecraft.world.entity.Mob mob = Monsters.create(def, (net.minecraft.server.level.ServerLevel) f.level);
            check(mob != null, "created " + def.name);
            if (mob != null) {
                Monsters.apply(mob, def);
                check(Monsters.defOf(mob) == def, "custom monster remembers its type");
                mob.discard();
            }
        }
        for (Store.CompanionDef cd : new java.util.ArrayList<>(d.companions)) Companions.remove(p(), cd.name);
        check(Companions.count(id) == 0, "companions removed");
        clickWindowsAndNewSpells(f, c, d);
    }

    /** 0.8.0: click-to-make table windows, Magic Missile, Arcane Shield, and trades over 64 emeralds. */
    private static void clickWindowsAndNewSpells(Floor f, net.minecraft.core.BlockPos c, Store.PlayerData d) {
        var level = (net.minecraft.server.level.ServerLevel) f.level;
        // Alchemy window: clicking the healing potion brews it, without a glass bottle.
        for (int i = 0; i < p().getInventory().getContainerSize(); i++) {
            if (p().getInventory().getItem(i).is(net.minecraft.world.item.Items.GLASS_BOTTLE)) p().getInventory().setItem(i, ItemStack.EMPTY);
        }
        p().getInventory().setItem(20, new ItemStack(net.minecraft.world.item.Items.ROTTEN_FLESH, 3));
        Alchemy.showMenu(p());
        check(p().containerMenu instanceof TableMenu.Menu, "alchemy window opens");
        int brewed = d.potionsBrewed;
        ItemStack icon = p().containerMenu.getSlot(0).getItem().copy();
        check(icon.has(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE) && Boolean.TRUE.equals(icon.get(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE)),
                "healing icon glows when you have the parts");
        p().containerMenu.clicked(0, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, p());
        check(d.potionsBrewed == brewed + 1, "clicking the icon brews the potion");
        check(p().containerMenu.getCarried().isEmpty() && !p().containerMenu.getSlot(0).getItem().isEmpty(), "icons can't be taken out of the window");
        p().containerMenu.clicked(0, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, p());
        check(d.potionsBrewed == brewed + 1, "no parts, no potion");
        p().closeContainer();
        // Armorer window lists your gear; left-click reinforces.
        ItemStack sword = new ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        p().getInventory().setItem(0, sword);
        p().getInventory().setItem(26, Loot.coins(30));
        p().getInventory().setItem(27, new ItemStack(net.minecraft.world.item.Items.IRON_NUGGET, 10));
        Workshop.showMenu(p(), Workshop.Table.ARMORER);
        check(p().containerMenu instanceof TableMenu.Menu, "armorer window opens");
        int swordButton = -1;
        for (int i = 0; i < p().containerMenu.slots.size() && swordButton < 0; i++) {
            if (p().containerMenu.getSlot(i).getItem().is(net.minecraft.world.item.Items.IRON_SWORD)) swordButton = i;
        }
        check(swordButton >= 0, "armorer window shows the sword");
        if (swordButton >= 0) p().containerMenu.clicked(swordButton, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, p());
        var sharp = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
        check(net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(sharp, p().getInventory().getItem(0)) == 1, "left-click reinforced the sword");
        p().closeContainer();
        // Magic Missile: hits the monster in front of you.
        look(c.getX() + 0.5, c.getY(), c.getZ() - 2.5, 0f, 0f);
        net.minecraft.world.entity.monster.zombie.Zombie z = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        z.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 3.5, 180f, 0f);
        z.setNoAi(true);
        floor().tag(z);
        level.addFreshEntity(z);
        check(Persona.missileTarget(p(), 24) == z, "magic missile finds the target in front");
        member().mana = 100;
        float before = z.getHealth();
        check(Persona.cast(p(), member(), Persona.Spell.MAGIC_MISSILE) && z.getHealth() < before, "magic missile hits: " + before + " -> " + z.getHealth());
        z.discard();
        // Arcane Shield: no damage while it lasts.
        member().mana = 100;
        check(Persona.cast(p(), member(), Persona.Spell.ARCANE_SHIELD) && Persona.shielded(p()), "arcane shield is up");
        boolean allowed = net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.invoker()
                .allowDamage(p(), level.damageSources().generic(), 5f);
        check(!allowed, "arcane shield blocks damage");
        // Hexbore: a point-blank blast hits the monster with several pellets and costs mana.
        look(c.getX() + 0.5, c.getY(), c.getZ() - 2.5, 0f, 0f);
        net.minecraft.world.entity.monster.zombie.Zombie z2 = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        z2.snapTo(c.getX() + 0.5, c.getY(), c.getZ(), 180f, 0f);
        z2.setNoAi(true);
        floor().tag(z2);
        level.addFreshEntity(z2);
        ItemStack gun = Arsenal.item(Arsenal.Weapon.HEXBORE);
        check(Arsenal.typeOf(gun) == Arsenal.Weapon.HEXBORE, "hexbore item is recognised");
        member().mana = 100;
        float hpBefore = z2.getHealth();
        int pellets = Arsenal.fire(p(), member(), gun, Arsenal.Weapon.HEXBORE);
        check(pellets >= 3 && z2.getHealth() < hpBefore, "hexbore blast hits with " + pellets + " pellets: " + hpBefore + " -> " + z2.getHealth());
        check(member().mana == 100 - Arsenal.Weapon.HEXBORE.manaCost, "hexbore shot costs mana");
        check(Arsenal.fire(p(), member(), gun, Arsenal.Weapon.HEXBORE) == -1, "hexbore has to recharge between shots");
        check(Arsenal.pelletDamage(10, 2) > Arsenal.pelletDamage(10, 11), "hexbore pellets hit harder up close");
        z2.discard();
        // Ripsaw Gauntlet and Endless Quiver: each hits the monster in front of you.
        for (Arsenal.Weapon w : new Arsenal.Weapon[]{Arsenal.Weapon.RIPSAW, Arsenal.Weapon.QUIVER}) {
            net.minecraft.world.entity.monster.zombie.Zombie z3 = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            z3.snapTo(p().getX(), p().getY(), p().getZ() + 2.5, 180f, 0f);
            z3.setNoAi(true);
            floor().tag(z3);
            level.addFreshEntity(z3);
            member().mana = 100;
            float hp0 = z3.getHealth();
            int n = Arsenal.fire(p(), member(), Arsenal.item(w), w);
            check(n >= 1 && z3.getHealth() < hp0, w.title + " hits the monster in front: " + hp0 + " -> " + z3.getHealth());
            z3.discard();
        }
        // Bulwark Dome: up round the caster, pushes monsters out, stops their arrows.
        member().mana = 100;
        check(Persona.cast(p(), member(), Persona.Spell.BULWARK_DOME) && Persona.insideDome(level, p().position()), "bulwark dome is up round the caster");
        net.minecraft.world.entity.projectile.arrow.Arrow stray = new net.minecraft.world.entity.projectile.arrow.Arrow(level, p().getX() + 1, p().getY() + 1, p().getZ(), new ItemStack(net.minecraft.world.item.Items.ARROW), null);
        level.addFreshEntity(stray);
        Persona.tick(server);
        check(!stray.isAlive(), "bulwark dome stops a monster's arrow");
        // Magma Walk: monsters that come close catch fire.
        member().mana = 100;
        net.minecraft.world.entity.monster.zombie.Zombie z4 = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        z4.snapTo(p().getX() + 1, p().getY(), p().getZ(), 0f, 0f);
        z4.setNoAi(true);
        floor().tag(z4);
        level.addFreshEntity(z4);
        check(Persona.cast(p(), member(), Persona.Spell.MAGMA_WALK) && Persona.magmaWalking(p()), "magma walk is on");
        for (int i = 0; i < 5; i++) Persona.tick(server);
        check(z4.isOnFire() || z4.getRemainingFireTicks() > 0, "magma walk sets a close monster on fire");
        z4.discard();
        Persona.clearDomes();
        // Trades over 64 emeralds use both cost slots, and the new tomes are for sale.
        boolean slotsOk = true, missile = false, shield = false;
        for (var o : Loot.shopOffers(Run.FINAL_FLOOR, level)) {
            if (o.getCostA().getCount() > 64 || o.getCostB().getCount() > 64) slotsOk = false;
            Persona.Spell t = Persona.tomeOf(o.getResult());
            if (t == Persona.Spell.MAGIC_MISSILE) missile = true;
            if (t == Persona.Spell.ARCANE_SHIELD) shield = true;
        }
        check(slotsOk, "no trade asks for more than 64 emeralds in one slot");
        check(missile && shield, "magic missile and arcane shield tomes for sale");
    }

    private static BlockPos savedOrigin;
    private static String savedLayout;
    private static int[] savedDone;
    private static net.minecraft.world.entity.Entity strayMob;

    private static void wipeTest() {
        // Solo run: pause it, save it, load it back, resume it, then get wiped out by a collapse.
        step(5, () -> cmd("crawl solo"));
        step(5, () -> {
            check(run() != null && run().solo, "solo run started");
            check(run().members.get(id).lives == Run.SOLO_LIVES, "solo crawler has " + Run.SOLO_LIVES + " lives");
            run().skipFloor(p());
        });
        step(5, () -> {
            check(run().deepest == 2, "skipped to floor 2");
            // Leave some progress behind: a cleared room, time used up, and a stray monster from "before".
            Floor f2 = floor();
            Floor.Room done = null;
            for (Floor.Room[] row : f2.rooms) for (Floor.Room r : row) if (done == null && r.type == Floor.RoomType.MONSTER) done = r;
            done.cleared = true;
            done.activated = true;
            f2.ticksLeft = f2.totalTicks - 20 * 600;
            savedOrigin = f2.origin;
            savedLayout = f2.describe();
            savedDone = new int[]{done.cx, done.cz};
            net.minecraft.world.entity.monster.zombie.Zombie stray = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(f2.level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            BlockPos sc = f2.start.center();
            stray.snapTo(sc.getX() + 2.5, sc.getY(), sc.getZ() + 2.5, 0, 0);
            stray.addTag(Floor.MOB_TAG);
            stray.addTag(f2.genTag);
            stray.setPersistenceRequired();
            f2.level.addFreshEntity(stray);
            strayMob = stray;
            DungeonCrawl.pause(run());
            check(run() == null && DungeonCrawl.paused().size() == 1, "run paused");
            Store.save();
            DungeonCrawl.paused().clear();
            Store.load(server);
            DungeonCrawl.loadPaused();
            check(DungeonCrawl.paused().size() == 1, "paused run survives save and load");
            DungeonCrawl.onJoin(p());
        });
        step(5, () -> {
            check(run() != null && run().deepest == 2 && DungeonCrawl.paused().isEmpty(), "run resumed on floor 2");
            check(floor() != null && floor().roomAt(p().blockPosition()) == floor().start, "resumed at the floor start");
            check(floor().origin.equals(savedOrigin) && floor().describe().equals(savedLayout), "resumed the same floor, same place and layout");
            check(floor().rooms[savedDone[0]][savedDone[1]].cleared, "cleared room stays cleared");
            check(Math.abs(floor().ticksLeft - (floor().totalTicks - 20 * 600)) < 200, "timer kept: " + Floor.clock(floor().ticksLeft / 20)
                    + " of " + Floor.clock(floor().totalTicks / 20));
            check(strayMob.isRemoved(), "monster left over from before the break was cleared away");
            check(run().members.get(id).lives == Run.SOLO_LIVES, "lives kept");
            floor().ticksLeft = 30;
        });
        step(60, () -> {
            check(run() == null, "solo run ended after collapse");
            check(!p().isAlive(), "player killed by collapse");
            p().connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
        });
        step(5, () -> {
            check(p().isAlive() && !p().level().dimension().equals(DungeonCrawl.DUNGEON), "respawned outside dungeon");
            check(p().gameMode() == GameType.SURVIVAL, "gamemode restored after wipe");
            check(!Store.get(id).inDungeon, "inDungeon cleared after wipe");
            // Two solo crawlers at the same time, in separate dungeons.
            try {
                buddyId = spawnFake("Buddy");
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
            cmd("crawl solo");
        });
        step(5, () -> buddyCmd("crawl join"));
        step(3, () -> {
            check(DungeonCrawl.runOf(buddyId) == null, "a solo run cannot be joined");
            buddyCmd("crawl solo");
        });
        step(8, () -> {
            Run mine = run(), theirs = DungeonCrawl.runOf(buddyId);
            check(mine != null && theirs != null && mine != theirs && DungeonCrawl.runs().size() == 2, "two solo runs side by side");
            check(mine.index != theirs.index, "separate dungeon strips");
            check(p().level() == buddy().level() && p().blockPosition().distSqr(buddy().blockPosition()) > 500 * 500, "crawlers are far apart");
            Floor f = mine.floors.get(1);
            check(f.roomAt(buddy().blockPosition()) == null, "buddy is not on my floor");
            cmd("crawl leave");
            buddyCmd("crawl leave");
        });
        step(30, () -> {
            check(DungeonCrawl.runs().isEmpty(), "both solo runs ended when their crawlers left");
            check(!p().level().dimension().equals(DungeonCrawl.DUNGEON) && p().gameMode() == GameType.SURVIVAL, "leave returns player");
            check(!buddy().level().dimension().equals(DungeonCrawl.DUNGEON) && buddy().gameMode() == GameType.SURVIVAL, "leave returns buddy");
            // A party picks up everyone who is free.
            cmd("crawl party");
        });
        step(8, () -> {
            Run r = run();
            check(r != null && !r.solo && r.members.size() == 2 && r == DungeonCrawl.runOf(buddyId), "party run has both players");
            check(r.members.get(buddyId).lives == Run.PARTY_LIVES, "party lives");
            buddyCmd("crawl leave");
        });
        step(5, () -> {
            check(run() != null && run().members.size() == 1, "party carries on after one leaves");
            buddyCmd("crawl join Tester");
        });
        step(8, () -> {
            check(run() != null && run().isMember(buddyId), "buddy rejoined the party by leader name");
            buddyCmd("crawl stop");
        });
        step(3, () -> {
            check(run() != null, "a non-leader cannot stop the party");
            cmd("crawl stop");
        });
        step(5, () -> {
            check(DungeonCrawl.runs().isEmpty(), "leader stopped the party");
            check(!buddy().level().dimension().equals(DungeonCrawl.DUNGEON), "buddy sent home by stop");
            log(failures == 0 ? "RESULT PASS" : "RESULT FAIL (" + failures + ")");
            server.halt(false);
        });
    }

    private static final class Retry extends RuntimeException {
        Retry() {
            super(null, null, false, false);
        }
    }

    static void tick(MinecraftServer s) {
        if (steps.isEmpty()) return;
        // A real client confirms every teleport; the fake one has to do it by hand.
        try {
            for (UUID fakeId : fakes) {
                ServerPlayer fake = server.getPlayerList().getPlayer(fakeId);
                if (fake == null) continue;
                Field pos = fake.connection.getClass().getDeclaredField("awaitingPositionFromClient");
                Field tid = fake.connection.getClass().getDeclaredField("awaitingTeleport");
                pos.setAccessible(true);
                tid.setAccessible(true);
                Vec3 v = (Vec3) pos.get(fake.connection);
                if (v != null) {
                    fake.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(tid.getInt(fake.connection), v.x, v.y, v.z, 0f, 0f));
                }
                // A real client also reports its position every tick, which is what moves chunk loading along.
                if (fake.isAlive()) fake.level().getChunkSource().move(fake);
            }
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
        if (wait > 0) {
            wait--;
            return;
        }
        Runnable r = steps.poll();
        try {
            r.run();
        } catch (Retry again) {
            steps.addFirst(r);
        } catch (Throwable t) {
            failures++;
            log("FAIL exception " + t);
            t.printStackTrace();
            steps.clear();
            log("RESULT FAIL (exception)");
            s.halt(false);
        }
    }
}
