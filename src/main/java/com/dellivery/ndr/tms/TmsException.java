package com.dellivery.ndr.tms;

/** status is 0 when no response arrived. retryable means the outcome may still be unknown. */
public class TmsException extends RuntimeException {
    private final int status;
    private final boolean retryable;

    public TmsException(int status, boolean retryable, String message) {
        super(message);
        this.status = status;
        this.retryable = retryable;
    }

    public int status() { return status; }
    public boolean retryable() { return retryable; }
}
