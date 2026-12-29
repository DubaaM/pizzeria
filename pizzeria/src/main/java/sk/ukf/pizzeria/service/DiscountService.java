package sk.ukf.pizzeria.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sk.ukf.pizzeria.dto.DiscountOption;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.DiscountCode;
import sk.ukf.pizzeria.exception.OrderException;
import sk.ukf.pizzeria.repository.DiscountCodeRepository;

/** Single-use discount codes. Changes run only inside the transaction of an order (MANDATORY). */
@Service
public class DiscountService {
    private static final byte PERCENT = 10;
    private final DiscountCodeRepository codes;

    public DiscountService(DiscountCodeRepository codes) {
        this.codes = codes;
    }

    /** Unused codes of the customer with the price each of them would give. */
    @PreAuthorize("hasRole('CUSTOMER') and #userId == principal.id")
    @Transactional(readOnly = true)
    public List<DiscountOption> options(Long userId, BigDecimal subtotal) {
        return codes.findByUserIdAndUsedFalseOrderById(userId).stream().map(code -> {
            BigDecimal amount = amount(subtotal, code);
            return new DiscountOption(code.getCode(), code.getPercent(), amount, subtotal.subtract(amount));
        }).toList();
    }

    /** The conditional UPDATE lets only one order take the code, and only an order of its owner. */
    @PreAuthorize("hasRole('CUSTOMER') and #userId == principal.id")
    @Transactional(propagation = Propagation.MANDATORY)
    public DiscountCode redeem(Long userId, String code) {
        if (codes.markUsed(code, userId) != 1) {
            throw new OrderException("Zľavový kód nie je platný alebo už bol použitý.");
        }
        return codes.findByCodeAndUserId(code, userId).orElseThrow();
    }

    @PreAuthorize("hasRole('CUSTOMER') and #userId == principal.id")
    @Transactional(propagation = Propagation.MANDATORY)
    public void release(Long userId, Long codeId) {
        codes.markUnused(codeId, userId);
    }

    @PreAuthorize("hasRole('COURIER')")
    @Transactional(propagation = Propagation.MANDATORY)
    public void issue(AppUser owner) {
        DiscountCode code = new DiscountCode();
        code.setCode("ZLAVA10-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT));
        code.setPercent(PERCENT);
        code.setUser(owner);
        codes.save(code);
    }

    static BigDecimal amount(BigDecimal subtotal, DiscountCode code) {
        return subtotal.multiply(BigDecimal.valueOf(code.getPercent()))
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }
}
