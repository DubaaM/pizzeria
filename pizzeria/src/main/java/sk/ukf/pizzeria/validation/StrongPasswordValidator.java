package sk.ukf.pizzeria.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.nio.charset.StandardCharsets;

public class StrongPasswordValidator implements ConstraintValidator<StrongPassword, String> {
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        String password = value == null ? "" : value;
        boolean valid = true;
        context.disableDefaultConstraintViolation();
        valid &= check(context, password.codePointCount(0, password.length()) >= 8, "Heslo musí mať aspoň 8 znakov.");
        valid &= check(context, password.getBytes(StandardCharsets.UTF_8).length <= 72, "Heslo môže mať najviac 72 bajtov v kódovaní UTF-8.");
        valid &= check(context, password.codePoints().anyMatch(Character::isUpperCase), "Heslo musí obsahovať veľké písmeno.");
        valid &= check(context, password.codePoints().anyMatch(Character::isLowerCase), "Heslo musí obsahovať malé písmeno.");
        valid &= check(context, password.codePoints().anyMatch(Character::isDigit), "Heslo musí obsahovať číslicu.");
        valid &= check(context, password.codePoints().anyMatch(StrongPasswordValidator::isSymbol), "Heslo musí obsahovať symbol.");
        return valid;
    }

    private static boolean isSymbol(int codePoint) {
        int type = Character.getType(codePoint);
        return (type >= Character.DASH_PUNCTUATION && type <= Character.OTHER_PUNCTUATION)
            || (type >= Character.MATH_SYMBOL && type <= Character.OTHER_SYMBOL)
            || type == Character.INITIAL_QUOTE_PUNCTUATION || type == Character.FINAL_QUOTE_PUNCTUATION;
    }

    private boolean check(ConstraintValidatorContext context, boolean condition, String message) {
        if (!condition) {
            context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
        }
        return condition;
    }
}
