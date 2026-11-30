package com.example.omz.anim;

/**
 * Tiny client-side animation state machine with cross-fading.
 * Holds only names and timers (no model reference), so it can live inside the entity class
 * without touching client-only code.
 *
 *  - {@link #setLoop(String, float)}: locomotion clip (idle / walk / run). Ignored while a one-shot plays.
 *  - {@link #playOnce(String, float)}: one-shot clip (attack). Locomotion resumes when it ends.
 */
public final class OmzAnimator {
    public static final float TICK = 1f / 20f;
    public static final float BLEND_TIME = 0.2f;

    private String cur, prev;
    private float curT, prevT, rate = 1f, prevRate = 1f, blend = 1f;
    private boolean curLoop = true, prevLoop = true;
    private float oneShotLeft = 0f;

    public String current() { return cur; }
    public String previous() { return prev; }
    public boolean isOneShotPlaying() { return oneShotLeft > 0f; }

    public void setLoop(String name, float newRate) {
        if (oneShotLeft > 0f) return;
        if (!name.equals(cur)) switchTo(name, true);
        rate = newRate;
    }

    public void playOnce(String name, float lengthSeconds) {
        switchTo(name, false);
        rate = 1f;
        oneShotLeft = lengthSeconds;
    }

    private void switchTo(String name, boolean loop) {
        if (cur != null) { prev = cur; prevT = curT; prevRate = rate; prevLoop = curLoop; blend = 0f; }
        cur = name; curT = 0f; curLoop = loop;
    }

    /** Call once per client tick. */
    public void tick() {
        curT += TICK * rate;
        if (prev != null) {
            prevT += TICK * prevRate;
            blend += TICK / BLEND_TIME;
            if (blend >= 1f) { blend = 1f; prev = null; }
        }
        if (oneShotLeft > 0f) oneShotLeft = Math.max(0f, oneShotLeft - TICK);
    }

    public float currentTime(float partialTick) { return curT + partialTick * TICK * rate; }
    public float previousTime(float partialTick) { return prevT + partialTick * TICK * prevRate; }
    public float blendWeight(float partialTick) { return Math.min(1f, blend + partialTick * TICK / BLEND_TIME); }

    /** Builds the final pose for rendering into {@code out}; {@code tmp} is scratch (same size). */
    public void buildPose(OmzModel model, float partialTick, float[] out, float[] tmp) {
        OmzModel.Anim a = model.anim(cur != null ? cur : "Idle_3");
        if (a == null) return;
        model.samplePose(a, currentTime(partialTick), curLoop, out);
        if (prev != null) {
            OmzModel.Anim p = model.anim(prev);
            if (p != null) {
                model.samplePose(p, previousTime(partialTick), prevLoop, tmp);
                model.blendPoses(tmp, out, blendWeight(partialTick), out);
            }
        }
    }
}
