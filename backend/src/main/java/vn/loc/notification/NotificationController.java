package vn.loc.notification;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController {

    record Unread(int count) {
    }

    private final Notifications notifications;

    NotificationController(Notifications notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    List<Notifications.View> latest(@AuthenticationPrincipal Jwt user, @RequestParam(required = false) Category category,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit) {
        return notifications.latest(id(user), category, limit);
    }

    @GetMapping("/unread")
    Unread unread(@AuthenticationPrincipal Jwt user) {
        return new Unread(notifications.unread(id(user)));
    }

    @PostMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readAll(@AuthenticationPrincipal Jwt user) {
        notifications.readAll(id(user));
    }

    @GetMapping("/settings")
    Map<Category, Boolean> settings(@AuthenticationPrincipal Jwt user) {
        return notifications.settings(id(user));
    }

    @PutMapping("/settings")
    Map<Category, Boolean> change(@AuthenticationPrincipal Jwt user, @RequestBody @NotEmpty Map<Category, @NotNull Boolean> changes) {
        return notifications.change(id(user), changes);
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
