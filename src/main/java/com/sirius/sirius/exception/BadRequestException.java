package com.sirius.sirius.exception;

public class BadRequestException extends ValidationException {

    public BadRequestException(String message) {
        super(message);
    }
}