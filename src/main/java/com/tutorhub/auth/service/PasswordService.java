package com.tutorhub.auth.service;

import com.tutorhub.common.exception.ApiException;
import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class PasswordService {

    /** BCrypt reads at most 72 bytes; Vietnamese letters can take 2-3 bytes each. */
    private static final int MAX_BYTES = 72;

    private final PasswordEncoder encoder;
    private final String dummyHash;

    public PasswordService(PasswordEncoder encoder) {
        this.encoder = encoder;
        this.dummyHash = encoder.encode("unused-password");
    }

    public String encode(String password) {
        if (tooLong(password)) {
            throw ApiException.badRequest("PASSWORD_TOO_LONG", "Password must be at most 72 bytes");
        }
        return encoder.encode(password);
    }

    /** Pass a null hash for unknown accounts: the work is the same, so timing does not reveal them. */
    public boolean matches(String password, String hash) {
        boolean matched = encoder.matches(tooLong(password) ? "" : password, hash == null ? dummyHash : hash);
        return matched && hash != null && !tooLong(password);
    }

    private static boolean tooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES;
    }
}
