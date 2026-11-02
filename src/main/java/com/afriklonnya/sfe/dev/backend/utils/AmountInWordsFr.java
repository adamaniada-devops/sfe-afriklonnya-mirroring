package com.afriklonnya.sfe.dev.backend.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Conversion d'un montant FCFA en lettres (spec SFE §3.t : « Montant total en lettres »).
 * Les centimes sont arrondis à l'unité, usage courant pour le FCFA.
 */
public final class AmountInWordsFr {

    private static final String[] UNITS = {
            "zéro", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf",
            "dix", "onze", "douze", "treize", "quatorze", "quinze", "seize", "dix-sept", "dix-huit", "dix-neuf"};
    private static final String[] TENS = {
            "", "", "vingt", "trente", "quarante", "cinquante", "soixante"};

    private AmountInWordsFr() {}

    /** Ex. 20 500 → « Vingt mille cinq cents francs CFA ». */
    public static String toWords(BigDecimal amount) {
        if (amount == null) {
            return "";
        }
        long value = amount.setScale(0, RoundingMode.HALF_UP).longValueExact();
        if (value < 0) {
            return "Moins " + toWords(BigDecimal.valueOf(-value));
        }
        String words = longToWords(value);
        String unit = value == 1 ? " franc CFA" : " francs CFA";
        String sentence = words + unit;
        return Character.toUpperCase(sentence.charAt(0)) + sentence.substring(1);
    }

    private static String longToWords(long n) {
        if (n == 0) {
            return "zéro";
        }
        StringBuilder sb = new StringBuilder();
        long rest = n;
        if (rest >= 1_000_000_000L) {
            long b = rest / 1_000_000_000L;
            sb.append(b == 1 ? "un milliard" : longToWords(b) + " milliards");
            rest %= 1_000_000_000L;
            if (rest > 0) sb.append(' ');
        }
        if (rest >= 1_000_000L) {
            long m = rest / 1_000_000L;
            sb.append(m == 1 ? "un million" : longToWords(m) + " millions");
            rest %= 1_000_000L;
            if (rest > 0) sb.append(' ');
        }
        if (rest >= 1_000L) {
            long k = rest / 1_000L;
            sb.append(k == 1 ? "mille" : under1000(k) + " mille");
            rest %= 1_000L;
            if (rest > 0) sb.append(' ');
        }
        if (rest > 0) {
            sb.append(finalUnder1000(rest));
        }
        return sb.toString();
    }

    /** Dernier segment du nombre : « cent » prend un « s » seulement s'il termine le nombre (deux cents). */
    private static String finalUnder1000(long n) {
        if (n >= 200 && n % 100 == 0) {
            return UNITS[(int) (n / 100)] + " cents";
        }
        return under1000(n);
    }

    private static String under1000(long n) {
        int hundreds = (int) (n / 100);
        int rest = (int) (n % 100);
        if (hundreds == 0) {
            return under100(rest);
        }
        String head = hundreds == 1 ? "cent" : UNITS[hundreds] + " cent";
        if (rest == 0) {
            return head;
        }
        return head + " " + under100(rest);
    }

    private static String under100(int n) {
        if (n < 20) {
            return UNITS[n];
        }
        if (n < 70) {
            int t = n / 10;
            int u = n % 10;
            if (u == 0) return TENS[t];
            if (u == 1) return TENS[t] + " et un";
            return TENS[t] + "-" + UNITS[u];
        }
        if (n < 80) {
            int r = n - 60; // 10..19
            if (r == 11) return "soixante et onze";
            return "soixante-" + UNITS[r];
        }
        int r = n - 80;
        if (r == 0) return "quatre-vingts";
        return "quatre-vingt-" + UNITS[r];
    }
}
