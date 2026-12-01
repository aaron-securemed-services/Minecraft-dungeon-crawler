package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** The Overseer: the dungeon's unhelpful, overly entertained voice. */
public final class Announcer {
    private Announcer() {}

    public static final List<String> RUN_START = List.of(
            "Welcome, crawlers. The dungeon is %d floors deep. Statistically, you will see about two of them.",
            "New contestants! Wonderful. Please keep your limbs inside your body for as long as you are able.",
            "The doors are sealed, the timer is running, and nobody read the waiver. Let's begin.");
    public static final List<String> FLOOR_START = List.of(
            "Find the guardian. Kill the guardian. Take the stairs. Even you can remember three things.",
            "This floor collapses when the timer hits zero. I will not be reminding you. That was a lie; I love reminding you.",
            "New floor, new things that want to eat you. Do try to be interesting about it.",
            "The stairwell is somewhere on this floor. So is something large standing on top of it.");
    public static final List<String> ROOM_CLEARED = List.of(
            "Room cleared. The janitorial staff thanks you for the mess.",
            "Everything in that room is dead. You are improving, or they are getting worse.",
            "Adequate violence. Coins dispensed.",
            "Another room emptied. The audience politely applauds.");
    public static final List<String> DEATH = List.of(
            "%s has died. Again? No, first time this minute. My mistake.",
            "%s discovered the difference between 'low health' and 'no health'.",
            "A moment of silence for %s. Moment over.",
            "%s has been removed from the board. Temporarily. Probably.");
    public static final List<String> OUT_OF_LIVES = List.of(
            "%s is out of lives and will be haunting the rest of you until the next floor.",
            "%s is now a ghost. Ghosts cannot fight, loot, or complain. Two of those are true.");
    public static final List<String> BOSS_SPAWN = List.of(
            "You have disturbed %s. It was having a lovely day until you walked in.",
            "Floor guardian %s has noticed you. Please form an orderly queue to be flattened.",
            "Ah, you found %s. The stairwell is right behind it. Good luck with that.");
    public static final List<String> BOSS_DEAD = List.of(
            "%s is dead. The stairwell is open. Try not to trip on the way down.",
            "%s has been defeated, to the surprise of everyone watching. Stairs are unlocked.");
    public static final List<String> COLLAPSE = List.of(
            "Time's up. This floor is now a ceiling. Goodbye to everyone still standing on it.",
            "The floor has collapsed. I did mention the timer. Several times. With enthusiasm.");
    public static final List<String> DEFEAT = List.of(
            "The whole party is dead. Run over. I'd say you'll do better next time, but I have seen the footage.",
            "Everyone is dead. That concludes today's crawl. Please collect your dignity on the way out.");
    public static final List<String> SOLO_DEFEAT = List.of(
            "Out of lives, and nobody down here to carry you. Run over. It was brave. Not smart, but brave.",
            "That was your last life. Solo crawlers do not get ghosts; they get a short obituary. This was it.");
    public static final List<String> VICTORY = List.of(
            "You... actually finished. All %d floors. I had a speech prepared for this and I have lost it. Congratulations, crawlers.");
    public static final List<String> REVIVED = List.of(
            "New floor, fresh bodies. The ghosts have been reissued one life each. Don't spend it all in one room.");
    public static final List<String> LEVEL_UP = List.of(
            "%s reached crawler level %d. You are now slightly harder to kill. Slightly.",
            "%s is now level %d. The monsters have been notified and do not care.");

    public static String pick(List<String> lines) {
        return lines.get(ThreadLocalRandom.current().nextInt(lines.size()));
    }

    public static MutableComponent line(String text) {
        return Component.literal("[OVERSEER] ").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)
                .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    public static void say(Collection<ServerPlayer> players, String text) {
        Component c = line(text);
        for (ServerPlayer p : players) p.sendSystemMessage(c);
    }

    public static void say(ServerPlayer player, String text) {
        player.sendSystemMessage(line(text));
    }

    /** A plain informational line, without the Overseer's voice. */
    public static void info(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal("» " + text).withStyle(ChatFormatting.GRAY));
    }

    public static void title(ServerPlayer player, Component title, Component subtitle) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
    }

    public static void sound(ServerPlayer player, SoundEvent sound, float pitch) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 0.8f, pitch);
    }
}
