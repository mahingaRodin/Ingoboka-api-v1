package com.ingoboka_api.v1.complaint;

import com.ingoboka_api.v1.audit.services.AuditComplianceService;
import com.ingoboka_api.v1.common.exception.BusinessException;
import com.ingoboka_api.v1.common.responses.ApiResponse;
import com.ingoboka_api.v1.common.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/complaints")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('CITIZEN','PLATFORM_ADMIN')")
public class ComplaintController {
    private final JdbcTemplate db;
    private final AuditComplianceService audit;

    public enum Category { ENROLLMENT, POLICY, PAYMENT, DUPLICATE, CLAIM_DELAY, DECISION, AGENT, PRIVACY, TECHNICAL, OTHER }
    public enum State { IN_REVIEW, AWAITING_CUSTOMER, ESCALATED, RESOLVED, CLOSED }
    public record Create(@NotNull Category category, @Size(max=100) String reference,
                         @NotBlank @Size(min=8,max=2000) String description) {}
    public record Update(@NotNull State status, @NotBlank @Size(min=4,max=2000) String message) {}
    public record Entry(String status, String message, Instant createdAt) {}
    public record Ticket(UUID id, String category, String reference, String description,
                         String status, Instant createdAt, boolean assignedToMe, List<Entry> history) {}

    @PostMapping
    @Transactional
    @PreAuthorize("hasRole('CITIZEN')")
    public ApiResponse<UUID> create(@Valid @RequestBody Create body) {
        UUID id = UUID.randomUUID();
        if (body.description().trim().length() < 8) throw new BusinessException("Explain the problem");
        db.update("INSERT INTO platform_complaints(id,owner_id,category,related_reference,description) VALUES(?,?,?,?,?)",
                id, SecurityUtils.currentUser().getUserId(), body.category().name(), body.reference(), body.description());
        audit.log("COMPLAINT_OPENED", "COMPLAINT", id, body.category().name());
        return ApiResponse.ok("Complaint opened", id);
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<List<Ticket>> list(@RequestParam(defaultValue="0") int page) {
        UUID actor = SecurityUtils.currentUser().getUserId();
        return ApiResponse.ok("Complaints", db.query("""
                SELECT * FROM platform_complaints WHERE owner_id=? OR ?
                ORDER BY updated_at DESC, id LIMIT 25 OFFSET ?
                """, (rs, row) -> {
            UUID id = rs.getObject("id", UUID.class);
            List<Entry> history = db.query("SELECT * FROM complaint_updates WHERE complaint_id=? ORDER BY id",
                    (event, i) -> new Entry(event.getString("status"), event.getString("message"),
                            event.getTimestamp("created_at").toInstant()), id);
            return new Ticket(id, rs.getString("category"), rs.getString("related_reference"),
                    rs.getString("description"), rs.getString("status"), rs.getTimestamp("created_at").toInstant(),
                    actor.equals(rs.getObject("assigned_to")), history);
        }, actor, SecurityUtils.isPlatformAdmin(), Math.max(0L, page) * 25));
    }

    @PostMapping("/{id}/updates")
    @Transactional
    public ApiResponse<UUID> update(@PathVariable UUID id, @Valid @RequestBody Update body) {
        UUID actor = SecurityUtils.currentUser().getUserId();
        boolean admin = SecurityUtils.isPlatformAdmin();
        String current = db.query("SELECT status FROM platform_complaints WHERE id=? AND (owner_id=? OR ?) FOR UPDATE",
                (rs, i) -> rs.getString(1), id, actor, admin).stream().findFirst()
                .orElseThrow(() -> new BusinessException("Complaint unavailable"));
        State next = body.status();
        if ((!admin && next != State.ESCALATED && !(next == State.IN_REVIEW && current.equals("AWAITING_CUSTOMER")))
                || (next == State.CLOSED && !current.equals("RESOLVED"))
                || (current.equals("CLOSED") && next != State.ESCALATED)
                || body.message().trim().length() < 4) {
            throw new BusinessException("Invalid complaint update");
        }
        db.update("""
                UPDATE platform_complaints SET status=?, assigned_to=CASE WHEN ? THEN ? ELSE assigned_to END,
                updated_at=NOW() WHERE id=?
                """, next.name(), admin, actor, id);
        db.update("INSERT INTO complaint_updates(complaint_id,actor,status,message) VALUES(?,?,?,?)",
                id, actor, next.name(), body.message());
        audit.log("COMPLAINT_" + next.name(), "COMPLAINT", id, current + " to " + next);
        return ApiResponse.ok("Complaint updated", id);
    }
}
