package bg.assetmanager.web.dto.request;

import jakarta.validation.constraints.NotNull;

public record ApprovalActionDto(
    @NotNull ApprovalAction action,
    String reason
) {
    public enum ApprovalAction { APPROVE, REJECT, START_REVIEW }
}
