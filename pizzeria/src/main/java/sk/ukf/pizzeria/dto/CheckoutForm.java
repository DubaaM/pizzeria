package sk.ukf.pizzeria.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class CheckoutForm {
    @NotBlank(message = "Zadajte meno a priezvisko.")
    @Size(max = 160, message = "Meno môže mať najviac 160 znakov.")
    private String name;
    @NotBlank(message = "Zadajte e-mail.")
    @Email(message = "Zadajte platnú e-mailovú adresu.")
    @Size(max = 255, message = "E-mail môže mať najviac 255 znakov.")
    private String email;
    @NotBlank(message = "Zadajte telefón.")
    @Size(max = 30, message = "Telefón môže mať najviac 30 znakov.")
    private String phone;
    @NotBlank(message = "Zadajte ulicu a číslo.")
    @Size(max = 150, message = "Ulica môže mať najviac 150 znakov.")
    private String street;
    @NotBlank(message = "Zadajte mesto.")
    @Size(max = 100, message = "Mesto môže mať najviac 100 znakov.")
    private String city;
    @NotBlank(message = "Zadajte PSČ.")
    @Size(max = 10, message = "PSČ môže mať najviac 10 znakov.")
    private String postalCode;
    @Size(max = 500, message = "Poznámka môže mať najviac 500 znakov.")
    private String note;
    @NotBlank(message = "Formulár už nie je platný. Otvorte ho znova z košíka.")
    @Pattern(regexp = "^([0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12})?$",
        message = "Formulár už nie je platný. Otvorte ho znova z košíka.")
    private String checkoutToken;
    /** The cart the customer saw. Only compared with the current cart, see CartView.snapshot(). */
    private String confirmedCart;
    /** Optional. Only the code comes from the client, the discount is calculated on the server. */
    private String discountCode;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getStreet() { return street; }
    public void setStreet(String street) { this.street = street; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getPostalCode() { return postalCode; }
    public void setPostalCode(String postalCode) { this.postalCode = postalCode; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public String getCheckoutToken() { return checkoutToken; }
    public void setCheckoutToken(String checkoutToken) { this.checkoutToken = checkoutToken; }
    public String getConfirmedCart() { return confirmedCart; }
    public void setConfirmedCart(String confirmedCart) { this.confirmedCart = confirmedCart; }
    public String getDiscountCode() { return discountCode; }
    public void setDiscountCode(String discountCode) { this.discountCode = discountCode; }
}
