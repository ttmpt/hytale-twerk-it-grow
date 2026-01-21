package net.ttmpt;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;

public class TwerkItGrowConfig {
    public static final BuilderCodec<TwerkItGrowConfig> CODEC = BuilderCodec.builder(TwerkItGrowConfig.class, TwerkItGrowConfig::new)
        .append(new KeyedCodec<Integer>("GrowRadius", Codec.INTEGER),
            (config, integer, extraInfo) -> config.growRadius = integer,
            (config, extraInfo) -> config.growRadius).add()
        .append(new KeyedCodec<Double>("GrowChance", Codec.DOUBLE),
            (config, double_, extraInfo) -> config.growChance = double_,
            (config, extraInfo) -> config.growChance).add()
        .build();

    private int growRadius = 3;
    private double growChance = 0.01;

    public TwerkItGrowConfig() {}

    int getGrowRadius() {
        return growRadius;
    }

    double getGrowChance() {
        return growChance;
    }
}
