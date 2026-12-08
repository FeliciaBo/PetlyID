package se.petly.petlyid.user;

import java.security.SecureRandom;

/**
 * Temporary passwords set by an admin reset, e.g. "k7mp-x3qa-r9tw": 12 random characters
 * (about 60 bits) in groups of 4, easy to read out or type. Letters and digits that look
 * alike (0/o, 1/l/i) are left out.
 */
public final class TemporaryPasswords {

    private static final String ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private TemporaryPasswords() {
    }

    public static String generate() {
        StringBuilder sb = new StringBuilder(14);
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) {
                sb.append('-');
            }
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
