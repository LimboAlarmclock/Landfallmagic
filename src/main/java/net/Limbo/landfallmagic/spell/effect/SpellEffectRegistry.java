// limboalarmclock/landfallmagic/LandfallMagic-55ca6e4061a02348b10815189a22f8d987a24ec1/src/main/java/net/Limbo/landfallmagic/spell/effect/SpellEffectRegistry.java
package net.Limbo.landfallmagic.spell.effect;

import net.Limbo.landfallmagic.ModEntities;
import net.Limbo.landfallmagic.entity.spellentity.BindingTendrilsEntity;
import net.Limbo.landfallmagic.spell.Spell;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class SpellEffectRegistry {

    // A record to hold all the effects for a single spell
    public record SpellEffects(
            SoundEvent castSound,
            ParticleOptions particle,
            Consumer<EntityHitResult> onHit,
            BiConsumer<Level, BlockHitResult> onBlockHit,
            Consumer<LivingEntity> onSelfCast, // New consumer for self-cast spells
            BiConsumer<Level, BlockPos> onZoneCast,
            BiConsumer<LivingEntity, LivingEntity> onTouch,
            int cooldown,
            int castingTime
    ) {
        // Overloaded constructor for non-self-cast spells
        public SpellEffects(SoundEvent castSound, ParticleOptions particle, Consumer<EntityHitResult> onHit, BiConsumer<Level, BlockHitResult> onBlockHit, int cooldown, int castingTime) {
            this(castSound, particle, onHit, onBlockHit, null, null,null, cooldown, castingTime);
        }
    }

    private static final Map<String, SpellEffects> spellEffectMap = new HashMap<>();
    private static final Random random = new Random();

    public static void registerSpellEffects() {
        // Register Ignition Bolt - now only fire damage, no explosion
        spellEffectMap.put("Ignition Bolt", new SpellEffects(
                SoundEvents.GHAST_SHOOT,
                ParticleTypes.FLAME,
                (hitResult) -> {
                    Level level = hitResult.getEntity().level();
                    if (!level.isClientSide) {
                        hitResult.getEntity().setRemainingFireTicks(100); // 5 seconds
                        hitResult.getEntity().hurt(level.damageSources().onFire(), 6.0F);
                    }
                },
                (level, blockHitResult) -> {
                    if (!level.isClientSide) {
                        BlockPos hitPos = blockHitResult.getBlockPos();
                        BlockPos firePos = hitPos.relative(blockHitResult.getDirection());

                        // Set fire to the block face that was hit
                        if (level.isEmptyBlock(firePos)) {
                            level.setBlockAndUpdate(firePos, Blocks.FIRE.defaultBlockState());
                        }

                        // Spawn flame particles
                        if (level instanceof ServerLevel serverLevel) {
                            serverLevel.sendParticles(ParticleTypes.FLAME,
                                    hitPos.getX() + 0.5, hitPos.getY() + 0.5, hitPos.getZ() + 0.5,
                                    10, 0.5, 0.5, 0.5, 0.1);
                        }
                    }
                },
                20,
                0
        ));

        // Register Rock Throw - now pushes entity back
        spellEffectMap.put("Rock Throw", new SpellEffects(
                SoundEvents.STONE_BREAK,
                ParticleTypes.ASH,
                (hitResult) -> {
                    Level level = hitResult.getEntity().level();
                    if (!level.isClientSide) {
                        hitResult.getEntity().hurt(level.damageSources().magic(), 6.0F);
                        if (hitResult.getEntity() instanceof LivingEntity livingEntity) {
                            livingEntity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
                            // Push entity back (assuming hit from front, push backwards)
                            livingEntity.push(-livingEntity.getLookAngle().x * 2.0, 0.2, -livingEntity.getLookAngle().z * 2.0);
                        }
                    }
                },
                (level, blockHitResult) -> {
                    if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                        BlockPos hitPos = blockHitResult.getBlockPos();

                        // Spawn ash particles and stone break sound
                        serverLevel.sendParticles(ParticleTypes.ASH,
                                hitPos.getX() + 0.5, hitPos.getY() + 0.5, hitPos.getZ() + 0.5,
                                15, 0.5, 0.5, 0.5, 0.1);

                        // Small chance to break weak blocks like glass
                        BlockState blockState = level.getBlockState(hitPos);
                        if (blockState.is(Blocks.GLASS) || blockState.is(Blocks.GLASS_PANE) ||
                                blockState.is(Blocks.WHITE_STAINED_GLASS) || blockState.is(Blocks.TORCH)) {
                            level.destroyBlock(hitPos, true);
                        }
                    }
                },
                25,
                5
        ));

        // Register Water Jet - now causes 2 hearts of freezing damage
        spellEffectMap.put("Water Jet", new SpellEffects(
                SoundEvents.PLAYER_SWIM,
                ParticleTypes.DRIPPING_WATER,
                (hitResult) -> {
                    Level level = hitResult.getEntity().level();
                    if (!level.isClientSide) {
                        hitResult.getEntity().hurt(level.damageSources().freeze(), 4.0F); // 2 hearts = 4.0F damage
                        if (hitResult.getEntity() instanceof LivingEntity livingEntity) {
                            livingEntity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2)); // Increased slowness for freezing effect
                        }
                    }
                },
                (level, blockHitResult) -> {
                    if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                        BlockPos hitPos = blockHitResult.getBlockPos();
                        BlockPos waterPos = hitPos.relative(blockHitResult.getDirection());

                        // Spawn water particles
                        serverLevel.sendParticles(ParticleTypes.DRIPPING_WATER,
                                hitPos.getX() + 0.5, hitPos.getY() + 0.5, hitPos.getZ() + 0.5,
                                20, 0.5, 0.5, 0.5, 0.1);

                        // Extinguish fire blocks
                        if (level.getBlockState(hitPos).is(Blocks.FIRE)) {
                            level.removeBlock(hitPos, false);
                        }
                        if (level.getBlockState(waterPos).is(Blocks.FIRE)) {
                            level.removeBlock(waterPos, false);
                        }

                        // Turn lava into obsidian/cobblestone
                        if (level.getBlockState(hitPos).is(Blocks.LAVA)) {
                            level.setBlockAndUpdate(hitPos, Blocks.OBSIDIAN.defaultBlockState());
                        }
                    }
                },
                15,
                0
        ));

        // Register Gust Bolt - now throws entity 4 blocks in the air
        spellEffectMap.put("Gust Bolt", new SpellEffects(
                SoundEvents.ENDER_DRAGON_FLAP,
                ParticleTypes.CLOUD,
                (hitResult) -> {
                    Level level = hitResult.getEntity().level();
                    if (!level.isClientSide) {
                        hitResult.getEntity().push(0, 4.0, 0); // Launch 4 blocks up
                    }
                },
                (level, blockHitResult) -> {
                    if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                        BlockPos hitPos = blockHitResult.getBlockPos();

                        // Spawn cloud particles in a wind pattern
                        serverLevel.sendParticles(ParticleTypes.CLOUD,
                                hitPos.getX() + 0.5, hitPos.getY() + 0.5, hitPos.getZ() + 0.5,
                                25, 1.0, 1.0, 1.0, 0.2);

                        // Blow away light blocks
                        BlockState blockState = level.getBlockState(hitPos);
                        if (blockState.is(Blocks.TORCH) || blockState.is(Blocks.REDSTONE_TORCH) ||
                                blockState.is(Blocks.DEAD_BUSH) || blockState.is(Blocks.TALL_GRASS) ||
                                blockState.is(Blocks.FERN) || blockState.is(Blocks.DANDELION) ||
                                blockState.is(Blocks.POPPY)) {
                            level.destroyBlock(hitPos, true);
                        }
                    }
                },
                30,
                0
        ));

        // Register Healing Ray
        spellEffectMap.put("Healing Ray", new SpellEffects(
                SoundEvents.AMETHYST_BLOCK_CHIME,
                ParticleTypes.HEART,
                (hitResult) -> {
                    if (hitResult.getEntity() instanceof LivingEntity livingEntity) {
                        livingEntity.heal(6.0f);
                    }
                },
                (level, blockHitResult) -> {
                    if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                        BlockPos hitPos = blockHitResult.getBlockPos();

                        // Spawn heart particles
                        serverLevel.sendParticles(ParticleTypes.HEART,
                                hitPos.getX() + 0.5, hitPos.getY() + 1.0, hitPos.getZ() + 0.5,
                                8, 0.5, 0.5, 0.5, 0.05);

                        // Heal crops or grow plants
                        BlockPos above = hitPos.above();
                        if (level.isEmptyBlock(above) && level.getBlockState(hitPos).is(Blocks.DIRT)) {
                            level.setBlockAndUpdate(hitPos, Blocks.GRASS_BLOCK.defaultBlockState());
                        }
                        // Grow crops faster
                        BlockState blockState = level.getBlockState(hitPos);
                        if (blockState.getBlock() instanceof net.minecraft.world.level.block.CropBlock cropBlock) {
                            if (random.nextFloat() < 0.3f) { // 30% chance to grow
                                level.setBlockAndUpdate(hitPos, cropBlock.getStateForAge(Math.min(cropBlock.getMaxAge(),
                                        cropBlock.getAge(blockState) + 1)));
                            }
                        }
                    }
                },
                40,
                10
        ));

        // Register Shadow Bolt - now causes darkness for 3 seconds instead of blindness
        spellEffectMap.put("Shadow Bolt", new SpellEffects(
                SoundEvents.WITHER_SHOOT,
                ParticleTypes.SQUID_INK,
                (hitResult) -> {
                    Level level = hitResult.getEntity().level();
                    if (!level.isClientSide) {
                        hitResult.getEntity().hurt(level.damageSources().magic(), 5.0F);
                        if (hitResult.getEntity() instanceof LivingEntity livingEntity) {
                            livingEntity.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60)); // 3 seconds (60 ticks)
                        }
                    }
                },
                (level, blockHitResult) -> {
                    if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                        BlockPos hitPos = blockHitResult.getBlockPos();

                        // Spawn dark particles
                        serverLevel.sendParticles(ParticleTypes.SQUID_INK,
                                hitPos.getX() + 0.5, hitPos.getY() + 0.5, hitPos.getZ() + 0.5,
                                20, 0.5, 0.5, 0.5, 0.1);

                        // Extinguish light sources
                        if (level.getBlockState(hitPos).is(Blocks.TORCH) ||
                                level.getBlockState(hitPos).is(Blocks.REDSTONE_TORCH) ||
                                level.getBlockState(hitPos).is(Blocks.LANTERN) ||
                                level.getBlockState(hitPos).is(Blocks.CAMPFIRE)) {
                            level.destroyBlock(hitPos, false);
                        }

                        // Extinguish fire
                        if (level.getBlockState(hitPos).is(Blocks.FIRE)) {
                            level.removeBlock(hitPos, false);
                        }
                    }
                },
                20,
                0
        ));

        spellEffectMap.put("Binding Shot", new SpellEffects(
                SoundEvents.LEASH_KNOT_PLACE,
                ParticleTypes.ENCHANTED_HIT,
                (hitResult) -> {
                    Level level = hitResult.getEntity().level();
                    if (hitResult.getEntity() instanceof LivingEntity livingEntity) {
                        if (!level.isClientSide) {
                            livingEntity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 5));

                            if (level instanceof ServerLevel serverLevel) {
                                // Create our new animation entity
                                BindingTendrilsEntity animationEntity = new BindingTendrilsEntity(ModEntities.BINDING_TENDRILS.get(), serverLevel);
                                // Set its position to the target mob's position
                                animationEntity.setPos(livingEntity.position());
                                // Spawn it into the world
                                serverLevel.addFreshEntity(animationEntity);
                            }
                        }
                    }
                },
                (level, blockHitResult) -> {
                    if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                        BlockPos hitPos = blockHitResult.getBlockPos();

                        // Spawn enchanted particles
                        serverLevel.sendParticles(ParticleTypes.ENCHANTED_HIT,
                                hitPos.getX() + 0.5, hitPos.getY() + 0.5, hitPos.getZ() + 0.5,
                                15, 0.5, 0.5, 0.5, 0.1);

                        // Create binding tendrils animation at the impact point
                        BindingTendrilsEntity animationEntity = new BindingTendrilsEntity(ModEntities.BINDING_TENDRILS.get(), serverLevel);
                        animationEntity.setPos(hitPos.getX() + 0.5, hitPos.getY() + 0.5, hitPos.getZ() + 0.5);
                        serverLevel.addFreshEntity(animationEntity);
                    }
                },
                60,
                15
        ));

        // Register Unstable Orb - NEW CHAOTIC EFFECTS
        spellEffectMap.put("Unstable Orb", new SpellEffects(
                SoundEvents.CREEPER_PRIMED,
                ParticleTypes.POOF,
                (hitResult) -> {
                    Level level = hitResult.getEntity().level();
                    if (!level.isClientSide) {
                        int choice = random.nextInt(3); // Random number: 0, 1, or 2

                        switch (choice) {
                            case 0: // Spawn 3-9 stacks of bread
                                int stacks = random.nextInt(7) + 3; // 3 to 9
                                for (int i = 0; i < stacks; i++) {
                                    ItemStack breadStack = new ItemStack(Items.BREAD, 64);
                                    ItemEntity itemEntity = new ItemEntity(level, hitResult.getLocation().x, hitResult.getLocation().y, hitResult.getLocation().z, breadStack);
                                    level.addFreshEntity(itemEntity);
                                }
                                break;

                            case 1: // Teleport the HIT entity randomly
                                Entity target = hitResult.getEntity();
                                if (target instanceof LivingEntity livingTarget) {
                                    double x = target.getX() + (random.nextDouble() - 0.5) * 128.0; // within 64 block radius
                                    double z = target.getZ() + (random.nextDouble() - 0.5) * 128.0;
                                    if (level instanceof ServerLevel serverLevel) {
                                        double y = serverLevel.getHeight(Heightmap.Types.WORLD_SURFACE, (int) x, (int) z);
                                        livingTarget.teleportTo(x, y, z);
                                    }
                                }
                                break;

                            case 2: // Summon a Warden
                                Warden warden = EntityType.WARDEN.create(level);
                                if (warden != null) {
                                    warden.setPos(hitResult.getLocation());
                                    level.addFreshEntity(warden);
                                }
                                break;
                        }
                    }
                },
                (level, blockHitResult) -> {
                    if (!level.isClientSide) {
                        int choice = random.nextInt(2); // Random number: 0 or 1 (no entity to teleport)
                        Vec3 pos = blockHitResult.getLocation();

                        switch (choice) {
                            case 0: // Spawn 3-9 stacks of bread
                                int stacks = random.nextInt(7) + 3; // 3 to 9
                                for (int i = 0; i < stacks; i++) {
                                    ItemStack breadStack = new ItemStack(Items.BREAD, 64);
                                    ItemEntity itemEntity = new ItemEntity(level, pos.x(), pos.y(), pos.z(), breadStack);
                                    level.addFreshEntity(itemEntity);
                                }
                                break;

                            case 1: // Summon a Warden
                                Warden warden = EntityType.WARDEN.create(level);
                                if (warden != null) {
                                    warden.setPos(pos);
                                    level.addFreshEntity(warden);
                                }
                                break;
                        }
                    }
                },
                50,
                10
        ));

        // Register Growth Spore
        spellEffectMap.put("Growth Spore", new SpellEffects(
                SoundEvents.CROP_PLANTED,
                ParticleTypes.COMPOSTER,
                (hitResult) -> {
                    if (hitResult.getEntity() instanceof LivingEntity livingEntity) {
                        livingEntity.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0));
                    }
                },
                (level, blockHitResult) -> {
                    if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                        BlockPos hitPos = blockHitResult.getBlockPos();

                        // Spawn composter particles
                        serverLevel.sendParticles(ParticleTypes.COMPOSTER,
                                hitPos.getX() + 0.5, hitPos.getY() + 0.5, hitPos.getZ() + 0.5,
                                20, 0.5, 0.5, 0.5, 0.1);

                        // Grow plants in a small area
                        for (int x = -1; x <= 1; x++) {
                            for (int z = -1; z <= 1; z++) {
                                BlockPos checkPos = hitPos.offset(x, 0, z);
                                BlockPos abovePos = checkPos.above();

                                // Turn dirt to grass
                                if (level.getBlockState(checkPos).is(Blocks.DIRT) && level.isEmptyBlock(abovePos)) {
                                    level.setBlockAndUpdate(checkPos, Blocks.GRASS_BLOCK.defaultBlockState());
                                }

                                // Grow crops
                                BlockState blockState = level.getBlockState(checkPos);
                                if (blockState.getBlock() instanceof net.minecraft.world.level.block.CropBlock cropBlock) {
                                    if (random.nextFloat() < 0.6f) { // 60% chance to grow
                                        level.setBlockAndUpdate(checkPos, cropBlock.getStateForAge(Math.min(cropBlock.getMaxAge(),
                                                cropBlock.getAge(blockState) + random.nextInt(3) + 1)));
                                    }
                                }

                                // Spawn mushrooms
                                if (level.getBlockState(checkPos).is(Blocks.GRASS_BLOCK) && level.isEmptyBlock(abovePos) && random.nextFloat() < 0.2f) {
                                    level.setBlockAndUpdate(abovePos, random.nextBoolean() ?
                                            Blocks.BROWN_MUSHROOM.defaultBlockState() : Blocks.RED_MUSHROOM.defaultBlockState());
                                }
                            }
                        }
                    }
                },
                35,
                5
        ));

        // Register Shatter Bolt - now gives weakness and small explosion
        spellEffectMap.put("Shatter Bolt", new SpellEffects(
                SoundEvents.GLASS_BREAK,
                ParticleTypes.CRIT,
                (hitResult) -> {
                    Level level = hitResult.getEntity().level();
                    if (!level.isClientSide) {
                        hitResult.getEntity().hurt(level.damageSources().magic(), 8.0F);
                        if (hitResult.getEntity() instanceof LivingEntity livingEntity) {
                            livingEntity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1)); // 4 seconds of weakness II
                        }
                        // Small explosion
                        level.explode(null, hitResult.getLocation().x, hitResult.getLocation().y, hitResult.getLocation().z, 1.0F, Level.ExplosionInteraction.MOB);
                    }
                },
                (level, blockHitResult) -> {
                    if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                        BlockPos hitPos = blockHitResult.getBlockPos();

                        // Spawn crit particles
                        serverLevel.sendParticles(ParticleTypes.CRIT,
                                hitPos.getX() + 0.5, hitPos.getY() + 0.5, hitPos.getZ() + 0.5,
                                15, 0.5, 0.5, 0.5, 0.2);

                        // Small explosion that's more likely to break fragile blocks
                        level.explode(null, hitPos.getX() + 0.5, hitPos.getY() + 0.5, hitPos.getZ() + 0.5, 1.0F, Level.ExplosionInteraction.MOB);

                        // Extra effect on glass and similar blocks
                        BlockState blockState = level.getBlockState(hitPos);
                        if (blockState.is(Blocks.GLASS) || blockState.is(Blocks.GLASS_PANE) ||
                                blockState.getBlock().toString().contains("glass") ||
                                blockState.is(Blocks.ICE) || blockState.is(Blocks.PACKED_ICE)) {
                            level.destroyBlock(hitPos, true);
                        }
                    }
                },
                45,
                10
        ));

        // --- SELF SPELLS ---

        spellEffectMap.put("Fire Resistance", new SpellEffects(
                SoundEvents.FIRE_EXTINGUISH,
                ParticleTypes.FLAME,
                null,
                null,
                (caster) -> {
                    if (!caster.level().isClientSide) {
                        caster.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 600, 0));
                    }
                },
                null, null, 100, 20
        ));

        spellEffectMap.put("Stone Skin", new SpellEffects(
                SoundEvents.STONE_PLACE,
                ParticleTypes.ASH,
                null,
                null,
                (caster) -> {
                    if (!caster.level().isClientSide) {
                        caster.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600, 0));
                    }
                },
                null, null, 120, 25
        ));

        spellEffectMap.put("Water Breathing", new SpellEffects(
                SoundEvents.PLAYER_SWIM,
                ParticleTypes.DRIPPING_WATER,
                null,
                null,
                (caster) -> {
                    if (!caster.level().isClientSide) {
                        caster.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 600, 0));
                    }
                },
                null, null, 80, 15
        ));

        spellEffectMap.put("Swift Step", new SpellEffects(
                SoundEvents.ENDER_DRAGON_FLAP,
                ParticleTypes.CLOUD,
                null,
                null,
                (caster) -> {
                    if (!caster.level().isClientSide) {
                        caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 0));
                        caster.addEffect(new MobEffectInstance(MobEffects.JUMP, 600, 0));
                    }
                },
                null, null, 150, 10
        ));

        spellEffectMap.put("Regeneration", new SpellEffects(
                SoundEvents.AMETHYST_BLOCK_CHIME,
                ParticleTypes.HEART,
                null,
                null,
                (caster) -> {
                    if (!caster.level().isClientSide) {
                        caster.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 300, 0));
                    }
                },
                null, null, 200, 30
        ));

        spellEffectMap.put("Cloak of Shadows", new SpellEffects(
                SoundEvents.WITHER_SHOOT,
                ParticleTypes.SQUID_INK,
                null,
                null,
                (caster) -> {
                    if (!caster.level().isClientSide) {
                        caster.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 600, 0));
                    }
                },
                null, null, 180, 20
        ));

        spellEffectMap.put("Steadfast", new SpellEffects(
                SoundEvents.ANVIL_LAND,
                ParticleTypes.ASH,
                null,
                null,
                (caster) -> {
                    if (!caster.level().isClientSide) {
                        caster.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600, 0));
                    }
                },
                null, null, 140, 20
        ));

        spellEffectMap.put("Surge", new SpellEffects(
                SoundEvents.CREEPER_PRIMED,
                ParticleTypes.POOF,
                null,
                null,
                (caster) -> {
                    if (!caster.level().isClientSide) {
                        // In 1.21, MobEffectInstances require a Holder, not a direct MobEffect.
                        // We get the holder from the registry.
                        Holder<MobEffect>[] effects = new Holder[]{
                                MobEffects.MOVEMENT_SPEED,
                                MobEffects.DAMAGE_BOOST,
                                MobEffects.REGENERATION,
                                MobEffects.JUMP
                        };
                        Holder<MobEffect> chosenEffect = effects[random.nextInt(effects.length)];
                        int duration = 200;
                        if (chosenEffect.equals(MobEffects.REGENERATION)) {
                            duration = 200;
                        } else {
                            duration = 300;
                        }
                        caster.addEffect(new MobEffectInstance(chosenEffect, duration, 1));
                    }
                },
                null, null, 100, 5
        ));

        spellEffectMap.put("Overgrowth", new SpellEffects(
                SoundEvents.CROP_PLANTED,
                ParticleTypes.COMPOSTER,
                null,
                null,
                (caster) -> {
                    if (!caster.level().isClientSide) {
                        caster.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 300, 0));
                        // Thorns effect will require a more complex implementation, for now just regen
                    }
                },
                null, null, 220, 35
        ));

        spellEffectMap.put("Frenzy", new SpellEffects(
                SoundEvents.RAVAGER_ROAR,
                ParticleTypes.CRIT,
                null,
                null,
                (caster) -> {
                    if (!caster.level().isClientSide) {
                        caster.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 300, 1));
                        caster.addEffect(new MobEffectInstance(MobEffects.WITHER, 400, 0));
                    }
                },
                null, null, 250, 15
        ));

        // --- ZONE SPELLS ---
        // Note: The last two numbers are cooldown and castingTime, respectively.
        // Your comments mentioned 'duration', which isn't a parameter here.
        // You may want to adjust these values to fit your desired cooldowns.

        spellEffectMap.put("Flame Patch", new SpellEffects(
                SoundEvents.FIRE_AMBIENT,
                ParticleTypes.FLAME,
                null,
                null,
                null,
                (level, pos) -> {
                    if (!level.isClientSide) {
                        for (int x = -2; x <= 2; x++) {
                            for (int z = -2; z <= 2; z++) {
                                BlockPos targetPos = pos.offset(x, 0, z);
                                if (level.getBlockState(targetPos).isAir() && !level.getBlockState(targetPos.below()).isAir()) {
                                    level.setBlockAndUpdate(targetPos, Blocks.FIRE.defaultBlockState());
                                }
                            }
                        }
                    }
                },
                null,
                100,
                20
        ));

        spellEffectMap.put("Quicksand / Rock Field", new SpellEffects(
                SoundEvents.SAND_PLACE,
                ParticleTypes.SPLASH,
                null,
                null,
                null,
                (level, pos) -> {
                    if (!level.isClientSide) {
                        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3))) {
                            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1));
                        }
                    }
                },
                null,
                100,
                20
        ));

        spellEffectMap.put("Freezing Rain / Mist", new SpellEffects(
                SoundEvents.WEATHER_RAIN, // Changed from WIND_AMBIENT
                ParticleTypes.SNOWFLAKE,
                null,
                null,
                null,
                (level, pos) -> {
                    if (!level.isClientSide) {
                        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3))) {
                            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2));
                            entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0));
                        }
                    }
                },
                null,
                100,
                20
        ));

        spellEffectMap.put("Cyclone", new SpellEffects(
                SoundEvents.ENDER_DRAGON_FLAP, // Changed from WIND_CHARGE_THROW
                ParticleTypes.CLOUD,
                null,
                null,
                null,
                (level, pos) -> {
                    if (!level.isClientSide) {
                        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3))) {
                            Vec3 push = entity.position().subtract(Vec3.atCenterOf(pos)).normalize().scale(1.2);
                            entity.push(push.x, 0.4, push.z);
                        }
                    }
                },
                null,
                100,
                20
        ));

        spellEffectMap.put("Sanctuary", new SpellEffects(
                SoundEvents.AMETHYST_BLOCK_CHIME,
                ParticleTypes.HEART,
                null,
                null,
                null,
                (level, pos) -> {
                    if (!level.isClientSide) {
                        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3))) {
                            if (entity instanceof Player) {
                                entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
                            }
                        }
                    }
                },
                null,
                100,
                20
        ));

        spellEffectMap.put("Dread Field", new SpellEffects(
                SoundEvents.WITHER_AMBIENT,
                ParticleTypes.SMOKE,
                null,
                null,
                null,
                (level, pos) -> {
                    if (!level.isClientSide) {
                        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3))) {
                            entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1));
                        }
                    }
                },
                null,
                100,
                20
        ));

        spellEffectMap.put("Barrier", new SpellEffects(
                SoundEvents.SHIELD_BLOCK,
                ParticleTypes.BUBBLE_POP,
                null,
                null,
                null,
                (level, pos) -> {
                    if (!level.isClientSide) {
                        for (int x = -2; x <= 2; x++) {
                            for (int z = -2; z <= 2; z++) {
                                if (Math.abs(x) == 2 || Math.abs(z) == 2) {
                                    BlockPos targetPos = pos.offset(x, 0, z);
                                    if (level.getBlockState(targetPos).isAir()) {
                                        level.setBlockAndUpdate(targetPos, Blocks.GLASS.defaultBlockState());
                                    }
                                }
                            }
                        }
                    }
                },
                null,
                200, // stronger defensive, longer cooldown
                30
        ));

        spellEffectMap.put("Anomaly Field", new SpellEffects(
                SoundEvents.BEACON_ACTIVATE,
                ParticleTypes.PORTAL,
                null,
                null,
                null,
                (level, pos) -> {
                    if (!level.isClientSide) {
                        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3))) {
                            // FIXED: Get random effect from the registry and use its Holder
                            BuiltInRegistries.MOB_EFFECT.getRandom(level.getRandom()).ifPresent(holder -> {
                                entity.addEffect(new MobEffectInstance(holder, 200, 0));
                            });
                        }
                    }
                },
                null,
                150, // chaos, mid-long cooldown
                25
        ));

        spellEffectMap.put("Bloom Garden", new SpellEffects(
                SoundEvents.GRASS_PLACE,
                ParticleTypes.HAPPY_VILLAGER,
                null,
                null,
                null,
                (level, pos) -> {
                    if (!level.isClientSide) {
                        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3))) {
                            if (entity instanceof Player) {
                                entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
                                entity.addEffect(new MobEffectInstance(MobEffects.SATURATION, 100, 0));
                            }
                        }
                    }
                },
                null,
                100,
                20
        ));

        spellEffectMap.put("Collapse", new SpellEffects(
                SoundEvents.LIGHTNING_BOLT_IMPACT,
                ParticleTypes.EXPLOSION,
                null,
                null,
                null,
                (level, pos) -> {
                    if (!level.isClientSide) {
                        level.explode(null, pos.getX(), pos.getY(), pos.getZ(), 2.5F, Level.ExplosionInteraction.BLOCK);
                    }
                },
                null,
                200,  // big cooldown
                40
        ));


        // --- TOUCH SPELLS ---

        spellEffectMap.put("Ignite", new SpellEffects(
                SoundEvents.FLINTANDSTEEL_USE,
                ParticleTypes.FLAME,
                null,
                null,
                null,
                null,
                (caster, target) -> {
                    if (!caster.level().isClientSide) {
                        target.setRemainingFireTicks(100); // Updated from igniteForTicks
                    }
                },
                20,
                0
        ));

        spellEffectMap.put("Stone Fist", new SpellEffects(
                SoundEvents.STONE_BREAK,
                ParticleTypes.CRIT,
                null,
                null,
                null,
                null,
                (caster, target) -> {
                    if (!caster.level().isClientSide && caster instanceof Player player) {
                        target.hurt(caster.level().damageSources().playerAttack(player), 4.0F);
                        target.push(0, 0.6, 0);
                    }
                },
                20,
                0
        ));

        spellEffectMap.put("Frost Strike", new SpellEffects(
                SoundEvents.GLASS_BREAK,
                ParticleTypes.SNOWFLAKE,
                null,
                null,
                null,
                null,
                (caster, target) -> {
                    if (!caster.level().isClientSide && caster instanceof Player player) {
                        target.hurt(caster.level().damageSources().playerAttack(player), 3.0F);
                        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1));
                    }
                },
                20,
                0
        ));

        spellEffectMap.put("Shock Palm", new SpellEffects(
                SoundEvents.LIGHTNING_BOLT_THUNDER,
                ParticleTypes.ELECTRIC_SPARK,
                null,
                null,
                null,
                null,
                (caster, target) -> {
                    if (!caster.level().isClientSide) {
                        Vec3 push = target.position().subtract(caster.position()).normalize().scale(1.5);
                        target.push(push.x, 0.4, push.z);
                    }
                },
                20,
                0
        ));

        spellEffectMap.put("Healing Hands", new SpellEffects(
                SoundEvents.PLAYER_LEVELUP,
                ParticleTypes.HEART,
                null,
                null,
                null,
                null,
                (caster, target) -> {
                    if (!caster.level().isClientSide && target instanceof LivingEntity) {
                        target.heal(6.0F);
                    }
                },
                40, // healing, longer cooldown
                10
        ));

        spellEffectMap.put("Life Drain", new SpellEffects(
                SoundEvents.WITHER_SPAWN,
                ParticleTypes.SOUL,
                null,
                null,
                null,
                null,
                (caster, target) -> {
                    if (!caster.level().isClientSide && target instanceof LivingEntity) {
                        target.hurt(caster.level().damageSources().magic(), 4.0F);
                        caster.heal(2.0F);
                    }
                },
                40, // drain balance
                10
        ));

        spellEffectMap.put("Grapple", new SpellEffects(
                SoundEvents.FISHING_BOBBER_THROW,
                ParticleTypes.ITEM_SLIME,
                null,
                null,
                null,
                null,
                (caster, target) -> {
                    if (!caster.level().isClientSide && target instanceof LivingEntity) {
                        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 10));
                    }
                },
                30,
                5
        ));

        spellEffectMap.put("Wild Strike", new SpellEffects(
                SoundEvents.ANVIL_LAND,
                ParticleTypes.CRIT,
                null,
                null,
                null,
                null,
                (caster, target) -> {
                    if (!caster.level().isClientSide && target instanceof LivingEntity living) {
                        // FIXED: Get random effect from the registry and use its Holder
                        caster.level().registryAccess().registryOrThrow(BuiltInRegistries.MOB_EFFECT.key()).getRandom(caster.getRandom()).ifPresent(holder -> {
                            living.addEffect(new MobEffectInstance(holder, 200, 0));
                        });
                    }
                },
                30,
                5
        ));

        spellEffectMap.put("Blessing Touch", new SpellEffects(
                SoundEvents.ENCHANTMENT_TABLE_USE,
                ParticleTypes.ENCHANT,
                null,
                null,
                null,
                null,
                (caster, target) -> {
                    if (!caster.level().isClientSide && target instanceof LivingEntity living) {
                        living.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200, 1));
                        living.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 0));
                    }
                },
                40, // buff, longer cooldown
                10
        ));

        spellEffectMap.put("Crushing Blow", new SpellEffects(
                SoundEvents.ANVIL_BREAK,
                ParticleTypes.EXPLOSION,
                null,
                null,
                null,
                null,
                (caster, target) -> {
                    if (!caster.level().isClientSide && caster instanceof Player player && target instanceof LivingEntity living) {
                        living.hurt(caster.level().damageSources().playerAttack(player), 6.0F);
                        // FIXED: fallingBlock() requires an entity, so we use crush() instead.
                    }
                },
                40, // heavy finisher, higher cooldown
                15
        ));
    }

    public static SpellEffects getEffectsFor(Spell spell) {
        if (spell == null) return null;
        return spellEffectMap.get(spell.name());
    }

    // Helper method to get entity hit effects
    public static Consumer<EntityHitResult> getEntityEffectsFor(Spell spell) {
        SpellEffects effects = getEffectsFor(spell);
        return effects != null ? effects.onHit() : null;
    }

    // Helper method to get block hit effects
    public static BiConsumer<Level, BlockHitResult> getBlockEffectsFor(Spell spell) {
        SpellEffects effects = getEffectsFor(spell);
        return effects != null ? effects.onBlockHit() : null;
    }

    public static Consumer<LivingEntity> getSelfCastEffectsFor(Spell spell) {
        SpellEffects effects = getEffectsFor(spell);
        return effects != null ? effects.onSelfCast() : null;
    }

    public static BiConsumer<Level, BlockPos> getZoneCastEffectsFor(Spell spell) {
        SpellEffects effects = getEffectsFor(spell);
        return effects != null ? effects.onZoneCast() : null;
    }

    public static BiConsumer<LivingEntity, LivingEntity> getTouchCastEffectsFor(Spell spell) {
        SpellEffects effects = getEffectsFor(spell);
        return effects != null ? effects.onTouch() : null;
    }
}