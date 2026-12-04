package com.xsframework.common;

public record ErrorCode(String code, String message) {
    public static final ErrorCode NOT_FOUND = new ErrorCode("NOT_FOUND", "Resource not found");
    public static final ErrorCode TENANT_REQUIRED = new ErrorCode("TENANT_REQUIRED", "Tenant context is required");
    public static final ErrorCode VALIDATION_ERROR = new ErrorCode("VALIDATION_ERROR", "Validation failed");
    public static final ErrorCode INTERNAL_ERROR = new ErrorCode("INTERNAL_ERROR", "Internal server error");
    public static final ErrorCode TENANT_CODE_EXISTS = new ErrorCode("TENANT_CODE_EXISTS", "Tenant code already exists");
    public static final ErrorCode INVALID_CREDENTIALS = new ErrorCode("INVALID_CREDENTIALS", "Invalid credentials");
    public static final ErrorCode TOKEN_REVOKED = new ErrorCode("TOKEN_REVOKED", "Refresh token is revoked");
    public static final ErrorCode TOKEN_EXPIRED = new ErrorCode("TOKEN_EXPIRED", "Token is expired");
    public static final ErrorCode INVALID_TOKEN = new ErrorCode("INVALID_TOKEN", "Token is invalid");
    public static final ErrorCode SIGNING_KEY_UNAVAILABLE = new ErrorCode("SIGNING_KEY_UNAVAILABLE", "Signing key is unavailable");
    public static final ErrorCode SIGNING_KEY_NOT_FOUND = new ErrorCode("SIGNING_KEY_NOT_FOUND", "No active signing key");
    public static final ErrorCode CREDENTIAL_CONFLICT = new ErrorCode("CREDENTIAL_CONFLICT", "Credential already exists");
    public static final ErrorCode CONFIG_KEY_EXISTS = new ErrorCode("CONFIG_KEY_EXISTS", "Config key already exists for tenant");
    public static final ErrorCode PERMISSION_KEY_EXISTS = new ErrorCode("PERMISSION_KEY_EXISTS", "Permission key already exists");
    public static final ErrorCode FORBIDDEN = new ErrorCode("FORBIDDEN", "Permission denied");
    public static final ErrorCode ROLE_NOT_FOUND = new ErrorCode("ROLE_NOT_FOUND", "Role not found");
    public static final ErrorCode PERMISSION_POINT_NOT_FOUND = new ErrorCode("PERMISSION_POINT_NOT_FOUND", "Permission point not found");
    public static final ErrorCode ORDER_ITEMS_REQUIRED = new ErrorCode("ORDER_ITEMS_REQUIRED", "At least one order item is required");
    public static final ErrorCode ORDER_ITEM_QUANTITY_INVALID = new ErrorCode("ORDER_ITEM_QUANTITY_INVALID", "Item quantity must be positive");
    public static final ErrorCode ORDER_ITEM_PRICE_INVALID = new ErrorCode("ORDER_ITEM_PRICE_INVALID", "Item unit price must not be negative");
    public static final ErrorCode ORDER_STATUS_CONFLICT = new ErrorCode("ORDER_STATUS_CONFLICT", "Order is no longer in CREATED status");
    public static final ErrorCode CUSTOMER_LEVEL_INVALID = new ErrorCode("CUSTOMER_LEVEL_INVALID", "Customer level must be NORMAL, VIP or SVIP");
    public static final ErrorCode CUSTOMER_NOT_ACTIVE = new ErrorCode("CUSTOMER_NOT_ACTIVE", "Customer is not in ACTIVE status");
    public static final ErrorCode PRODUCT_PRICE_INVALID = new ErrorCode("PRODUCT_PRICE_INVALID", "Product price must not be negative");
    public static final ErrorCode PRODUCT_STOCK_INVALID = new ErrorCode("PRODUCT_STOCK_INVALID", "Product stock must not be negative");
    public static final ErrorCode PRODUCT_STATUS_CONFLICT = new ErrorCode("PRODUCT_STATUS_CONFLICT", "Product lifecycle transition is not allowed from the current status");
    public static final ErrorCode PRODUCT_NOT_ON_SALE = new ErrorCode("PRODUCT_NOT_ON_SALE", "Product is not in ON_SALE status");
    public static final ErrorCode OUTBOX_RETRY_NOT_ALLOWED = new ErrorCode("OUTBOX_RETRY_NOT_ALLOWED", "Outbox event is not in FAILED status");
}
