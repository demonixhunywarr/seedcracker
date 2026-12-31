package com.azarloo.seedcracker.mixin;

import com.azarloo.seedcracker.AzarlooSeedCracker;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reads the hashed world seed that the server sends when you join or change dimension. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "handleLogin", at = @At("TAIL"))
    private void azarloo$onLogin(ClientboundLoginPacket packet, CallbackInfo info) {
        AzarlooSeedCracker.controller().onWorldJoined(packet.commonPlayerSpawnInfo().seed());
    }

    @Inject(method = "handleRespawn", at = @At("TAIL"))
    private void azarloo$onRespawn(ClientboundRespawnPacket packet, CallbackInfo info) {
        AzarlooSeedCracker.controller().onWorldJoined(packet.commonPlayerSpawnInfo().seed());
    }
}
