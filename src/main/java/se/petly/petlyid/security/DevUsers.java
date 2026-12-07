package se.petly.petlyid.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import se.petly.petlyid.user.AppUser;
import se.petly.petlyid.user.AppUserRepository;
import se.petly.petlyid.user.Role;

/**
 * Local development only (profile "dev"): creates one owner and one admin to sign in with.
 * Never active on Render, where the "dev" profile isn't set.
 */
@Component
@Profile("dev")
public class DevUsers implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevUsers.class);
    private static final String PASSWORD = "root";

    private final AppUserRepository users;
    private final PasswordEncoder encoder;

    public DevUsers(AppUserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        create("devOwner", Role.OWNER);
        create("devAdmin", Role.ADMIN);
    }

    private void create(String username, Role role) {
        if (users.existsByEmailIgnoreCase(username)) return;
        users.save(new AppUser(username, encoder.encode(PASSWORD), role));
        log.info("Created dev {} account {} / {}", role, username, PASSWORD);
    }
}
