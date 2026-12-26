package vn.loc.weborder;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.notification.Category;
import vn.loc.notification.Notifications;
import vn.loc.paymentgateway.ShopPayments;
import vn.loc.shared.ApiException;
import vn.loc.transaction.Transfers;
import vn.loc.weborder.WebOrder.Kind;
import vn.loc.weborder.WebOrder.Status;

/** Payments prepared on the website and approved in the app. A stolen browser session alone can never move money. */
@Service
class WebOrders {

    private static final Duration TTL = Duration.ofMinutes(5);

    private final WebOrderStore orders;
    private final Transfers transfers;
    private final ShopPayments shopPayments;
    private final Notifications notifications;

    WebOrders(WebOrderStore orders, Transfers transfers, ShopPayments shopPayments, Notifications notifications) {
        this.orders = orders;
        this.transfers = transfers;
        this.shopPayments = shopPayments;
        this.notifications = notifications;
    }

    @Transactional
    public WebOrder transfer(UUID userId, String browser, Transfers.Order order) {
        return save(new WebOrder(UUID.randomUUID(), userId, Kind.TRANSFER, browser, order.toBank(), order.toAccountNo(),
                order.toName(), order.note(), null, null, null, order.money(), Status.WAITING, null, null, null),
                "Duyệt lệnh chuyển từ web");
    }

    @Transactional
    public WebOrder payment(UUID userId, String browser, String paymentId, Integer installments) {
        ShopPayments.Due due = shopPayments.due(paymentId);
        return save(new WebOrder(UUID.randomUUID(), userId, Kind.PAYMENT, browser, null, null, due.shopName(), null, due.orderCode(),
                paymentId, installments, due.money(), Status.WAITING, null, null, null), installments == null ? "Duyệt trả tiền đơn hàng" : "Duyệt mua trả sau");
    }

    /** One order of a kind waits at a time, so the customer never has to guess which one is right. */
    private WebOrder save(WebOrder order, String title) {
        orders.cancelWaiting(order.userId(), order.kind());
        orders.insert(order, TTL);
        notifications.send(order.userId(), Category.SECURITY, "web-order:" + order.id(), title,
                order.money().inVietnamese() + " tới " + order.toName(), "/approve/order/" + order.id());
        return get(order.userId(), order.id());
    }

    List<WebOrder> waiting(UUID userId) {
        return orders.waiting(userId);
    }

    WebOrder get(UUID userId, UUID id) {
        return orders.find(userId, id).orElseThrow(WebOrders::notFound);
    }

    /** The PIN was checked before. The id of the order is the idempotency key, so it is paid once at most. */
    @Transactional
    public WebOrder approve(UUID userId, UUID id) {
        WebOrder order = lockWaiting(userId, id);
        UUID transferId = null;
        if (order.kind() == Kind.TRANSFER) {
            transferId = transfers.send(userId, id.toString(), new Transfers.Order(order.toBank(), order.toAccountNo(),
                    order.toName(), order.money(), order.note()));
        } else {
            shopPayments.pay(order.paymentId(), id.toString(), userId, order.installments());
        }
        orders.close(id, Status.APPROVED, transferId);
        return get(userId, id);
    }

    @Transactional
    public WebOrder close(UUID userId, UUID id, Status status) {
        lockWaiting(userId, id);
        orders.close(id, status, null);
        return get(userId, id);
    }

    private WebOrder lockWaiting(UUID userId, UUID id) {
        WebOrder order = orders.findForUpdate(userId, id).orElseThrow(WebOrders::notFound);
        if (order.status() != Status.WAITING) {
            throw new ApiException(HttpStatus.CONFLICT, "order_not_waiting", "This order is " + order.status());
        }
        return order;
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "order_not_found", "No order has this id");
    }
}
