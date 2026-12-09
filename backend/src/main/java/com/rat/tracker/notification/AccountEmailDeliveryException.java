package com.rat.tracker.notification;

public class AccountEmailDeliveryException extends RuntimeException {

    public AccountEmailDeliveryException(String message) {
        super(message);
    }

    public AccountEmailDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
