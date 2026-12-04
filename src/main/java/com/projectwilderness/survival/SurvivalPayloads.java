package com.projectwilderness.survival;

import com.projectwilderness.WildernessMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class SurvivalPayloads {
    private SurvivalPayloads() {
    }

    /** Server -> client: current survival values for the HUD and screen effects. */
    public record Sync(float thirst, float bodyTemp, float fatigue, boolean bleeding, float ambient) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(WildernessMod.id("survival_sync"));
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.FLOAT, Sync::thirst,
                ByteBufCodecs.FLOAT, Sync::bodyTemp,
                ByteBufCodecs.FLOAT, Sync::fatigue,
                ByteBufCodecs.BOOL, Sync::bleeding,
                ByteBufCodecs.FLOAT, Sync::ambient,
                Sync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client -> server: the player wants to drink from the water they are looking at. */
    public record Drink() implements CustomPacketPayload {
        public static final Type<Drink> TYPE = new Type<>(WildernessMod.id("drink"));
        public static final StreamCodec<ByteBuf, Drink> CODEC = StreamCodec.unit(new Drink());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
