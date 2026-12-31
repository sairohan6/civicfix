package com.civicfix.identity.domain;

import com.civicfix.identity.data.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes the first super admin, who then appoints everyone else. The person registers like any citizen,
 * so only they ever know the password. Whoever runs the server names that account in FIRST_ADMIN_EMAIL
 * and restarts. Once a super admin exists, the setting does nothing.
 */
@Component
public class FirstAdmin implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstAdmin.class);

    private final AppUserRepository users;
    private final String email;

    FirstAdmin(AppUserRepository users, @Value("${civicfix.first-admin-email}") String email) {
        this.users = users;
        this.email = email;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        promote(email);
    }

    @Transactional
    public boolean promote(String address) {
        if (address.isBlank()) {
            return false;
        }
        if (users.promoteFirstSuperAdmin(address.strip()) == 1) {
            log.info("The account named in FIRST_ADMIN_EMAIL is now the super admin");
            return true;
        }
        if (users.existsByRole(Role.SUPER_ADMIN)) {
            log.info("FIRST_ADMIN_EMAIL is ignored, because a super admin already exists");
        } else {
            log.warn("FIRST_ADMIN_EMAIL names no account. Register it in the app first, then restart");
        }
        return false;
    }
}
