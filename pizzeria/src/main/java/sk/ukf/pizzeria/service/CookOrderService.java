package sk.ukf.pizzeria.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sk.ukf.pizzeria.dto.CookOrderView;
import sk.ukf.pizzeria.entity.AppUser;
import sk.ukf.pizzeria.entity.CustomerOrder;
import sk.ukf.pizzeria.entity.OrderItem;
import sk.ukf.pizzeria.entity.OrderStatus;
import sk.ukf.pizzeria.entity.OrderStatusHistory;
import sk.ukf.pizzeria.exception.OrderException;
import sk.ukf.pizzeria.repository.AppUserRepository;
import sk.ukf.pizzeria.repository.CustomerOrderRepository;
import sk.ukf.pizzeria.repository.OrderItemRepository;
import sk.ukf.pizzeria.repository.OrderStatusHistoryRepository;

/** Kitchen part of an order: NEW -> PREPARING -> READY. */
@Service
@PreAuthorize("hasRole('COOK') and #cookId == principal.id")
public class CookOrderService {
    private final AppUserRepository users;
    private final CustomerOrderRepository orders;
    private final OrderItemRepository orderItems;
    private final OrderStatusHistoryRepository history;

    public CookOrderService(AppUserRepository users, CustomerOrderRepository orders,
                            OrderItemRepository orderItems, OrderStatusHistoryRepository history) {
        this.users = users;
        this.orders = orders;
        this.orderItems = orderItems;
        this.history = history;
    }

    @Transactional(readOnly = true)
    public CookOrderView.Board board(Long cookId) {
        List<CustomerOrder> available = orders.findByStatusAndCookIsNullAndDeletedAtIsNullOrderById(OrderStatus.NEW);
        List<CustomerOrder> mine = orders.findByStatusAndCookIdAndDeletedAtIsNullOrderById(OrderStatus.PREPARING, cookId);
        List<Long> ids = Stream.concat(available.stream(), mine.stream()).map(CustomerOrder::getId).toList();
        Map<Long, List<OrderItem>> items = orderItems.findByOrderIdInOrderById(ids).stream()
            .collect(Collectors.groupingBy(item -> item.getOrder().getId()));
        return new CookOrderView.Board(views(available, items), views(mine, items));
    }

    @Transactional
    public void takeOver(Long cookId, Long orderId) {
        AppUser cook = cook(cookId);
        if (orders.startPreparing(orderId, cook) != 1) {
            throw new OrderException("Objednávka už nie je nová alebo ju už prevzal iný kuchár.");
        }
        history.save(OrderStatusHistory.of(orders.getReferenceById(orderId),
            OrderStatus.NEW, OrderStatus.PREPARING, cook));
    }

    /** Only the cook who took the order over can finish it. */
    @Transactional
    public void markReady(Long cookId, Long orderId) {
        AppUser cook = cook(cookId);
        CustomerOrder order = orders.findByIdAndCookIdAndDeletedAtIsNull(orderId, cookId)
            .orElseThrow(CookOrderService::notFound);
        if (orders.markReady(orderId, cookId) != 1) {
            throw new OrderException("Objednávka sa už nepripravuje.");
        }
        history.save(OrderStatusHistory.of(order, OrderStatus.PREPARING, OrderStatus.READY, cook));
    }

    private static List<CookOrderView> views(List<CustomerOrder> orders, Map<Long, List<OrderItem>> items) {
        return orders.stream()
            .map(order -> CookOrderView.of(order, items.getOrDefault(order.getId(), List.of()))).toList();
    }

    private AppUser cook(Long cookId) {
        return users.findByIdAndEnabledTrueAndDeletedAtIsNull(cookId).orElseThrow(CookOrderService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
