package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/** One-time awards. Each one pays out a loot box and a remark from the Overseer. */
public enum Achievement {
    FIRST_STEPS("Showed Up", "You walked through a door. The bar was on the floor and you stepped over it.", Loot.Tier.BRONZE),
    FIRST_KILL("It Was Self-Defence", "You killed your first monster. It had a family. A large, angry family.", Loot.Tier.BRONZE),
    ROOM_SERVICE("Room Service", "You cleared an entire room. Housekeeping will be along never.", Loot.Tier.BRONZE),
    PUNCH_DRUNK("Punch Drunk", "You beat a monster to death with your bare hands. You own weapons. I have seen them.", Loot.Tier.SILVER),
    EXTERMINATOR("Pest Control", "Fifty kills. You are now technically an ecological disaster.", Loot.Tier.SILVER),
    CATASTROPHE("Walking Catastrophe", "Two hundred and fifty kills. The monsters have started a support group.", Loot.Tier.GOLD),
    BOSS_BASHER("Middle Management Removed", "You killed a floor guardian. A replacement has already been hired.", Loot.Tier.SILVER),
    FREQUENT_DIER("Frequent Dier", "Five deaths. Here is a consolation prize. It is mostly consolation.", Loot.Tier.BRONZE),
    GHOST_STORY("Ghost Story", "You died all the way, then came back. Most people only manage the first half.", Loot.Tier.BRONZE),
    UNBOXING("Unboxing Enthusiast", "Ten loot boxes opened. You have a problem, and I am happy to enable it.", Loot.Tier.SILVER),
    CLEAN_SWEEP("Clean Sweep", "Every room on the floor, cleared. Thorough. Slightly unsettling, but thorough.", Loot.Tier.GOLD),
    SPEED_DEMON("Places To Be", "You left the floor with more than half the timer remaining. Show-off.", Loot.Tier.SILVER),
    CLOSE_CALL("Cutting It Close", "Under a minute left on the clock. My finger was on the button.", Loot.Tier.GOLD),
    LAST_STANDING("Carrying The Team", "You took the stairs as the only one still breathing. Your friends owe you.", Loot.Tier.GOLD),
    DEEPER("Getting Somewhere", "You reached floor 3. The easy part is behind you. There was an easy part.", Loot.Tier.SILVER),
    MUCH_DEEPER("No Way But Down", "You reached floor 5. The monsters down here have started taking you personally.", Loot.Tier.GOLD),
    ABYSS("Deep End", "You reached floor 9. Halfway. I honestly did not budget for crawlers getting this far.", Loot.Tier.PLATINUM),
    THIRTEEN("Unlucky Thirteen", "Floor 13. Most crawlers never see this number. Most crawlers are dead.", Loot.Tier.PLATINUM),
    NEW_ME("New Me, Who Dis", "You picked a race and a class. Your old self has been archived and will not be missed.", Loot.Tier.SILVER),
    SECOND_THOUGHTS("Second Thoughts", "You changed your mind about who you are. Healthy. Indecisive, but healthy.", Loot.Tier.BRONZE),
    FIRST_SPELL("Abracadabra", "You cast your first spell. Please aim it at the monsters.", Loot.Tier.BRONZE),
    ALCHEMIST("Questionable Chemistry", "You brewed a potion out of monster bits. Do not ask what is floating in it.", Loot.Tier.BRONZE),
    DEMOLITIONS("Demolitions Expert", "Explosives Handling level 5. Your landlord has been notified.", Loot.Tier.SILVER),
    DISTRICT("Under New Management", "You killed a district boss. The neighbourhood is yours now. It's a terrible neighbourhood.", Loot.Tier.SILVER),
    FAMOUS("Internet Famous", "A thousand people are watching you. Wave. No, not with that hand.", Loot.Tier.GOLD),
    SPONSORED("Brought To You By", "Someone with money has decided you're worth backing. Their accountant disagrees.", Loot.Tier.GOLD),
    TURNABOUT("Turnabout", "You killed a Hunter on the Hunting Grounds. They paid for the licence; you got the hand.", Loot.Tier.SILVER),
    RECITAL("Encore", "You ended Big Tina's show with a potion instead of a sword. Kiwi says thank you. Kiwi is a bear now.", Loot.Tier.GOLD),
    BILGE_RAT("Bilge Rat", "You pulled the Akula's pump lever. Somewhere, every fish in the Sea Quarter is filing a complaint.", Loot.Tier.BRONZE),
    CHAMPION("Dungeon Champion", "You cleared the final floor. I am not crying. I do not have the hardware.", Loot.Tier.CELESTIAL);

    public final String title;
    public final String text;
    public final Loot.Tier reward;

    Achievement(String title, String text, Loot.Tier reward) {
        this.title = title;
        this.text = text;
        this.reward = reward;
    }

    /** Awards the achievement if the player does not have it yet. */
    public static void grant(ServerPlayer player, Achievement a) {
        Store.PlayerData data = Store.get(player.getUUID());
        if (!data.achievements.add(a.name())) return;
        player.sendSystemMessage(Component.literal("★ New Achievement: ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal(a.title).withStyle(ChatFormatting.YELLOW)));
        player.sendSystemMessage(Component.literal("  " + a.text).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        player.sendSystemMessage(Component.literal("  Reward: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(a.reward.label + " Loot Box").withColor(a.reward.color)));
        Loot.give(player, Loot.box(a.reward, "Achievement"));
        Fans.gain(player, 10, 0);
        Announcer.sound(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f);
    }
}
