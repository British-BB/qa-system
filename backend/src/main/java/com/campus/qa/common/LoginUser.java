package com.campus.qa.common;

/** The authenticated caller, resolved from the JWT and the current database row. */
public record LoginUser(Long id, String username, String realName, Role role) {

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isInstructor() {
        return role == Role.INSTRUCTOR;
    }
}
