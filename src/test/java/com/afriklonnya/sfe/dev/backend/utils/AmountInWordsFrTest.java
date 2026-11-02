package com.afriklonnya.sfe.dev.backend.utils;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Spec SFE §3.t : montant total en lettres. */
class AmountInWordsFrTest {

    @Test
    void cassesFrancaises() {
        assertEquals("Vingt et un francs CFA", AmountInWordsFr.toWords(new BigDecimal("21")));
        assertEquals("Quatre-vingts francs CFA", AmountInWordsFr.toWords(new BigDecimal("80")));
        assertEquals("Quatre-vingt-onze francs CFA", AmountInWordsFr.toWords(new BigDecimal("91")));
        assertEquals("Soixante-dix francs CFA", AmountInWordsFr.toWords(new BigDecimal("70")));
    }

    @Test
    void milliersEtMillions() {
        assertEquals("Mille francs CFA", AmountInWordsFr.toWords(new BigDecimal("1000")));
        assertEquals("Deux mille francs CFA", AmountInWordsFr.toWords(new BigDecimal("2000")));
        assertEquals("Vingt mille cinq cents francs CFA", AmountInWordsFr.toWords(new BigDecimal("20500")));
        assertEquals("Un million deux cent trente-quatre mille cinq cent soixante-sept francs CFA",
                AmountInWordsFr.toWords(new BigDecimal("1234567")));
    }

    @Test
    void unSeulFranc_etArrondi() {
        assertEquals("Un franc CFA", AmountInWordsFr.toWords(new BigDecimal("1")));
        assertEquals("Trois francs CFA", AmountInWordsFr.toWords(new BigDecimal("2.6")));
    }
}
