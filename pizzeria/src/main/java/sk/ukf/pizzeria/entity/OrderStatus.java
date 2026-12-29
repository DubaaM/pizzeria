package sk.ukf.pizzeria.entity;

public enum OrderStatus {
    NEW("Nová"), PREPARING("Pripravuje sa"), READY("Pripravená"),
    OUT_FOR_DELIVERY("Na ceste"), DELIVERED("Doručená"), CANCELLED("Zrušená");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
