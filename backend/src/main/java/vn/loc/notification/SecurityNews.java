package vn.loc.notification;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import vn.loc.identity.NewDeviceSignedIn;
import vn.loc.identity.WebSignInRequested;

@Component
class SecurityNews {

    private final Notifications notifications;

    SecurityNews(Notifications notifications) {
        this.notifications = notifications;
    }

    @EventListener
    void on(NewDeviceSignedIn event) {
        notifications.send(event.userId(), Category.SECURITY, "sign-in:" + event.signInId(), "Đăng nhập từ thiết bị lạ",
                named(event.device()) + ". Bấm để kiểm tra", "/security/sign-ins/" + event.signInId());
    }

    @EventListener
    void on(WebSignInRequested event) {
        notifications.send(event.userId(), Category.SECURITY, "web-sign-in:" + event.requestId(), "Có trình duyệt xin đăng nhập",
                named(event.browser()), "/approve/sign-in/" + event.requestId());
    }

    private static String named(String device) {
        return device == null ? "Thiết bị không rõ tên" : device;
    }
}
