package io.github.hps03.seatlock.locking;

public class LockServiceUnavailableException extends RuntimeException {
    LockServiceUnavailableException() {}

    LockServiceUnavailableException(Throwable cause) {
        super(cause);
    }
}
