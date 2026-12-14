package sk.ukf.pizzeria;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import sk.ukf.pizzeria.dto.PasswordChangeForm;
import sk.ukf.pizzeria.dto.RegistrationForm;

class PasswordValidationTests {
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void acceptsUnicodeAndMeasuresCodePointsAndUtf8Bytes() {
        assertTrue(valid("Ábcdef1!"));
        assertTrue(valid("Aa1!" + "é".repeat(34)));
        assertFalse(valid("Aa1!" + "é".repeat(35)));
        assertFalse(valid("Aa1!😀😀😀"));
        assertTrue(valid("Aa1!😀😀😀😀"));
        assertTrue(valid("Aa12345-"));
    }

    @Test
    void appliesSameRulesToBothForms() {
        RegistrationForm registration = new RegistrationForm();
        registration.setPassword("weak");
        PasswordChangeForm change = new PasswordChangeForm();
        change.setNewPassword("weak");
        assertTrue(validator.validateProperty(registration, "password").size() >= 4);
        assertTrue(validator.validateProperty(change, "newPassword").size() >= 4);
    }

    private boolean valid(String value) {
        RegistrationForm form = new RegistrationForm();
        form.setPassword(value);
        return validator.validateProperty(form, "password").isEmpty();
    }
}
