package com.projectwilderness.item;

import com.projectwilderness.registry.ModSounds;
import com.projectwilderness.survival.SurvivalSystem;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Leather canteen holding 5 sips. Right-click water to refill, right-click elsewhere to drink. */
public class CanteenItem extends Item {
    public static final int SIPS = 5;

    public CanteenItem(Properties properties) {
        super(properties.stacksTo(1).durability(SIPS));
    }

    public static int sips(ItemStack stack) {
        return SIPS - stack.getDamageValue();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() == HitResult.Type.BLOCK && level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
            if (stack.getDamageValue() > 0) {
                stack.setDamageValue(0);
                level.playSound(player, player.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0f, 0.9f);
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
        }
        if (sips(stack) > 0) {
            return ItemUtils.startUsingInstantly(level, player, hand);
        }
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer sp && sips(stack) > 0) {
            SurvivalSystem.drink(sp, 6.0f);
            stack.setDamageValue(stack.getDamageValue() + 1);
            level.playSound(null, sp.blockPosition(), ModSounds.DRINK, SoundSource.PLAYERS, 0.8f, 1.0f);
        }
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 24;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x3F8FE0;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.wilderness.canteen.sips", sips(stack), SIPS).withStyle(ChatFormatting.AQUA));
    }
}
