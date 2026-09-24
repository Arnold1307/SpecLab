package de.acme.speclab.overview.application;

import de.acme.speclab.review.ApprovalView;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.Stage;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class Responsibility {
    public List<Role> responsible(Stage stage, List<ApprovalView> approvals) {
        return switch (stage) {
            case DRAFT -> List.of(Role.RE);
            case APPROVAL -> List.of(Role.RE, Role.DEV).stream()
                    .filter(r -> approvals.stream().noneMatch(a -> a.role().equals(r.name()) && "APPROVED".equals(a.verdict())))
                    .toList();
            case IMPLEMENTATION -> List.of(Role.DEV);
            case DEV_TEST, STAGING -> List.of(Role.QA, Role.RE);
            case PRODUCTION -> List.of();
        };
    }
}
