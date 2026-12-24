package dungeoncrawl;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The custom look: our own 3D models, textures and sounds, offered to players as a resource pack when they
 * join. It is optional. The pack only changes items that carry our tags, so anyone who declines sees the
 * ordinary item each one is based on, and hears the ordinary sounds.
 * The files are made by tools/make_look.py.
 */
public final class Look {
    private Look() {}

    static final Holder<SoundEvent> HEXBORE = event("weapon.hexbore_fire");
    static final Holder<SoundEvent> RIPSAW = event("weapon.ripsaw");
    static final Holder<SoundEvent> QUIVER = event("weapon.quiver_loose");
    static final Holder<SoundEvent> BOX = event("box.open");
    static final Holder<SoundEvent> BOX_RARE = event("box.open_rare");

    /** Not registered, only named: a registered sound would keep players without the mod from joining. */
    private static Holder<SoundEvent> event(String name) {
        return Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(DungeonCrawl.MOD_ID, name)));
    }

    /** One of the game's own sounds, for players without the look. */
    record Plain(SoundEvent sound, float volume, float pitch) {}

    private static final Set<UUID> loaded = new HashSet<>();
    private static final String url;
    private static final String sha1;
    private static final UUID packId;

    static {
        String u = null, s = "";
        try (InputStream in = Look.class.getResourceAsStream("/dungeoncrawl/look.json")) {
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            u = o.get("url").getAsString();
            s = o.get("sha1").getAsString();
        } catch (Exception e) {
            DungeonCrawl.LOG.error("Could not read look.json; the custom look won't be offered", e);
        }
        // For testing a pack that isn't online yet, or serving it from somewhere else.
        String other = System.getenv("DUNGEONCRAWL_LOOK_URL");
        url = other != null ? other : u;
        sha1 = s;
        packId = UUID.nameUUIDFromBytes(("dungeoncrawl look " + s).getBytes(StandardCharsets.UTF_8));
    }

    /** Whoever hosts from their own game runs the mod, and the look is inside it. */
    private static boolean isHost(ServerPlayer player) {
        return player.level().getServer().isSingleplayerOwner(player.nameAndId());
    }

    static boolean has(ServerPlayer player) {
        return loaded.contains(player.getUUID()) || isHost(player);
    }

    static void offer(ServerPlayer player) {
        if (url == null || has(player)) return;
        player.connection.send(new ClientboundResourcePackPushPacket(packId, url, sha1, false, Optional.of(
                Component.literal("Dungeon Crawl has its own 3D weapons, bombs, loot boxes and sounds. It's a small download, and you can play without it."))));
    }

    static void forget(ServerPlayer player) {
        loaded.remove(player.getUUID());
    }

    /** The player's game says what became of the pack. Called on the server thread. */
    public static void onResponse(UUID player, ServerboundResourcePackPacket packet) {
        if (!packet.id().equals(packId)) return;
        if (packet.action() == ServerboundResourcePackPacket.Action.SUCCESSFULLY_LOADED) loaded.add(player);
        else if (packet.action().isTerminal()) {
            loaded.remove(player);
            DungeonCrawl.LOG.info("A player is without the custom look: {}", packet.action());
        }
    }

    /** Plays our sound to everyone near the player who has the look, and the game's own sounds to the rest. */
    static void sound(ServerPlayer from, Holder<SoundEvent> ours, float volume, float pitch, Plain... plain) {
        for (ServerPlayer p : from.level().getServer().getPlayerList().getPlayers()) {
            if (p.level() != from.level() || p.distanceToSqr(from) > 16 * 16) continue;
            if (has(p)) send(p, from, ours, volume, pitch);
            else for (Plain s : plain) send(p, from, Holder.direct(s.sound), s.volume, s.pitch);
        }
    }

    private static void send(ServerPlayer to, ServerPlayer from, Holder<SoundEvent> sound, float volume, float pitch) {
        to.connection.send(new ClientboundSoundPacket(sound, SoundSource.PLAYERS, from.getX(), from.getY(), from.getZ(), volume, pitch, from.getRandom().nextLong()));
    }
}
