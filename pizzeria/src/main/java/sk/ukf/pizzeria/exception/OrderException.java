package sk.ukf.pizzeria.exception;

/** An order rule was broken. The message is in Slovak and is shown to the user. */
public class OrderException extends RuntimeException {
    public OrderException(String message) {
        super(message);
    }
}
