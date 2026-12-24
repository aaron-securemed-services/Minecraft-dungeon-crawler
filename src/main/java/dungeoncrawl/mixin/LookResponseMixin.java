package dungeoncrawl.mixin;

import com.mojang.authlib.GameProfile;
import dungeoncrawl.Look;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link Look} whether a player took the resource pack, so they hear sounds they have. */
@Mixin(ServerCommonPacketListenerImpl.class)
abstract class LookResponseMixin {
    @Shadow
    protected abstract GameProfile playerProfile();

    // At the end: by then the game has moved the packet to the server thread.
    @Inject(method = "handleResourcePackResponse", at = @At("RETURN"))
    private void dungeoncrawl$response(ServerboundResourcePackPacket packet, CallbackInfo ci) {
        Look.onResponse(playerProfile().id(), packet);
    }
}
