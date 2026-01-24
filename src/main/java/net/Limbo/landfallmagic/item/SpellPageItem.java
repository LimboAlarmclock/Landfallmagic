package net.Limbo.landfallmagic.item;

import net.Limbo.landfallmagic.datagen.ModDataComponents;
import net.Limbo.landfallmagic.entity.sorcerery.SpellProjectileEntity;
import net.Limbo.landfallmagic.landfallmagic;
import net.Limbo.landfallmagic.spell.Spell;
import net.Limbo.landfallmagic.spell.SpellForm;
import net.Limbo.landfallmagic.spell.effect.SpellEffectRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class SpellPageItem extends Item {

    public SpellPageItem(Properties pProperties) {
        super(pProperties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level pLevel, Player pPlayer, InteractionHand pUsedHand) {
        ItemStack itemStack = pPlayer.getItemInHand(pUsedHand);
        Spell spell = getSpell(itemStack);

        if (spell == null) {
            return InteractionResultHolder.fail(itemStack);
        }

        SpellEffectRegistry.SpellEffects effects = SpellEffectRegistry.getEffectsFor(spell);
        if (effects != null) {
            pPlayer.startUsingItem(pUsedHand);
            return InteractionResultHolder.consume(itemStack);
        }

        return InteractionResultHolder.fail(itemStack);
    }

    @Override
    public void releaseUsing(ItemStack pStack, Level pLevel, LivingEntity pLivingEntity, int pTimeCharged) {
        if (pLivingEntity instanceof Player pPlayer) {
            Spell spell = getSpell(pStack);
            if (spell == null) return;

            SpellEffectRegistry.SpellEffects effects = SpellEffectRegistry.getEffectsFor(spell);
            if (effects == null) return;

            int castTime = effects.castingTime();
            if ((getUseDuration(pStack, pLivingEntity) - pTimeCharged) >= castTime) {
                if (!pLevel.isClientSide) {
                    if (spell.form() == SpellForm.PROJECTILE) {
                        castProjectile(pLevel, pPlayer, pStack, spell, effects);
                    } else if (spell.form() == SpellForm.SELF) {
                        castSelf(pLevel, pPlayer, pStack, spell, effects);
                    } else if (spell.form() == SpellForm.ZONE) {
                        castZone(pLevel, pPlayer, pStack, spell, effects);
                    } else if (spell.form() == SpellForm.TOUCH) {
                        castTouch(pLevel, pPlayer, pStack, spell, effects);
                    } else {
                        landfallmagic.LOGGER.info("Spell form {} not yet implemented", spell.form());
                        pPlayer.sendSystemMessage(Component.literal("This spell form (" + spell.form() + ") has not yet been implemented!"));
                    }
                }
            }
        }
    }

    @Override
    public int getUseDuration(ItemStack pStack, LivingEntity p_344979_) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack pStack) {
        return UseAnim.BOW;
    }

    private void castProjectile(Level level, Player player, ItemStack stack, Spell spell, SpellEffectRegistry.SpellEffects effects) {
        try {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), effects.castSound(), SoundSource.PLAYERS, 0.7F, 1.2F);

            SpellProjectileEntity projectile = new SpellProjectileEntity(level, player, spell);
            projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.5F, 1.0F);
            level.addFreshEntity(projectile);

            player.getCooldowns().addCooldown(this, effects.cooldown());
        } catch (Exception e) {
            landfallmagic.LOGGER.error("Error casting projectile spell: ", e);
        }
    }

    private void castSelf(Level level, Player player, ItemStack stack, Spell spell, SpellEffectRegistry.SpellEffects effects) {
        try {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), effects.castSound(), SoundSource.PLAYERS, 0.7F, 1.2F);

            Consumer<LivingEntity> selfCastEffect = SpellEffectRegistry.getSelfCastEffectsFor(spell);
            if(selfCastEffect != null) {
                selfCastEffect.accept(player);
            }

            player.getCooldowns().addCooldown(this, effects.cooldown());
        } catch (Exception e) {
            landfallmagic.LOGGER.error("Error casting self spell: ", e);
        }
    }

    private void castZone(Level level, Player player, ItemStack stack, Spell spell, SpellEffectRegistry.SpellEffects effects) {
        try {
            HitResult hitResult = player.pick(20, 0, false);
            if (hitResult.getType() == HitResult.Type.BLOCK) {
                BlockPos targetPos = ((BlockHitResult) hitResult).getBlockPos();
                level.playSound(null, player.getX(), player.getY(), player.getZ(), effects.castSound(), SoundSource.PLAYERS, 0.7F, 1.2F);

                BiConsumer<Level, BlockPos> zoneCastEffect = SpellEffectRegistry.getZoneCastEffectsFor(spell);
                if (zoneCastEffect != null) {
                    zoneCastEffect.accept(level, targetPos);
                }

                player.getCooldowns().addCooldown(this, effects.cooldown());
            }
        } catch (Exception e) {
            landfallmagic.LOGGER.error("Error casting zone spell: ", e);
        }
    }

    private void castTouch(Level level, Player player, ItemStack stack, Spell spell, SpellEffectRegistry.SpellEffects effects) {
        try {
            HitResult hitResult = player.pick(5, 0, false); // 5 block reach
            if (hitResult.getType() == HitResult.Type.ENTITY) {
                EntityHitResult entityHitResult = (EntityHitResult) hitResult;
                if (entityHitResult.getEntity() instanceof LivingEntity target) {
                    level.playSound(null, player.getX(), player.getY(), player.getZ(), effects.castSound(), SoundSource.PLAYERS, 0.7F, 1.2F);

                    BiConsumer<LivingEntity, LivingEntity> touchCastEffect = SpellEffectRegistry.getTouchCastEffectsFor(spell);
                    if (touchCastEffect != null) {
                        touchCastEffect.accept(player, target);
                    }

                    player.getCooldowns().addCooldown(this, effects.cooldown());
                }
            }
        } catch (Exception e) {
            landfallmagic.LOGGER.error("Error casting touch spell: ", e);
        }
    }


    public static void setSpell(ItemStack stack, Spell spell) {
        if (spell == null || stack == null || stack.isEmpty()) {
            return;
        }
        stack.set(ModDataComponents.SPELL.get(), spell);
    }

    public static Spell getSpell(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        return stack.get(ModDataComponents.SPELL.get());
    }

    @Override
    public Component getName(ItemStack pStack) {
        Spell spell = getSpell(pStack);
        if (spell != null) {
            return Component.translatable("item.landfallmagic.spell_page.named", spell.getDisplayName());
        }
        return super.getName(pStack);
    }
}