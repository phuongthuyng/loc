package vn.loc.staff;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/staff/audit-logs")
class AuditController {

    private final StaffAccess access;
    private final AuditLog audit;

    AuditController(StaffAccess access, AuditLog audit) {
        this.access = access;
        this.audit = audit;
    }

    @GetMapping
    List<AuditLog.Line> latest(@AuthenticationPrincipal Staff staff,
            @RequestParam(defaultValue = "") List<String> action, @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,            @RequestParam(required = false) UUID actorId, @RequestParam(defaultValue = "" + Long.MAX_VALUE) long before,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        access.require(staff, Permission.VIEW_AUDIT);
        return audit.latest(action, targetType, targetId, actorId, before, limit);
    }
}
