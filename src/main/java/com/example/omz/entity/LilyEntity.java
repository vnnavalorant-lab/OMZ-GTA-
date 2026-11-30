package com.example.omz.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

/** Lily (girl in pink). All behaviour lives in {@link OmzFighterEntity}; override things here to make her different. */
public class LilyEntity extends OmzFighterEntity {
    public LilyEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }
}
