package com.example.english_app.entity.enums;

/** Why a store order was paid: a first purchase, a renewal of the same plan, or a switch to another plan. */
public enum StoreOrderKind {
    NEW,
    RENEWAL,
    UPGRADE,
    DOWNGRADE
}
