package com.example.ems.gateway.corba;

public class SessionUnavailableException extends RuntimeException {
    public SessionUnavailableException(String message) {
        super(message);
    }
    public SessionUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
