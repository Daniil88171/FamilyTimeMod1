package com.familytime.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

public class WolfMamaEntity extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID =
            SynchedEntityData.defineId(WolfMamaEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> STAYING =
            SynchedEntityData.defineId(WolfMamaEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> PREGNANT =
            SynchedEntityData.defineId(WolfMamaEntity.class, EntityDataSerializers.BOOLEAN);

    public static Consumer<WolfMamaEntity> openScreenCallback = entity -> {};

    private int angerLevel = 0;

    public WolfMamaEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1000.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER_UUID, Optional.empty());
        builder.define(STAYING, false);
        builder.define(PREGNANT, false);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new FloatGoal(this));
        this.goalSelector.addGoal(2, new SleepInCustomBedGoal(this));
        this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.15, true));
        this.goalSelector.addGoal(4, new FollowOwnerGoal(this, 1.1, 10.0F, 3.0F));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(6, new RandomStrollGoal(this, 0.9) {
            @Override
            public boolean canUse() {
                return !WolfMamaEntity.this.isStaying()
                        && !WolfMamaEntity.this.isSleeping()
                        && super.canUse();
            }
        });

        this.targetSelector.addGoal(1, new ProtectChildrenGoal(this));
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !this.isSleeping() || super.isInvulnerableTo(source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.isSleeping()) {
            this.stopSleeping();
            this.setPregnant(false);
            return true;
        }
        return false;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!this.level().isClientSide && this.isSleeping() && this.level().isDay()) {
            this.stopSleeping();
        }
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND) {
            if (this.getOwnerUUID() == null) this.setOwnerUUID(player.getUUID());
            if (this.level().isClientSide) openScreenCallback.accept(this);
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    public boolean isPregnant() { return this.entityData.get(PREGNANT); }
    public void setPregnant(boolean pregnant) { this.entityData.set(PREGNANT, pregnant); }

    public int getAngerLevel() { return this.angerLevel; }
    public void increaseAnger() { this.angerLevel++; }
    public void resetAnger() {
        this.angerLevel = 0;
        this.setTarget(null);
    }

    @Nullable
    public UUID getOwnerUUID() { return this.entityData.get(OWNER_UUID).orElse(null); }
    public void setOwnerUUID(@Nullable UUID uuid) { this.entityData.set(OWNER_UUID, Optional.ofNullable(uuid)); }

    @Nullable
    public LivingEntity getOwner() {
        UUID uuid = this.getOwnerUUID();
        if (uuid == null) return null;
        if (this.level() instanceof ServerLevel serverLevel) {
            Entity entity = serverLevel.getEntity(uuid);
            if (entity instanceof LivingEntity living) return living;
        }
        return this.level().getPlayerByUUID(uuid);
    }

    public boolean isStaying() { return this.entityData.get(STAYING); }
    public void setStaying(boolean staying) {
        this.entityData.set(STAYING, staying);
        if (staying) this.getNavigation().stop();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        UUID owner = this.getOwnerUUID();
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putBoolean("Staying", this.isStaying());
        tag.putBoolean("Pregnant", this.isPregnant());
        tag.putInt("AngerLevel", this.angerLevel);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) this.setOwnerUUID(tag.getUUID("Owner"));
        if (tag.contains("Staying")) this.setStaying(tag.getBoolean("Staying"));
        if (tag.contains("Pregnant")) this.setPregnant(tag.getBoolean("Pregnant"));
        if (tag.contains("AngerLevel")) this.angerLevel = tag.getInt("AngerLevel");
    }

    // --- СОН НА КРОВАТИ (FOOT-часть — ванильный рендер сам развернёт головой на подушку) ---
    public static class SleepInCustomBedGoal extends Goal {
        private final WolfMamaEntity mob;
        private BlockPos bedPos;

        public SleepInCustomBedGoal(WolfMamaEntity mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!mob.level().isNight() || mob.isSleeping() || mob.isStaying()) return false;
            BlockPos origin = mob.blockPosition();
            for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-16, -4, -16), origin.offset(16, 4, 16))) {
                BlockState state = mob.level().getBlockState(pos);
                if (state.is(BlockTags.BEDS) && state.getValue(BedBlock.PART) == BedPart.FOOT) {
                    this.bedPos = pos.immutable();
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            if (mob.isSleeping() || bedPos == null) return false;
            return mob.level().getBlockState(bedPos).is(BlockTags.BEDS);
        }

        @Override
        public void start() {
            if (bedPos != null) {
                mob.getNavigation().moveTo(bedPos.getX() + 0.5, bedPos.getY(), bedPos.getZ() + 0.5, 1.0);
            }
        }

        @Override
        public void stop() { mob.getNavigation().stop(); }

        @Override
        public void tick() {
            if (bedPos == null || mob.isSleeping()) return;
            if (mob.distanceToSqr(bedPos.getX() + 0.5, bedPos.getY(), bedPos.getZ() + 0.5) < 4.0) {
                mob.getNavigation().stop();
                mob.startSleeping(bedPos);
            }
        }
    }

    // --- СЛЕДОВАНИЕ ЗА ИГРОКОМ ---
    public static class FollowOwnerGoal extends Goal {
        private final WolfMamaEntity mob;
        private final double speedModifier;
        private final float startDistance;
        private final float stopDistance;
        private LivingEntity owner;
        private int timeToRecalcPath;

        public FollowOwnerGoal(WolfMamaEntity mob, double speedModifier, float startDistance, float stopDistance) {
            this.mob = mob;
            this.speedModifier = speedModifier;
            this.startDistance = startDistance;
            this.stopDistance = stopDistance;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (this.mob.isStaying() || this.mob.isSleeping()) return false;
            LivingEntity ownerEntity = this.mob.getOwner();
            if (!(ownerEntity instanceof Player)) return false;
            if (ownerEntity.isSpectator()) return false;
            if (this.mob.distanceToSqr(ownerEntity) < (double) (this.startDistance * this.startDistance)) return false;
            this.owner = ownerEntity;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            if (this.mob.isStaying() || this.mob.isSleeping() || this.mob.getNavigation().isDone()) return false;
            return this.mob.distanceToSqr(this.owner) > (double) (this.stopDistance * this.stopDistance);
        }

        @Override public void start() { this.timeToRecalcPath = 0; }
        @Override public void stop() { this.owner = null; this.mob.getNavigation().stop(); }

        @Override
        public void tick() {
            this.mob.getLookControl().setLookAt(this.owner, 10.0F, (float) this.mob.getMaxHeadXRot());
            if (--this.timeToRecalcPath <= 0) {
                this.timeToRecalcPath = 10;
                if (this.mob.distanceToSqr(this.owner) >= 256.0) {
                    this.mob.teleportTo(this.owner.getX(), this.owner.getY(), this.owner.getZ());
                } else {
                    this.mob.getNavigation().moveTo(this.owner, this.speedModifier);
                }
            }
        }
    }

    // --- ЗАЩИТА ДЕТЕЙ ОТ ВРАЖДЕБНЫХ МОБОВ ---
    public static class ProtectChildrenGoal extends TargetGoal {
        private final WolfMamaEntity mob;
        private LivingEntity targetMonster;

        public ProtectChildrenGoal(WolfMamaEntity mob) {
            super(mob, false);
            this.mob = mob;
            this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (mob.isSleeping() || mob.isStaying()) return false;
            LivingEntity owner = mob.getOwner();
            if (!(owner instanceof Player)) return false;

            // Если уже атакуем живого монстра — не меняем цель
            LivingEntity current = mob.getTarget();
            if (current instanceof Monster && current.isAlive()) {
                AABB checkArea = current.getBoundingBox().inflate(12.0);
                List<WolfChildEntity> nearby = mob.level().getEntitiesOfClass(WolfChildEntity.class, checkArea,
                        child -> owner.getUUID().equals(child.getOwnerUUID()));
                if (!nearby.isEmpty()) return false;
            }

            AABB area = mob.getBoundingBox().inflate(16.0);
            List<WolfChildEntity> children = mob.level().getEntitiesOfClass(WolfChildEntity.class, area,
                    child -> owner.getUUID().equals(child.getOwnerUUID()));
            if (children.isEmpty()) return false;

            for (WolfChildEntity child : children) {
                List<Monster> monsters = mob.level().getEntitiesOfClass(Monster.class, child.getBoundingBox().inflate(12.0));
                for (Monster monster : monsters) {
                    if (monster.isAlive()) {
                        this.targetMonster = monster;
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public void start() {
            mob.setTarget(targetMonster);
            super.start();
        }
    }
}