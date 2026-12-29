package com.tutorhub.support;

import com.tutorhub.email.EmailMessage;
import com.tutorhub.email.EmailSender;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Captures emails instead of sending them (delivery is asynchronous, so reading waits briefly) and uses the
 * cheapest BCrypt cost, because these tests create many accounts. Production keeps the default cost.
 */
@TestConfiguration
public class TestSupportConfig {

    @Bean
    @Primary
    public Inbox inbox() {
        return new Inbox();
    }

    @Bean
    @Primary
    public PasswordEncoder fastPasswordEncoder() {
        return new BCryptPasswordEncoder(4);
    }

    public static class Inbox implements EmailSender {

        private final List<EmailMessage> messages = new CopyOnWriteArrayList<>();

        @Override
        public void send(EmailMessage message) {
            messages.add(message);
        }

        public long count(String to) {
            return messages.stream().filter(m -> m.to().equals(to)).count();
        }

        /** Returns the token from the {@code n}-th email (1-based) with a link sent to this address. */
        public String token(String to, int n) {
            return await(to, "#token=", n).split("#token=")[1].split("\\s")[0];
        }

        /** Number of emails with a link that already arrived. */
        public int links(String to) {
            return find(to, "#token=").size();
        }

        /** Waits for the {@code n}-th email (1-based) to this address that contains the text; returns its body. */
        public String await(String to, String text, int n) {
            Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
            while (Instant.now().isBefore(deadline)) {
                List<String> found = find(to, text);
                if (found.size() >= n) {
                    return found.get(n - 1);
                }
                try {
                    Thread.sleep(20);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
            }
            throw new AssertionError("Email #" + n + " to " + to + " with '" + text + "' did not arrive");
        }

        private List<String> find(String to, String text) {
            return messages.stream().filter(m -> m.to().equals(to)).map(EmailMessage::body)
                    .filter(body -> body.contains(text)).toList();
        }
    }
}
