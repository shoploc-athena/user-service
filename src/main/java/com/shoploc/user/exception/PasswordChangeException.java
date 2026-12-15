package com.shoploc.user.exception;

/** The password change is refused (400). The code tells the client why. */
public class PasswordChangeException extends RuntimeException {

    private final String code;

    public PasswordChangeException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
