package com.example.backed.auth;

public enum UserRole {
    SALESPERSON("业务员"),
    MANAGER("经理"),
    GENERAL_MANAGER("总经理");

    private final String displayName;

    UserRole(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
