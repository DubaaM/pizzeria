package sk.ukf.pizzeria.service;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.OrderView;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.CustomerOrder;
import sk.ukf.pizzeria.entity.OrderStatus;
import sk.ukf.pizzeria.entity.OrderStatusHistory;
import sk.ukf.pizzeria.exception.OrderException;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.repository.CustomerOrderRepository;
import sk.ukf.pizzeria.repository.OrderStatusHistoryRepository;

/** Courier part of an order: READY -> OUT_FOR_DELIVERY -> DELIVERED. */
@Service
@PreAuthorize("hasRole('COURIER') and #courierId == principal.id")
public class DeliveryService {
    private final AppUserRepository users;
    private final CustomerOrderRepository orders;
    private final OrderStatusHistoryRepository history;
    private final DiscountService discounts;

    public DeliveryService(AppUserRepository users, CustomerOrderRepository orders,
                           OrderStatusHistoryRepository history, DiscountService discounts) {
        this.users = users;
        this.orders = orders;
        this.history = history;
        this.discounts = discounts;
    }

    /** Orders that any courier can take over. */
    @Transactional(readOnly = true)
    public List<OrderView> ready(Long courierId) {
        return orders.findByStatusAndCourierIsNullAndDeletedAtIsNullOrderById(OrderStatus.READY).stream()
            .map(order -> OrderView.of(order, List.of())).toList();
    }

    /** Orders that this courier is delivering now. */
    @Transactional(readOnly = true)
    public List<OrderView> mine(Long courierId) {
        return orders.findByStatusAndCourierIdAndDeletedAtIsNullOrderById(OrderStatus.OUT_FOR_DELIVERY, courierId)
            .stream().map(order -> OrderView.of(order, List.of())).toList();
    }

    @Transactional
    public void takeOver(Long courierId, Long orderId) {
        AppUser courier = courier(courierId);
        if (orders.takeOver(orderId, courier) != 1) {
            throw new OrderException("Objednávka nie je pripravená alebo ju už prevzal iný kuriér.");
        }
        history.save(OrderStatusHistory.of(orders.getReferenceById(orderId),
            OrderStatus.READY, OrderStatus.OUT_FOR_DELIVERY, courier));
    }

    /** Only the courier who took the order over can deliver it. The customer gets exactly one code for it. */
    @Transactional
    public void deliver(Long courierId, Long orderId) {
        AppUser courier = courier(courierId);
        CustomerOrder order = orders.findByIdAndCourierIdAndDeletedAtIsNull(orderId, courierId)
            .orElseThrow(DeliveryService::notFound);
        if (orders.deliver(orderId, courierId) != 1) {
            throw new OrderException("Objednávka už nie je na ceste.");
        }
        history.save(OrderStatusHistory.of(order, OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED, courier));
        discounts.issue(order.getUser());
    }

    private AppUser courier(Long courierId) {
        return users.findByIdAndEnabledTrueAndDeletedAtIsNull(courierId).orElseThrow(DeliveryService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
