package vn.loc.staff;

import com.fasterxml.jackson.annotation.JsonRawValue;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.shared.Correlation;

/**
 * Who did what, and how it looked before and after. A line is saved together with the change it describes. Never put a
 * PIN, password, code or key into it.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class AuditLog {

    record Line(long id, String actorType, UUID actorId, String actorName, String role, String action, String targetType,
            String targetId, String reason, @JsonRawValue String before, @JsonRawValue String after, String ip,
            String correlationId, OffsetDateTime createdAt) {
    }

    private final JdbcClient jdbc;
    private final JsonMapper json;

    AuditLog(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void byStaff(Staff staff, String action, String targetType, Object targetId, String reason, Object before,
            Object after) {
        insert("STAFF", staff.id(), staff.role().name(), action, targetType, targetId, reason, before, after);
    }

    public void byCustomer(UUID userId, String action, String targetType, Object targetId, Object before, Object after) {
        insert("CUSTOMER", userId, null, action, targetType, targetId, null, before, after);
    }

    public void bySystem(String action, String targetType, Object targetId, String reason, Object before, Object after) {
        insert("SYSTEM", null, null, action, targetType, targetId, reason, before, after);
    }

    @Transactional(readOnly = true)
    List<Line> latest(List<String> actions, String targetType, String targetId, UUID actorId, long beforeId, int limit) {
        return jdbc.sql("""
                SELECT a.id, a.actor_type, a.actor_id, s.full_name AS actor_name, a.role, a.action, a.target_type, a.target_id,
                    a.reason, a.before::text AS before, a.after::text AS after, a.ip, a.correlation_id, a.created_at
                FROM audit_logs a LEFT JOIN staff_users s ON a.actor_type = 'STAFF' AND s.id = a.actor_id
                WHERE a.id < :before AND (:type::text IS NULL OR a.target_type = :type)
                    AND (:target::text IS NULL OR a.target_id = :target) AND (:actor::uuid IS NULL OR a.actor_id = :actor)
                    AND (cardinality(:actions::text[]) = 0 OR a.action = ANY(:actions))
                ORDER BY a.id DESC LIMIT :limit""")
                .param("before", beforeId).param("type", targetType).param("target", targetId).param("actor", actorId)
                .param("actions", actions.toArray(String[]::new)).param("limit", limit).query(Line.class).list();
    }

    private void insert(String actorType, UUID actorId, String role, String action, String targetType, Object targetId,
            String reason, Object before, Object after) {
        jdbc.sql("""
                INSERT INTO audit_logs (actor_type, actor_id, role, action, target_type, target_id, reason, before, after, ip,
                    correlation_id)
                VALUES (:actorType, :actor, :role, :action, :type, :target, :reason, :before::jsonb, :after::jsonb, :ip,
                    :correlation)""")
                .param("actorType", actorType).param("actor", actorId).param("role", role).param("action", action)
                .param("type", targetType).param("target", targetId == null ? null : targetId.toString())
                .param("reason", reason).param("before", toJson(before)).param("after", toJson(after))
                .param("ip", clientIp()).param("correlation", Correlation.current()).update();
    }

    private String toJson(Object value) {
        return value == null ? null : json.writeValueAsString(value);
    }

    static String clientIp() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes request
                ? request.getRequest().getRemoteAddr() : null;
    }
}
