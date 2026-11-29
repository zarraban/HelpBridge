package com.example.help_bridge.users.accounttoken.exception;

public class InvalidAccountTokenException extends RuntimeException {
    public InvalidAccountTokenException() {
        super("The link is invalid, expired or already used");
    }
}
