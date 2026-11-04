package com.afriklonnya.sfe.dev.backend.enums;

/**
 * Étape du circuit maker / checker / certifier d'une facture.
 * <p>
 * Distinct de {@link InvoiceStatus} (état technique MCF) : une facture ne peut être
 * certifiée auprès du MCF que si elle a été validée par un checker distinct du maker.
 */
public enum InvoiceApprovalStatus {

    /** Initiée par le maker, en attente de validation par un checker. */
    PENDING_VALIDATION,

    /** Validée par un checker, en attente de certification par un certifier. */
    VALIDATED,

    /** Rejetée par le checker, renvoyée au maker pour correction. */
    REJECTED
}
