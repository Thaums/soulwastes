package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record HostAction(boolean leave) implements CustomPacketPayload {
    static final Type<HostAction> TYPE = new Type<>(SoulWastes.id("host_action"));

    @Override public Type<HostAction> type() { return TYPE; }

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(TYPE,
                StreamCodec.composite(ByteBufCodecs.BOOL, HostAction::leave, HostAction::new));
        ServerPlayNetworking.registerGlobalReceiver(TYPE, (action, context) -> {
            var player = context.player();
            if (action.leave) Spirits.exitHost(player);
            else Spirits.ability(player);
        });
    }
}
