package se.petly.petlyid.security;

import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/**
 * Login rate limiting per email: at most 5 attempts within 15 minutes. Further attempts
 * are refused, with the same "wrong email or password" as a wrong password, until older
 * attempts are more than 15 minutes old. A successful login starts over.
 *
 * Counted in the database, so it holds with several app instances. The attempt is saved
 * (and committed) BEFORE it is counted: when many attempts arrive at once, each one
 * counts at least every attempt saved before it, so no more than 5 can get through.
 * That's why the methods below are deliberately not @Transactional.
 *
 * Attempts for emails that have no account are counted the same way, so the behaviour
 * never reveals whether an account exists.
 */
@Service
public class LoginAttemptService {

    static final int MAX_ATTEMPTS = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final LoginAttemptRepository attempts;

    public LoginAttemptService(LoginAttemptRepository attempts) {
        this.attempts = attempts;
    }

    static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    /** Records an attempt for this email; returns false if it is over the limit and must be refused. */
    public boolean tryAttempt(String email) {
        String key = normalize(email);
        Instant now = Instant.now();
        Instant windowStart = now.minus(WINDOW);
        attempts.deleteOlderThan(windowStart); // housekeeping, keeps the table small
        attempts.saveAndFlush(new LoginAttempt(key, now));
        return attempts.countByEmailAndAttemptedAtAfter(key, windowStart) <= MAX_ATTEMPTS;
    }

    /** Clears the count for this email, e.g. when an admin has reset the password. */
    public void clear(String email) {
        attempts.deleteByEmail(normalize(email));
    }

    /** A successful login clears the count for that email. */
    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) {
        attempts.deleteByEmail(normalize(event.getAuthentication().getName()));
    }
}
