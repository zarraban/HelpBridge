package com.example.help_bridge.users.donor.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class DuplicateDonorException extends ResponseStatusException {

    public static final String MESSAGE = "Донор із таким email уже є в цьому зборі";

    public DuplicateDonorException() {
        super(HttpStatus.CONFLICT, MESSAGE);
    }
}
