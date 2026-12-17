package com.familytime.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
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
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

public class WolfChildEntity extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID =
            SynchedEntityData.defineId(WolfChildEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> STAYING =
            SynchedEntityData.defineId(WolfChildEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> NEED_LEVEL =
            SynchedEntityData.defineId(WolfChildEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> NEED_TYPE =
            SynchedEntityData.defineId(WolfChildEntity.class, EntityDataSerializers.INT);

    public static Consumer<WolfChildEntity> openScreenCallback = entity -> {};

    private int woodToGather = 0;
    private BlockPos specificTarget = null;

    private int lastDay = -1;
    private boolean needSatisfiedToday = false;

    public WolfChildEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 10.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.FOLLOW_RANGE, 8.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER_UUID, Optional.empty());
        builder.define(STAYING, false);
        builder.define(NEED_LEVEL, 50);
        builder.define(NEED_TYPE, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2D, true));
        this.goalSelector.addGoal(3, new GatherBlockGoal());
        this.goalSelector.addGoal(4, new FollowOwnerGoal(this, 1.15, 8.0F, 2.5F));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));

        this.targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
        this.targetSelector.addGoal(3, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(4, new AttackMonsterGoal(this));
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return super.mobInteract(player, hand);

        ItemStack stack = player.getItemInHand(hand);
        int needType = getNeedType();

        if (stack.isEmpty()) {
            if (this.getOwnerUUID() == null) this.setOwnerUUID(player.getUUID());
            if (this.level().isClientSide) openScreenCallback.accept(this);
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        if (needSatisfiedToday) {
            if (!this.level().isClientSide)
                player.sendSystemMessage(Component.literal("§eВолчонок уже наелся/напился сегодня."));
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food != null) {
            if (needType == 1) {
                if (!this.level().isClientSide)
                    player.sendSystemMessage(Component.literal("§eВолчонок хочет пить! Опусти его полностью в воду."));
                return InteractionResult.sidedSuccess(this.level().isClientSide);
            }
            if (isBadFood(stack)) {
                if (!this.level().isClientSide)
                    player.sendSystemMessage(Component.literal("§cЭта еда вредная — нельзя кормить!"));
                return InteractionResult.sidedSuccess(this.level().isClientSide);
            }
            if (!this.level().isClientSide) {
                if (!player.getAbilities().instabuild) stack.shrink(1);
                satisfyNeed();
                this.heal(4.0F);
                this.playSound(SoundEvents.GENERIC_EAT, 1.0F, 1.2F);
                if (this.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.HEART, this.getX(), this.getY() + 0.6, this.getZ(), 5, 0.2, 0.2, 0.2, 0.05);
                }
                player.sendSystemMessage(Component.literal("§aВолчонок поел!"));
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }

        return super.mobInteract(player, hand);
    }

    private void satisfyNeed() {
        this.needSatisfiedToday = true;
        setNeedLevel(100);
        AABB box = this.getBoundingBox().inflate(32.0);
        for (WolfMamaEntity mama : this.level().getEntitiesOfClass(WolfMamaEntity.class, box)) {
            mama.resetAnger();
        }
    }

    private boolean isBadFood(ItemStack stack) {
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food == null) return false;
        for (FoodProperties.PossibleEffect pe : food.effects()) {
            MobEffectInstance effect = pe.effect();
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) return true;
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) return;

        long currentDay = this.level().getDayTime() / 24000L;

        if (lastDay == -1) {
            lastDay = (int) currentDay;
            setNeedType(0);
            needSatisfiedToday = false;
            setNeedLevel(50);
        } else if (currentDay > lastDay) {
            long daysPassed = currentDay - lastDay;
            lastDay = (int) currentDay;
            if (daysPassed % 2 == 1) {
                setNeedType(getNeedType() == 0 ? 1 : 0);
            }
            needSatisfiedToday = false;
            setNeedLevel(50);
        } else if (currentDay < lastDay) {
            lastDay = (int) currentDay;
        }

        if (!needSatisfiedToday) {
            if (this.tickCount % 100 == 0) {
                int lvl = getNeedLevel();
                if (lvl > 0) setNeedLevel(lvl - 1);
            }
            if (getNeedType() == 1 && this.isUnderWater()) {
                satisfyNeed();
                if (this.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.BUBBLE, this.getX(), this.getY() + 0.5, this.getZ(), 8, 0.3, 0.3, 0.3, 0.05);
                }
            }
        }
    }

    public int getNeedLevel() { return this.entityData.get(NEED_LEVEL); }
    public void setNeedLevel(int v) { this.entityData.set(NEED_LEVEL, Math.max(0, Math.min(100, v))); }
    public int getNeedType() { return this.entityData.get(NEED_TYPE); }
    public void setNeedType(int v) { this.entityData.set(NEED_TYPE, v); }

    public void startGatheringWood(int amount) { this.woodToGather = amount; this.specificTarget = null; }
    public void gatherSpecificBlock(BlockPos pos) { this.specificTarget = pos; this.woodToGather = 0; }
    public int getWoodToGather() { return this.woodToGather; }
    public boolean isStaying() { return this.entityData.get(STAYING); }
    public void setStaying(boolean staying) {
        this.entityData.set(STAYING, staying);
        if (staying) { this.getNavigation().stop(); this.setTarget(null); this.woodToGather = 0; this.specificTarget = null; }
    }

    @Nullable public UUID getOwnerUUID() { return this.entityData.get(OWNER_UUID).orElse(null); }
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

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        UUID owner = this.getOwnerUUID();
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putInt("WoodToGather", this.woodToGather);
        tag.putBoolean("Staying", this.isStaying());
        tag.putInt("NeedLevel", this.getNeedLevel());
        tag.putInt("NeedType", this.getNeedType());
        tag.putInt("LastDay", this.lastDay);
        tag.putBoolean("NeedSatisfiedToday", this.needSatisfiedToday);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) this.setOwnerUUID(tag.getUUID("Owner"));
        if (tag.contains("WoodToGather")) this.woodToGather = tag.getInt("WoodToGather");
        if (tag.contains("Staying")) this.setStaying(tag.getBoolean("Staying"));
        if (tag.contains("NeedLevel")) this.setNeedLevel(tag.getInt("NeedLevel"));
        if (tag.contains("NeedType")) this.setNeedType(tag.getInt("NeedType"));
        if (tag.contains("LastDay")) this.lastDay = tag.getInt("LastDay");
        if (tag.contains("NeedSatisfiedToday")) this.needSatisfiedToday = tag.getBoolean("NeedSatisfiedToday");
    }

    // --- ДОБЫЧА БЛОКОВ ---
    public class GatherBlockGoal extends Goal {
        private BlockPos targetPos;
        private int breakTicker = 0;

        public GatherBlockGoal() { this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK)); }

        @Override
        public boolean canUse() {
            if (WolfChildEntity.this.isStaying()) return false;
            if (WolfChildEntity.this.specificTarget != null) {
                this.targetPos = WolfChildEntity.this.specificTarget;
                return true;
            }
            if (WolfChildEntity.this.woodToGather > 0) {
                if (this.targetPos != null) return true;
                if (WolfChildEntity.this.tickCount % 20 != 0) return false;
                this.targetPos = findNearestLog(8);
                return this.targetPos != null;
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            if (WolfChildEntity.this.isStaying() || this.targetPos == null) return false;
            if (WolfChildEntity.this.level().getBlockState(this.targetPos).isAir()) return false;
            if (WolfChildEntity.this.specificTarget != null) return true;
            return WolfChildEntity.this.woodToGather > 0;
        }

        @Override
        public void start() {
            this.breakTicker = 0;
            if (this.targetPos != null) {
                WolfChildEntity.this.getNavigation().moveTo(this.targetPos.getX() + 0.5, this.targetPos.getY(), this.targetPos.getZ() + 0.5, 1.15);
            }
        }

        @Override
        public void stop() { this.targetPos = null; this.breakTicker = 0; WolfChildEntity.this.getNavigation().stop(); }

        @Override
        public void tick() {
            if (this.targetPos == null) return;
            Level level = WolfChildEntity.this.level();
            BlockState state = level.getBlockState(this.targetPos);
            if (state.isAir()) { this.stop(); return; }

            WolfChildEntity.this.getLookControl().setLookAt(this.targetPos.getX() + 0.5, this.targetPos.getY() + 0.5, this.targetPos.getZ() + 0.5);
            double distSq = WolfChildEntity.this.distanceToSqr(this.targetPos.getX() + 0.5, this.targetPos.getY() + 0.5, this.targetPos.getZ() + 0.5);

            if (distSq > 9.0) {
                if (WolfChildEntity.this.getNavigation().isDone()) {
                    WolfChildEntity.this.getNavigation().moveTo(this.targetPos.getX() + 0.5, this.targetPos.getY(), this.targetPos.getZ() + 0.5, 1.15);
                }
            } else {
                WolfChildEntity.this.getNavigation().stop();
                this.breakTicker++;
                if (this.breakTicker >= 20) {
                    this.breakTicker = 0;
                    ItemStack dropStack = new ItemStack(state.getBlock().asItem(), 1);
                    level.destroyBlock(this.targetPos, false, WolfChildEntity.this);
                    LivingEntity owner = WolfChildEntity.this.getOwner();
                    if (owner instanceof Player player) {
                        if (!player.getInventory().add(dropStack)) player.drop(dropStack, false);
                    } else {
                        WolfChildEntity.this.spawnAtLocation(dropStack);
                    }
                    if (WolfChildEntity.this.specificTarget != null) {
                        WolfChildEntity.this.specificTarget = null;
                        this.targetPos = null;
                    } else {
                        WolfChildEntity.this.woodToGather--;
                        this.targetPos = (WolfChildEntity.this.woodToGather > 0) ? findNearestLog(8) : null;
                    }
                }
            }
        }

        @Nullable
        private BlockPos findNearestLog(int radius) {
            BlockPos origin = WolfChildEntity.this.blockPosition();
            BlockPos closest = null;
            double minDistSq = Double.MAX_VALUE;
            for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-radius, -6, -radius), origin.offset(radius, 12, radius))) {
                if (WolfChildEntity.this.level().getBlockState(pos).is(BlockTags.LOGS)) {
                    double d = origin.distSqr(pos);
                    if (d < minDistSq) { minDistSq = d; closest = pos.immutable(); }
                }
            }
            return closest;
        }
    }

    // --- СЛЕДОВАНИЕ ЗА ИГРОКОМ ---
    public static class FollowOwnerGoal extends Goal {
        private final WolfChildEntity mob;
        private final double speedModifier;
        private final float startDistance;
        private final float stopDistance;
        private LivingEntity owner;
        private int timeToRecalcPath;

        public FollowOwnerGoal(WolfChildEntity mob, double speedModifier, float startDistance, float stopDistance) {
            this.mob = mob; this.speedModifier = speedModifier; this.startDistance = startDistance; this.stopDistance = stopDistance;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (this.mob.getWoodToGather() > 0 || this.mob.specificTarget != null || this.mob.isStaying()) return false;
            LivingEntity ownerEntity = this.mob.getOwner();
            // Следуем ТОЛЬКО за игроком
            if (!(ownerEntity instanceof Player)) return false;
            if (ownerEntity.isSpectator()) return false;
            if (this.mob.distanceToSqr(ownerEntity) < (double) (this.startDistance * this.startDistance)) return false;
            this.owner = ownerEntity;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            if (this.mob.getWoodToGather() > 0 || this.mob.specificTarget != null || this.mob.getNavigation().isDone() || this.mob.isStaying()) return false;
            return this.mob.distanceToSqr(this.owner) > (double) (this.stopDistance * this.stopDistance);
        }

        @Override public void start() { this.timeToRecalcPath = 0; }
        @Override public void stop() { this.owner = null; this.mob.getNavigation().stop(); }

        @Override
        public void tick() {
            this.mob.getLookControl().setLookAt(this.owner, 10.0F, (float) this.mob.getMaxHeadXRot());
            if (--this.timeToRecalcPath <= 0) {
                this.timeToRecalcPath = 10;
                if (this.mob.distanceToSqr(this.owner) >= 256.0) this.mob.teleportTo(this.owner.getX(), this.owner.getY(), this.owner.getZ());
                else this.mob.getNavigation().moveTo(this.owner, this.speedModifier);
            }
        }
    }

    // --- АТАКА ВРАЖДЕБНЫХ МОБОВ ---
    public static class AttackMonsterGoal extends NearestAttackableTargetGoal<Monster> {
        private final WolfChildEntity mob;

        public AttackMonsterGoal(WolfChildEntity mob) {
            super(mob, Monster.class, false);
            this.mob = mob;
        }

        @Override
        public boolean canUse() {
            if (mob.isStaying() || mob.getWoodToGather() > 0 || mob.specificTarget != null) return false;
            return super.canUse();
        }
    }

    // --- ЗАЩИТА ---
    public static class OwnerHurtByTargetGoal extends TargetGoal {
        private final WolfChildEntity mob;
        private LivingEntity ownerLastHurtBy;
        private int timestamp;

        public OwnerHurtByTargetGoal(WolfChildEntity mob) {
            super(mob, false); this.mob = mob; this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            LivingEntity owner = this.mob.getOwner();
            if (!(owner instanceof Player)) return false;
            this.ownerLastHurtBy = owner.getLastHurtByMob();
            int i = owner.getLastHurtByMobTimestamp();
            return i != this.timestamp && this.ownerLastHurtBy != null && this.ownerLastHurtBy != this.mob
                    && this.canAttack(this.ownerLastHurtBy, TargetingConditions.DEFAULT);
        }

        @Override
        public void start() {
            this.mob.setTarget(this.ownerLastHurtBy);
            LivingEntity owner = this.mob.getOwner();
            if (owner != null) this.timestamp = owner.getLastHurtByMobTimestamp();
            super.start();
        }
    }

    public static class OwnerHurtTargetGoal extends TargetGoal {
        private final WolfChildEntity mob;
        private LivingEntity ownerLastHurt;
        private int timestamp;

        public OwnerHurtTargetGoal(WolfChildEntity mob) {
            super(mob, false); this.mob = mob; this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            LivingEntity owner = this.mob.getOwner();
            if (!(owner instanceof Player)) return false;
            this.ownerLastHurt = owner.getLastHurtMob();
            int i = owner.getLastHurtMobTimestamp();
            return i != this.timestamp && this.ownerLastHurt != null && this.ownerLastHurt != this.mob
                    && this.canAttack(this.ownerLastHurt, TargetingConditions.DEFAULT);
        }

        @Override
        public void start() {
            this.mob.setTarget(this.ownerLastHurt);
            LivingEntity owner = this.mob.getOwner();
            if (owner != null) this.timestamp = owner.getLastHurtMobTimestamp();
            super.start();
        }
    }
}