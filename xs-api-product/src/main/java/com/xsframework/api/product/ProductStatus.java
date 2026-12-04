package com.xsframework.api.product;

/** Supported product lifecycle statuses. Kept as string codes in the pure-Java API layer. */
public final class ProductStatus {
    public static final String DRAFT = "DRAFT";
    public static final String ON_SALE = "ON_SALE";
    public static final String OFF_SALE = "OFF_SALE";

    private ProductStatus() {
    }

    public static boolean isSupported(String status) {
        return DRAFT.equals(status) || ON_SALE.equals(status) || OFF_SALE.equals(status);
    }
}
