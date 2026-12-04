package com.projectwilderness.survival;

import com.projectwilderness.WildernessMod;
import com.projectwilderness.config.WildernessConfig;
import com.projectwilderness.registry.ModItems;
import com.projectwilderness.registry.ModSounds;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Thirst, body temperature, fatigue and bleeding.
 * <ul>
 *   <li>Thirst drains over time, faster when sprinting or overheated. Drink from water (empty hand, use key),
 *       a canteen, water bottles or juicy food. Dehydration slows you, then hurts.</li>
 *   <li>Body temperature drifts toward what the air "feels like": biome, altitude, night, rain, being wet,
 *       wind exposure, nearby fires and lava, clothing (armour) and exertion all count.</li>
 *   <li>Fatigue builds while awake and active; sleeping clears it. Exhaustion slows mining and movement.</li>
 *   <li>Heavy hits can cause bleeding that damages you until it stops or you apply a bandage.</li>
 * </ul>
 */
public final class SurvivalSystem {
    private SurvivalSystem() {
    }

    public static final AttachmentType<SurvivalData> DATA = AttachmentRegistry.<SurvivalData>builder()
            .persistent(SurvivalData.CODEC)
            .initializer(SurvivalData::new)
            .buildAndRegister(WildernessMod.id("survival"));

