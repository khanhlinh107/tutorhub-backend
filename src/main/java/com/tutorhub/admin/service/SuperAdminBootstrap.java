package com.tutorhub.admin.service;

import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.auth.service.PasswordService;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Creates the first SUPER_ADMIN from environment variables. Does nothing when they are empty or the user exists. */
@Component
public class SuperAdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminBootstrap.class);

    private final UserRepository users;
    private final PasswordService passwords;
    private final String email;
    private final String password;

    public SuperAdminBootstrap(UserRepository users, PasswordService passwords,
            @Value("${app.admin.email:}") String email, @Value("${app.admin.password:}") String password) {
        this.users = users;
        this.passwords = passwords;
        this.email = email.strip().toLowerCase(Locale.ROOT);
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isEmpty() || password.isEmpty() || users.existsByEmail(email)) {
            return;
        }
        users.save(User.superAdmin(email, passwords.encode(password), "TutorHub Admin"));
        log.info("Created the SUPER_ADMIN account from APP_ADMIN_EMAIL");
    }
}
