package sk.ukf.pizzeria.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Objects;
import sk.ukf.pizzeria.security.EmailNormalizer;
import sk.ukf.pizzeria.validation.StrongPassword;

public class RegistrationForm {
    @NotBlank(message = "Zadajte meno.")
    @Size(max = 80, message = "Meno môže mať najviac 80 znakov.")
    private String firstName;

    @NotBlank(message = "Zadajte priezvisko.")
    @Size(max = 80, message = "Priezvisko môže mať najviac 80 znakov.")
    private String lastName;

    @NotBlank(message = "Zadajte e-mail.")
    @Email(message = "Zadajte platnú e-mailovú adresu.")
    @Size(max = 255, message = "E-mail môže mať najviac 255 znakov.")
    private String email;

    @StrongPassword
    private String password;

    @NotBlank(message = "Potvrďte heslo.")
    private String passwordConfirmation;

    @AssertTrue(message = "Heslá sa nezhodujú.")
    public boolean isPasswordConfirmed() {
        return Objects.equals(password, passwordConfirmation);
    }

    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName == null ? null : firstName.strip(); }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName == null ? null : lastName.strip(); }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = EmailNormalizer.normalize(email); }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getPasswordConfirmation() { return passwordConfirmation; }
    public void setPasswordConfirmation(String passwordConfirmation) { this.passwordConfirmation = passwordConfirmation; }
}
