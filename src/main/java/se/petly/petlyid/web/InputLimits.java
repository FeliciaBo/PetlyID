package se.petly.petlyid.web;

import java.nio.charset.StandardCharsets;

/**
 * The longest text each field accepts. The same numbers are used in three places, so a
 * too-long value is stopped early and never reaches the database as an error:
 *   1. the forms (maxlength="..." in the templates: the browser stops typing there),
 *   2. the server (@Size on the form classes, and the checks in the controllers, because
 *      anyone can send a request without using our forms),
 *   3. the database columns (varchar(...) in the Flyway files).
 * If you change a number here, change the template and, for a database field, add a
 * Flyway file that changes the column.
 */
public final class InputLimits {

    private InputLimits() {
    }

    /** app_user.email, pet.contact_email and login_attempt.email are varchar(255). */
    public static final int EMAIL = 255;

    public static final int PASSWORD_MIN = 10;
    /**
     * New passwords. Passwords are stored as bcrypt hashes, and bcrypt only reads the first
     * 72 bytes: Spring Security refuses anything longer (it used to crash registration with
     * an error page). 64 characters fits in 72 bytes unless the password has many å/ä/ö or
     * emoji, which {@link #passwordTooLong} catches.
     */
    public static final int PASSWORD_MAX = 64;
    /** Passwords people type to log in or confirm (they may have been set under an older, higher limit). */
    public static final int CURRENT_PASSWORD_MAX = 100;
    private static final int BCRYPT_MAX_BYTES = 72;

    /** pet.pet_name, pet.breed and pet.contact_name are varchar(100). */
    public static final int PET_NAME = 100;
    public static final int BREED = 100;
    public static final int CONTACT_NAME = 100;
    /** pet.contact_phone is varchar(50). */
    public static final int PHONE = 50;
    /** pet.contact_address is varchar(300). */
    public static final int ADDRESS = 300;
    /** pet.description is varchar(2000). */
    public static final int DESCRIPTION = 2000;
    /** pet.code is varchar(32) (generated codes are 8 characters). */
    public static final int TAG_CODE = 32;

    /** True if bcrypt can't store this new password (over 64 characters or over 72 bytes). */
    public static boolean passwordTooLong(String password) {
        return password != null && (password.length() > PASSWORD_MAX
                || password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES);
    }

    /** Cuts a value to at most max characters (null stays null). */
    public static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
