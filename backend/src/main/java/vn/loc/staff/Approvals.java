package vn.loc.staff;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.shared.ApiException;

/** Risky work needs two people: one asks, another one with the right to approve says yes, and only then it happens. */
@Service
public class Approvals {

    record Decision(Approval approval, Map<String, String> result) {
    }

    private static final String SELECT = """
            SELECT a.*, r.full_name AS requested_by_name, d.full_name AS decided_by_name
            FROM approvals a JOIN staff_users r ON r.id = a.requested_by LEFT JOIN staff_users d ON d.id = a.decided_by""";

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final AuditLog audit;
    /** Looked up late, because the handlers themselves ask for approvals. */
    private final ObjectProvider<ApprovalHandler> handlers;

    Approvals(JdbcClient jdbc, JsonMapper json, AuditLog audit, ObjectProvider<ApprovalHandler> handlers) {
        this.jdbc = jdbc;
        this.json = json;
        this.audit = audit;
        this.handlers = handlers;
    }

    /** A target can wait for one decision at a time. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Approval request(Staff staff, String action, String targetType, UUID targetId, String reason,
            Map<String, String> details) {
        UUID id = UUID.randomUUID();
        int inserted = jdbc.sql("""
                INSERT INTO approvals (id, action, target_type, target_id, details, reason, status, requested_by)
                VALUES (:id, :action, :type, :target, :details::jsonb, :reason, 'PENDING', :staff)
                ON CONFLICT (target_type, target_id) WHERE status = 'PENDING' DO NOTHING""")
                .param("id", id).param("action", action).param("type", targetType).param("target", targetId)
                .param("details", json.writeValueAsString(details)).param("reason", reason).param("staff", staff.id()).update();
        if (inserted == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "approval_pending", "Another request for this is waiting for a decision");
        }
        audit.byStaff(staff, "REQUESTED_" + action, targetType, targetId, reason, null, details);
        return find(id);
    }

    @Transactional
    public Decision approve(Staff staff, UUID id, String note) {
        Approval approval = lockPending(staff, id);
        decide(approval, Approval.Status.APPROVED, staff, note);
        return new Decision(find(id), handler(approval).approved(approval, staff));
    }

    @Transactional
    public Decision reject(Staff staff, UUID id, String note) {
        Approval approval = lockPending(staff, id);
        decide(approval, Approval.Status.REJECTED, staff, note);
        handler(approval).notApproved(approval);
        return new Decision(find(id), Map.of());
    }

    @Transactional
    public Decision withdraw(Staff staff, UUID id) {
        Approval approval = lockPending(id);
        if (!approval.requestedBy().equals(staff.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "not_allowed", "Only the person who asked can withdraw a request");
        }
        decide(approval, Approval.Status.WITHDRAWN, staff, null);
        handler(approval).notApproved(approval);
        return new Decision(find(id), Map.of());
    }

    Approval find(UUID id) {
        return jdbc.sql(SELECT + " WHERE a.id = :id").param("id", id).query(this::map).optional().orElseThrow(Approvals::notFound);
    }

    List<Approval> latest(Approval.Status status, int limit) {
        return jdbc.sql(SELECT + " WHERE a.status = :status ORDER BY a.created_at DESC LIMIT :limit")
                .param("status", status.name()).param("limit", limit).query(this::map).list();
    }

    private Approval lockPending(Staff staff, UUID id) {
        Approval approval = lockPending(id);
        if (approval.requestedBy().equals(staff.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "self_approval", "Someone else has to decide about your own request");
        }
        return approval;
    }

    /** Two approvers may press the button together. The second one waits here and then finds it decided. */
    private Approval lockPending(UUID id) {
        jdbc.sql("SELECT id FROM approvals WHERE id = :id FOR UPDATE").param("id", id).query(UUID.class).optional()
                .orElseThrow(Approvals::notFound);
        Approval approval = find(id);
        if (approval.status() != Approval.Status.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "already_decided", "This request has already been decided");
        }
        return approval;
    }

    private void decide(Approval approval, Approval.Status status, Staff staff, String note) {
        jdbc.sql("""
                UPDATE approvals SET status = :status, decided_by = :staff, decision_note = :note, decided_at = now()
                WHERE id = :id""")
                .param("status", status.name()).param("staff", staff.id()).param("note", note).param("id", approval.id()).update();
        audit.byStaff(staff, status + "_" + approval.action(), approval.targetType(), approval.targetId(), note,
                null, approval.details());
    }

    private ApprovalHandler handler(Approval approval) {
        return handlers.stream().filter(h -> h.actions().contains(approval.action())).findFirst().orElseThrow();
    }

    private Approval map(ResultSet rs, int row) throws SQLException {
        return new Approval(rs.getObject("id", UUID.class), rs.getString("action"), rs.getString("target_type"),
                rs.getObject("target_id", UUID.class), json.readValue(rs.getString("details"), new TypeReference<>() { }),
                rs.getString("reason"), Approval.Status.valueOf(rs.getString("status")),
                rs.getObject("requested_by", UUID.class), rs.getString("requested_by_name"),
                rs.getObject("decided_by", UUID.class), rs.getString("decided_by_name"), rs.getString("decision_note"),
                rs.getObject("created_at", OffsetDateTime.class), rs.getObject("decided_at", OffsetDateTime.class));
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "approval_not_found", "No request has this id");
    }
}
