package sk.ukf.pizzeria.dto;

import java.math.BigDecimal;

public record DiscountOption(String code, int percent, BigDecimal amount, BigDecimal total) {}