    public static void register() {
        PayloadTypeRegistry.playS2C().register(SurvivalPayloads.Sync.TYPE, SurvivalPayloads.Sync.CODEC);
        PayloadTypeRegistry.playC2S().register(SurvivalPayloads.Drink.TYPE, SurvivalPayloads.Drink.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SurvivalPayloads.Drink.TYPE, (payload, ctx) -> ctx.server().execute(() -> tryDrinkWater(ctx.player())));
        ServerTickEvents.END_SERVER_TICK.register(SurvivalSystem::tick);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer p && cfg().survival && cfg().injuries && amount >= 4f && source.getEntity() != null
                    && p.getRandom().nextFloat() < Math.min(0.6f, amount / 14f)) {
                SurvivalData d = data(p);
                d.bleeding = Math.max(d.bleeding, 20 * (15 + (int) (amount * 3)));
            }
            return true;
        });
    }

    private static WildernessConfig cfg() {
        return WildernessMod.CONFIG;
    }

    public static SurvivalData data(Player p) {
        return p.getAttachedOrCreate(DATA);
    }

    public static void drink(ServerPlayer p, float amount) {
        SurvivalData d = data(p);
        d.thirst = Math.min(SurvivalData.MAX_THIRST, d.thirst + amount);
        sync(p, d);
    }

    public static void stopBleeding(ServerPlayer p) {
        data(p).bleeding = 0;
        sync(p, data(p));
    }

    private static void tryDrinkWater(ServerPlayer p) {
        if (!cfg().survival || !cfg().thirst || !p.getMainHandItem().isEmpty()) {
            return;
        }
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(4.5));
        BlockHitResult hit = p.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, p));
        if (hit.getType() != HitResult.Type.BLOCK || !p.level().getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
            return;
        }
        SurvivalData d = data(p);
        if (d.thirst >= SurvivalData.MAX_THIRST - 0.1f) {
            return;
        }
        drink(p, 3.0f);
        p.level().playSound(null, p.blockPosition(), ModSounds.DRINK, SoundSource.PLAYERS, 0.7f, 0.9f + p.getRandom().nextFloat() * 0.2f);
        // untreated water: small chance of an upset stomach
        if (p.getRandom().nextFloat() < 0.08f) {
            p.addEffect(new MobEffectInstance(MobEffects.HUNGER, 200, 0));
        }
    }

    private static void tick(MinecraftServer server) {
        if (!cfg().survival) {
            return;
        }
        int t = server.getTickCount();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isCreative() || p.isSpectator() || !p.isAlive()) {
                continue;
            }
            SurvivalData d = data(p);
            tickPlayer(p, d, t);
            if (t % 10 == 0) {
                sync(p, d);
            }
        }
    }

    private static void tickPlayer(ServerPlayer p, SurvivalData d, int t) {
        ServerLevel level = p.serverLevel();
        boolean sprinting = p.isSprinting();
        boolean sleeping = p.isSleeping();

        // ---------------- thirst ----------------
        if (cfg().thirst) {
            float drain = 20f / (20f * 60f * 22f); // full -> empty in ~22 minutes at rest
            if (sprinting) {
                drain *= 2.6f;
            }
            if (p.isSwimming()) {
                drain *= 1.5f;
            }
            if (d.bodyTemp > 38f) {
                drain *= 1.8f;
            }
            if (sleeping) {
                drain *= 0.3f;
            }
            d.thirst = Math.max(0f, d.thirst - drain);
            consumedDrinks(p, d);
            if (d.thirst < 6f && t % 40 == 0) {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0, true, false, true));
                if (p.isSprinting() && d.thirst < 3f) {
                    p.setSprinting(false);
                }
            }
            if (d.thirst <= 0f && t % 80 == 0) {
                p.hurt(level.damageSources().starve(), 1.0f);
            }
        }

        // ---------------- temperature ----------------
        if (cfg().temperature && t % 5 == 0) {
            float ambient = feelsLike(p, level);
            d.ambientTemp = ambient;
            float target;
            if (ambient < 12f) {
                target = SurvivalData.NORMAL_TEMP - (12f - ambient) * 0.22f;
            } else if (ambient > 30f) {
                target = SurvivalData.NORMAL_TEMP + (ambient - 30f) * 0.18f;
            } else {
                target = SurvivalData.NORMAL_TEMP;
            }
            if (sprinting) {
                target += 0.8f;
            }
            float rate = 0.004f * 5f;
            d.bodyTemp += (target - d.bodyTemp) * rate;
            if (d.bodyTemp < 35.5f && t % 40 == 0) {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, d.bodyTemp < 34.5f ? 1 : 0, true, false, true));
                p.setTicksFrozen(Math.min(p.getTicksRequiredToFreeze() + 20, p.getTicksFrozen() + 40));
            }
            if (d.bodyTemp < 34.0f && t % 60 == 0) {
                p.hurt(level.damageSources().freeze(), 1.0f);
            }
            if (d.bodyTemp > 39.5f && t % 60 == 0) {
                p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0, true, false, true));
                if (d.bodyTemp > 40.5f) {
                    p.hurt(level.damageSources().onFire(), 1.0f);
                }
            }
        }

        // ---------------- fatigue ----------------
        if (cfg().fatigue) {
            if (sleeping) {
                d.fatigue = Math.max(0f, d.fatigue - 0.25f);
            } else {
                float gain = 100f / (20f * 60f * 75f); // ~75 minutes of normal activity to exhaustion
                if (sprinting) {
                    gain *= 3f;
                }
                if (p.swinging) {
                    gain *= 1.5f;
                }
                if (d.thirst < 4f) {
                    gain *= 1.5f;
                }
                d.fatigue = Math.min(100f, d.fatigue + gain);
            }
            if (d.fatigue > 75f && t % 40 == 0) {
                p.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 60, 0, true, false, true));
            }
            if (d.fatigue > 92f && t % 40 == 0) {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, true, false, true));
            }
        }

        // ---------------- bleeding ----------------
        if (d.bleeding > 0) {
            d.bleeding--;
            if (t % 100 == 0) {
                p.hurt(level.damageSources().generic(), 1.0f);
            }
        }
    }

    /** Detects finished water bottles and juicy foods (no mixin needed). */
    private static void consumedDrinks(ServerPlayer p, SurvivalData d) {
        if (!p.isUsingItem() || p.getUseItemRemainingTicks() != 1) {
            return;
        }
        ItemStack s = p.getUseItem();
        if (s.is(Items.POTION)) {
            PotionContents pc = s.get(DataComponents.POTION_CONTENTS);
            if (pc != null && pc.is(Potions.WATER)) {
                d.thirst = Math.min(SurvivalData.MAX_THIRST, d.thirst + 7f);
            } else {
                d.thirst = Math.min(SurvivalData.MAX_THIRST, d.thirst + 3f);
            }
        } else if (s.is(Items.MELON_SLICE) || s.is(Items.SWEET_BERRIES) || s.is(ModItems.BLUEBERRIES) || s.is(Items.APPLE)
                || s.is(Items.MUSHROOM_STEW) || s.is(Items.BEETROOT_SOUP) || s.is(Items.RABBIT_STEW) || s.is(Items.MILK_BUCKET)) {
            d.thirst = Math.min(SurvivalData.MAX_THIRST, d.thirst + 2f);
        }
    }

    /** "Feels like" air temperature in degrees Celsius at the player. */
    public static float feelsLike(ServerPlayer p, ServerLevel level) {
        BlockPos pos = p.blockPosition();
        Biome biome = level.getBiome(pos).value();
        float base = -6f + biome.getBaseTemperature() * 28f;
        // altitude lapse rate
        if (pos.getY() > 80) {
            base -= (pos.getY() - 80) * 0.06f;
        }
        long time = level.getDayTime() % 24000L;
        boolean exposed = level.getBrightness(LightLayer.SKY, pos.above()) > 10;
        float dayCurve = (float) Math.sin((time / 24000.0) * Math.PI * 2);
        base += dayCurve * 5f;
        if (level.isRaining() && exposed) {
            base -= biome.coldEnoughToSnow(pos) ? 8f : 4f;
        }
        // caves are stable and mild
        if (!exposed && pos.getY() < 50) {
            base = base * 0.4f + 12f * 0.6f;
        }
        if (p.isInWaterOrRain()) {
            base -= p.isInWater() ? 8f : 3f;
        }
        if (p.isOnFire()) {
            base += 30f;
        }
        // heat sources nearby
        float heat = 0f;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    m.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    BlockState s = level.getBlockState(m);
                    float h = 0f;
                    if (s.getBlock() instanceof CampfireBlock && s.getValue(CampfireBlock.LIT)) {
                        h = 16f;
                    } else if (s.is(Blocks.FIRE) || s.is(Blocks.LAVA) || s.is(Blocks.MAGMA_BLOCK)) {
                        h = 14f;
                    } else if (s.is(Blocks.FURNACE) || s.is(Blocks.BLAST_FURNACE) || s.is(Blocks.SMOKER)) {
                        h = s.getValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT) ? 8f : 0f;
                    } else if (s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH) || s.is(Blocks.LANTERN)) {
                        h = 2f;
                    }
                    if (h > 0f) {
                        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        heat = Math.max(heat, h / (float) (1.0 + dist * 0.5));
                    }
                }
            }
        }
        base += heat;
        // clothing: each armour piece insulates
        int armor = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!p.getItemBySlot(slot).isEmpty()) {
                armor++;
            }
        }
        if (base < 18f) {
            base = Math.min(18f, base + armor * 2.5f);
        } else if (base > 28f) {
            base += armor * 1.0f;
        }
        return base;
    }

    private static void sync(ServerPlayer p, SurvivalData d) {
        if (ServerPlayNetworking.canSend(p, SurvivalPayloads.Sync.TYPE)) {
            ServerPlayNetworking.send(p, new SurvivalPayloads.Sync(d.thirst, d.bodyTemp, d.fatigue, d.bleeding > 0, d.ambientTemp));
        }
    }
}
