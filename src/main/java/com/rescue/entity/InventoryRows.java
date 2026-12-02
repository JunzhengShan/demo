package com.rescue.entity;

public final class InventoryRows {
    private InventoryRows() {}

    public record MaterialLock(long id,long unitId,Integer shelfLifeDays,int status) {}
}

