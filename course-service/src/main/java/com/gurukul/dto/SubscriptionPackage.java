package com.gurukul.dto;

/**
 * Subscription package tier a course can belong to.
 * NONE indicates the course is sold independently outside any package group.
 */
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

    /**
     * Checks whether this subscription package grants access to courses in the target package.
     * Higher tiers include lower tiers; NONE courses are never included in a package.
     */
    public boolean includes(SubscriptionPackage target) {
        if (this == NONE || target == null || target == NONE) {
            return false;
        }
        return this.tier >= target.tier;
    }
}
