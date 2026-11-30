package com.example.omz.entity;

import com.example.omz.anim.OmzAnimator;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Base class for hostile mobs that use a converted Mixamo/Meshy model (see UrbanFighterEntity, ChristalEntity).
 *
 * Animations (names come from the FBX takes):
 *   Idle_3          -> idle
 *   Walking         -> walk (wandering)
 *   Running         -> run  (chasing a target)
 *   Punch_Combo_1   -> attack (4 punches, ~2.2 s)
 */
public abstract class OmzFighterEntity extends Monster {

    /** Overall size multiplier (visual model, hitbox, reach and animation stride all follow it). */
    public static final float SCALE = 1.5F;
    public static final float WIDTH = 0.6F * SCALE;
    public static final float HEIGHT = 1.7F * SCALE;

    public static final String ANIM_IDLE = "Idle_3";
    public static final String ANIM_WALK = "Walking";
    public static final String ANIM_RUN = "Running";
    public static final String ANIM_ATTACK = "Punch_Combo_1";

    /** Vanilla uses event id 4 for "start attack animation" (iron golem). */
    public static final byte EVENT_ATTACK = 4;

    /** Length of the attack clip: 67 frames @ 30 fps = 2.2 s = 44 ticks. */
    public static final int ATTACK_TOTAL_TICKS = 44;
    /** Ticks (since the attack started) where a punch actually connects: 0.6 s and 1.37 s into the clip. */
    private static final int[] HIT_TICKS = {12, 27};
    private static final double HIT_REACH_SQR = (2.6D * SCALE) * (2.6D * SCALE);

    /** Reference speeds (blocks/tick) the walk / run clips look natural at; playback speed is scaled around them. */
    private static final float WALK_REF_SPEED = 0.065F * SCALE;
    private static final float RUN_REF_SPEED = 0.17F * SCALE;
    private static final float MOVING_THRESHOLD = 0.01F;

    /** Client-side animation state (only touched when level().isClientSide). */
    public final OmzAnimator animator = new OmzAnimator();
    private float smoothedSpeed;

    /** Server-side attack state. -1 = not attacking. */
    private int attackTick = -1;
    private LivingEntity attackTarget;

    public OmzFighterEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 30.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.ATTACK_DAMAGE, 3.0D)   // applied once per punch (2 punches per combo)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0D, false));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ---------------------------------------------------------------- attack (server)

    /**
     * Called by MeleeAttackGoal. Instead of hitting instantly we start the punch combo and
     * apply the damage later, in {@link #aiStep()}, when the fists land.
     */
    @Override
    public boolean doHurtTarget(Entity target) {
        if (this.attackTick >= 0 || !(target instanceof LivingEntity living)) {
            return false;
        }
        this.attackTick = 0;
        this.attackTarget = living;
        this.level().broadcastEntityEvent(this, EVENT_ATTACK);
        return true;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide) {
            clientAnimationTick();
        } else if (this.attackTick >= 0) {
            for (int hit : HIT_TICKS) {
                if (this.attackTick == hit && this.attackTarget != null && this.attackTarget.isAlive()
                        && this.distanceToSqr(this.attackTarget) <= HIT_REACH_SQR) {
                    super.doHurtTarget(this.attackTarget);   // Monster's normal damage + knockback
                }
            }
            if (++this.attackTick >= ATTACK_TOTAL_TICKS) {
                this.attackTick = -1;
                this.attackTarget = null;
            }
        }
    }

    // ---------------------------------------------------------------- animation (client)

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_ATTACK) {
            this.animator.playOnce(ANIM_ATTACK, ATTACK_TOTAL_TICKS / 20.0F);
        } else {
            super.handleEntityEvent(id);
        }
    }

    private void clientAnimationTick() {
        double dx = this.getX() - this.xo;
        double dz = this.getZ() - this.zo;
        float speed = (float) Math.sqrt(dx * dx + dz * dz);
        this.smoothedSpeed += (speed - this.smoothedSpeed) * 0.4F;

        if (this.smoothedSpeed > MOVING_THRESHOLD) {
            boolean run = this.isAggressive();
            float ref = run ? RUN_REF_SPEED : WALK_REF_SPEED;
            float rate = Math.max(0.5F, Math.min(1.8F, this.smoothedSpeed / ref));
            this.animator.setLoop(run ? ANIM_RUN : ANIM_WALK, rate);
        } else {
            this.animator.setLoop(ANIM_IDLE, 1.0F);
        }
        this.animator.tick();
    }
}
