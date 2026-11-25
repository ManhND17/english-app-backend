package com.example.english_app.service.tutor;

import com.example.english_app.entity.enums.Role;

/** The authenticated caller, passed explicitly because answers run on threads without the security context. */
public record TutorUser(long id, Role role) {

    public boolean student() {
        return role == Role.STUDENT;
    }
}
