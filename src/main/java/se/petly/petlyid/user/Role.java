package se.petly.petlyid.user;

/**
 * Logged-in user types. Visitors (people who only scan a tag) have no account.
 * Hierarchy: visitor (no account) < OWNER < ADMIN
 */
public enum Role {
    /** Can edit only their own pets. */
    OWNER,
    /** Can do everything an owner can, plus manage all tags and users. */
    ADMIN
}
