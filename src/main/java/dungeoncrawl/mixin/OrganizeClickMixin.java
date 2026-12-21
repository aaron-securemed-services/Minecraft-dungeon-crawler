package dungeoncrawl.mixin;

import dungeoncrawl.Organize;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Turns a click on the Organize hopper (the crafting output slot of your own inventory) into a button press. */
@Mixin(AbstractContainerMenu.class)
abstract class OrganizeClickMixin {
    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void dungeoncrawl$organize(int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
        if ((Object) this instanceof InventoryMenu menu && player instanceof ServerPlayer sp && Organize.onClick(menu, slot, sp)) ci.cancel();
    }
}
