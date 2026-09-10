package com.closetmuse.model;
import java.util.Map;
/** Authenticated domain identity. Password hashes never enter API responses. */
public record User(long id, String name, String email, String role, boolean active) {
    public static User from(Map<String,Object> row) {
        return new User(((Number)row.get("id")).longValue(), (String)row.get("name"), (String)row.get("email"), (String)row.get("role"), Boolean.TRUE.equals(row.get("active")));
    }
}
