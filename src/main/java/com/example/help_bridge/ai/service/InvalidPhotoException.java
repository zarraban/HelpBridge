package com.example.help_bridge.ai.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class InvalidPhotoException extends ResponseStatusException {
    public InvalidPhotoException(HttpStatus status, String message) {
        super(status, message);
    }
}
