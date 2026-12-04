package com.xsframework.api.customer;

/** Supported customer tiers. Kept as string codes in the API layer (pure Java, no Spring). */
public final class CustomerLevel {
    public static final String NORMAL = "NORMAL";
    public static final String VIP = "VIP";
    public static final String SVIP = "SVIP";

    private CustomerLevel() {
    }

    public static boolean isSupported(String level) {
        return NORMAL.equals(level) || VIP.equals(level) || SVIP.equals(level);
    }
}
