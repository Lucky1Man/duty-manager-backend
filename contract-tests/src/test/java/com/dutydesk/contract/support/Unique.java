package com.dutydesk.contract.support;

import java.util.UUID;

/** Unique, valid values so tests never collide with each other or with existing data. */
public final class Unique {

    private Unique() {
    }

    public static String token() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    public static String name(String prefix) {
        return "CT " + prefix + " " + token();
    }

    public static String email() {
        return "ct-" + token() + "@contract.test";
    }
}
