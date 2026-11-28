package com.gurukul.dto;

public enum SubscriptionPackage {
    NONE(0),
    SILVER(1),
    GOLD(2),
    PLATINUM(3);

    private final int tier;

    SubscriptionPackage(int tier) {
        this.tier = tier;
    }

    public int getTier() {
        return tier;
    }

    public boolean includes(SubscriptionPackage target) {
        if (this == NONE || target == null || target == NONE) {
            return false;
        }
        return this.tier >= target.tier;
    }
}
