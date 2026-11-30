package com.example.omz.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

/** Urban Fighter (blue urban character). All behaviour lives in {@link OmzFighterEntity}; override things here to make her/him different. */
public class UrbanFighterEntity extends OmzFighterEntity {
    public UrbanFighterEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }
}
