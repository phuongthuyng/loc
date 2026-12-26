package vn.loc.notification;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.shared.ApiException;

/** What the customer finds behind the bell in the app. */
@Service
public class Notifications {

    record View(UUID id, Category category, String title, String body, String link, OffsetDateTime createdAt, boolean read) {
    }

    private final JdbcClient jdbc;

    Notifications(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * @param source names what happened. The same source reaches the customer once, however often this is called.
     * @param link   the screen of the app that shows more, or null
     */
    @Transactional
    public void send(UUID userId, Category category, String source, String title, String body, String link) {
        jdbc.sql("""
                INSERT INTO notifications (id, user_id, category, source, title, body, link)
                SELECT :id, :user, :category, :source, :title, :body, :link
                WHERE NOT EXISTS (SELECT 1 FROM muted_notifications WHERE user_id = :user AND category = :category)
                ON CONFLICT (user_id, source) DO NOTHING""")
                .param("id", UUID.randomUUID()).param("user", userId).param("category", category.name()).param("source", source)
                .param("title", title).param("body", body).param("link", link).update();
    }

    List<View> latest(UUID userId, Category category, int limit) {
        return jdbc.sql("""
                SELECT id, category, title, body, link, created_at, read_at IS NOT NULL AS read FROM notifications
                WHERE user_id = :user AND (:category::text IS NULL OR category = :category)
                ORDER BY created_at DESC, id LIMIT :limit""")
                .param("user", userId).param("category", category == null ? null : category.name()).param("limit", limit)
                .query(View.class).list();
    }

    int unread(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM notifications WHERE user_id = :user AND read_at IS NULL").param("user", userId)
                .query(Integer.class).single();
    }

    @Transactional
    public void readAll(UUID userId) {
        jdbc.sql("UPDATE notifications SET read_at = now() WHERE user_id = :user AND read_at IS NULL").param("user", userId).update();
    }

    @Transactional(readOnly = true)
    public Map<Category, Boolean> settings(UUID userId) {
        List<Category> muted = jdbc.sql("SELECT category FROM muted_notifications WHERE user_id = :user").param("user", userId)
                .query(Category.class).list();
        Map<Category, Boolean> settings = new EnumMap<>(Category.class);
        Arrays.stream(Category.values()).filter(Category::canBeMuted).forEach(c -> settings.put(c, !muted.contains(c)));
        return settings;
    }

    /** Categories that are not mentioned stay as they are. */
    @Transactional
    public Map<Category, Boolean> change(UUID userId, Map<Category, Boolean> changes) {
        changes.forEach((category, on) -> {
            if (!category.canBeMuted()) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "notification_required", category + " cannot be turned off");
            }
            jdbc.sql(on ? "DELETE FROM muted_notifications WHERE user_id = :user AND category = :category"
                    : "INSERT INTO muted_notifications (user_id, category) VALUES (:user, :category) ON CONFLICT DO NOTHING")
                    .param("user", userId).param("category", category.name()).update();
        });
        return settings(userId);
    }
}
