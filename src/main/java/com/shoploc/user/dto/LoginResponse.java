package com.shoploc.user.dto;

/**
 * expiresIn is expressed in seconds.
 * passwordChangeRequired = true: the token only allows POST /api/users/me/password.
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn, boolean passwordChangeRequired) {
}
