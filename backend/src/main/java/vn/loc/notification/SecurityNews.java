package vn.loc.notification;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import vn.loc.identity.NewDeviceSignedIn;
import vn.loc.identity.WebSignInRequested;
import vn.loc.kyc.IdentityDecided;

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

    @EventListener
    void on(IdentityDecided event) {
        String title = switch (event.status()) {
            case APPROVED -> "Đã định danh xong";
            case IN_REVIEW -> "Lộc đang xem hồ sơ của bạn";
            case RETAKE -> "Cần chụp lại CCCD";
            case REJECTED -> "Hồ sơ định danh bị từ chối";
        };
        notifications.send(event.userId(), Category.SECURITY, "identity:" + event.checkId() + ":" + event.status(), title,
                "Bấm để xem hồ sơ của bạn", "/profile");
    }

    private static String named(String device) {
        return device == null ? "Thiết bị không rõ tên" : device;
    }
}
