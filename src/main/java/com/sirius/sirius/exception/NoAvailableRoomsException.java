package com.sirius.sirius.exception;

public class NoAvailableRoomsException extends ConflictException {

    public NoAvailableRoomsException(String message) {
        super(message);
    }
}