package com.afriklonnya.sfe.dev.backend.services.v1;

public class LicenseRequiredException extends RuntimeException {

    public LicenseRequiredException(String message) {
        super(message);
    }
}
