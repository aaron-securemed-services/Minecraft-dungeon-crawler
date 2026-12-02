package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The audience at home. Crawlers gain followers by doing things worth watching. Follower milestones pay
 * out Fan Boxes, and from floor 4 a big enough audience attracts sponsors, who send boxes on new floors.
 */
public final class Fans {
    private Fans() {}

    static final int[] MILESTONES = {100, 250, 500, 1000, 2500, 5000, 10000, 25000, 50000, 100000};
    static final int[] SPONSOR_AT = {1000, 5000, 25000};
    static final List<String> SPONSOR_NAMES = List.of(
            "The Glorp Consortium", "Lady Vexxa of the Ninth Ring", "Brindlemouth Mining Concern",
            "The Exalted Order of Snacks", "Admiral Tooth", "Kessik the Unbothered", "Hollowmere Insurance Ltd.",
            "The Very Large Committee");

    static Loot.Tier milestoneTier(int index) {
        return index >= 8 ? Loot.Tier.LEGENDARY : index >= 6 ? Loot.Tier.PLATINUM : index >= 4 ? Loot.Tier.GOLD : index >= 2 ? Loot.Tier.SILVER : Loot.Tier.BRONZE;
    }

    public static String compact(int n) {
        if (n >= 1_000_000) return String.format("%.1fM", n / 1_000_000.0);
        if (n >= 10_000) return (n / 1000) + "k";
        if (n >= 1000) return String.format("%.1fk", n / 1000.0);
        return Integer.toString(n);
    }

    /** Adds followers. Charisma makes every gain bigger. */
    public static void gain(ServerPlayer player, int base, int floor) {
        if (base <= 0) return;
        Store.PlayerData d = Store.get(player.getUUID());
        int amount = (int) Math.round(base * (1 + 0.05 * (Stats.value(d, Stats.Stat.CHA) - Stats.BASE)));
        d.followers += amount;
        while (d.fanMilestones < MILESTONES.length && d.followers >= MILESTONES[d.fanMilestones]) {
            Loot.Tier tier = milestoneTier(d.fanMilestones);
            int reached = MILESTONES[d.fanMilestones];
            d.fanMilestones++;
            Loot.give(player, Loot.box(tier, "Fan"));
            player.sendSystemMessage(Component.literal("★ " + compact(reached) + " followers! ").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)
                    .append(Component.literal("Your fans chipped in for a " + tier.label + " Fan Box.").withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE))));
            Announcer.sound(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.5f);
            if (reached >= 1000) Achievement.grant(player, Achievement.FAMOUS);
        }
        if (floor >= 4) {
            for (int threshold : SPONSOR_AT) {
                if (d.followers >= threshold && d.sponsors.size() < 3 && d.sponsors.size() == indexOf(threshold)) {
                    List<String> free = new ArrayList<>(SPONSOR_NAMES);
                    free.removeAll(d.sponsors);
                    String sponsor = free.get(ThreadLocalRandom.current().nextInt(free.size()));
                    d.sponsors.add(sponsor);
                    Announcer.say(player, "Big news: " + sponsor + " has decided to sponsor you. Sponsors send gifts when you reach a new floor. "
                            + "Nobody knows what they want in return. Don't ask.");
                    Achievement.grant(player, Achievement.SPONSORED);
                }
            }
        }
    }

    private static int indexOf(int threshold) {
        for (int i = 0; i < SPONSOR_AT.length; i++) if (SPONSOR_AT[i] == threshold) return i;
        return 0;
    }

    /** Sponsors sometimes send a box when their crawler reaches a new floor. */
    public static void sponsorGifts(ServerPlayer player, int floor) {
        Store.PlayerData d = Store.get(player.getUUID());
        for (String sponsor : d.sponsors) {
            if (ThreadLocalRandom.current().nextInt(2) == 0) continue;
            Loot.Tier tier = Loot.Tier.forFloor(floor);
            Loot.give(player, Loot.box(tier, "Sponsor"));
            player.sendSystemMessage(Component.literal("Gift from " + sponsor + ": a " + tier.label + " Sponsor Box.").withStyle(ChatFormatting.GOLD));
        }
    }
}
