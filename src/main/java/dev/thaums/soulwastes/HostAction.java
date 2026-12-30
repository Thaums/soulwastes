package dev.thaums.soulwastes;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public enum HostAction implements CustomPacketPayload {
    ABILITY, LEAVE, RIP;

    private static final Type<HostAction> TYPE = new Type<>(SoulWastes.id("host_action"));

    @Override public Type<HostAction> type() { return TYPE; }

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(TYPE,
                ByteBufCodecs.idMapper(i -> values()[i], HostAction::ordinal));
        ServerPlayNetworking.registerGlobalReceiver(TYPE, (action, context) -> {
            var player = context.player();
            switch (action) {
                case LEAVE -> Spirits.exitHost(player);
                case ABILITY -> Spirits.ability(player);
                case RIP -> ClawCombat.begin(player);
            }
        });
    }
}
