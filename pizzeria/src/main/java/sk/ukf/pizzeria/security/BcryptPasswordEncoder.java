package sk.ukf.pizzeria.security;

import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

public class BcryptPasswordEncoder implements PasswordEncoder {
    private final BCryptPasswordEncoder delegate = new BCryptPasswordEncoder();

    public static boolean withinLimit(CharSequence password) {
        return password != null && password.toString().getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    @Override
    public String encode(CharSequence rawPassword) {
        if (!withinLimit(rawPassword)) {
            throw new IllegalArgumentException("Password exceeds BCrypt's 72-byte limit");
        }
        return delegate.encode(rawPassword);
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        return withinLimit(rawPassword) && delegate.matches(rawPassword, encodedPassword);
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        return delegate.upgradeEncoding(encodedPassword);
    }
}
