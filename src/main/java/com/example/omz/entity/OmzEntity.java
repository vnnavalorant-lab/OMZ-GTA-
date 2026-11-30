package com.example.omz.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

/** Omz (man in blue). All behaviour lives in {@link OmzFighterEntity}; override things here to make her/him different. */
public class OmzEntity extends OmzFighterEntity {
    public OmzEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }
}
