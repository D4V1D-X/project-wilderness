package com.projectwilderness.survival;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Per-player survival state, saved with the player. */
public class SurvivalData {
    public static final float MAX_THIRST = 20f;
    public static final float NORMAL_TEMP = 37.0f;

    public static final Codec<SurvivalData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.fieldOf("thirst").forGetter(d -> d.thirst),
            Codec.FLOAT.fieldOf("bodyTemp").forGetter(d -> d.bodyTemp),
            Codec.FLOAT.fieldOf("fatigue").forGetter(d -> d.fatigue),
            Codec.INT.fieldOf("bleeding").forGetter(d -> d.bleeding)
    ).apply(i, SurvivalData::new));

    public float thirst = MAX_THIRST;
    public float bodyTemp = NORMAL_TEMP;
    /** 0 = rested, 100 = exhausted */
    public float fatigue = 0f;
    /** remaining bleeding ticks */
    public int bleeding = 0;
    /** last computed "feels like" air temperature, for the HUD (not saved) */
    public transient float ambientTemp = 20f;

    public SurvivalData() {
    }

    public SurvivalData(float thirst, float bodyTemp, float fatigue, int bleeding) {
        this.thirst = thirst;
        this.bodyTemp = bodyTemp;
        this.fatigue = fatigue;
        this.bleeding = bleeding;
    }
}
