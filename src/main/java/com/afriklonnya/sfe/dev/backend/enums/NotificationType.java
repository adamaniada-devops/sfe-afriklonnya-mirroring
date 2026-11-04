package com.afriklonnya.sfe.dev.backend.enums;

/**
 * Types de notifications temps réel et persistées.
 */
public enum NotificationType {
    INVOICE_PENDING_VALIDATION,
    INVOICE_PENDING_CERTIFICATION,
    INVOICE_REJECTED,
    INVOICE_CERTIFIED,
    LICENSE_EXPIRING,
    LICENSE_EXPIRES_TODAY,
    LICENSE_EXPIRED
}
