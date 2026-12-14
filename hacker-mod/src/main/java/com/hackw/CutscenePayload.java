package com.hackw;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** server -> client: cutscene on/off (client hides the HUD and the hand). */
public record CutscenePayload(boolean on) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<CutscenePayload> TYPE = new CustomPacketPayload.Type<>(HackerWorld.id("cutscene"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CutscenePayload> CODEC =
        StreamCodec.of((buf, v) -> buf.writeBoolean(v.on()), buf -> new CutscenePayload(buf.readBoolean()));

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
}
