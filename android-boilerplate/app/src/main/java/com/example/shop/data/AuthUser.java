package com.example.shop.data;

import org.json.JSONObject;

/** Public account identity; never contains a bearer token. */
public final class AuthUser {
    public final long id;
    public final String email;
    public AuthUser(long id,String email){this.id=id;this.email=email;}
    public static AuthUser from(JSONObject value) throws Exception {
        if(value==null||!(value.opt("id") instanceof Number)||!(value.opt("email") instanceof String))throw new IllegalStateException("Invalid account response");
        Object raw=value.get("id");
        if(!(raw instanceof Integer||raw instanceof Long))throw new IllegalStateException("Invalid account response");
        long id=((Number)raw).longValue();
        String email=value.getString("email");
        if(id<=0||id>9007199254740991L||email.length()>254||!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))throw new IllegalStateException("Invalid account response");
        return new AuthUser(id,email);
    }
}
