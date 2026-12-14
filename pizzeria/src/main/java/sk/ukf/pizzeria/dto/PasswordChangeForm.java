package sk.ukf.pizzeria.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import java.util.Objects;
import sk.ukf.pizzeria.validation.StrongPassword;

public class PasswordChangeForm {
    @NotBlank(message = "Zadajte súčasné heslo.")
    private String oldPassword;
    @StrongPassword
    private String newPassword;
    @NotBlank(message = "Potvrďte nové heslo.")
    private String passwordConfirmation;

    @AssertTrue(message = "Heslá sa nezhodujú.")
    public boolean isPasswordConfirmed() {
        return Objects.equals(newPassword, passwordConfirmation);
    }

    public String getOldPassword() { return oldPassword; }
    public void setOldPassword(String value) { oldPassword = value; }
    public String getNewPassword() { return newPassword; }
    public void setNewPassword(String value) { newPassword = value; }
    public String getPasswordConfirmation() { return passwordConfirmation; }
    public void setPasswordConfirmation(String value) { passwordConfirmation = value; }
}
