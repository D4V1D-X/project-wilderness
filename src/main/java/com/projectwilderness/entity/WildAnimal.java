package com.projectwilderness.entity;

/** Shared behaviour state for wildlife (synced to clients for animation). */
public interface WildAnimal {
    byte STATE_NORMAL = 0;
    byte STATE_GRAZING = 1;
    byte STATE_SLEEPING = 2;

    byte animalState();

    void setAnimalState(byte state);
}
