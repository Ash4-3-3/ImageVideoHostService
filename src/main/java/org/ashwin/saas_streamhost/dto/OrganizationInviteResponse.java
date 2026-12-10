package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.OrgRole;
import org.ashwin.saas_streamhost.model.OrganizationInvite;

import java.time.LocalDateTime;

public record OrganizationInviteResponse(
        Long id,
        Long organizationId,
        String organizationName,
        String token,
        OrgRole role,
        String createdByEmail,
        LocalDateTime createdAt,
        LocalDateTime expiresAt,
        String acceptedByEmail,
        LocalDateTime acceptedAt
) {
    public static OrganizationInviteResponse from(OrganizationInvite invite) {
        return new OrganizationInviteResponse(
                invite.getId(),
                invite.getOrganization().getId(),
                invite.getOrganization().getName(),
                invite.getToken(),
                invite.getRole(),
                invite.getCreatedBy() != null ? invite.getCreatedBy().getEmail() : null,
                invite.getCreatedAt(),
                invite.getExpiresAt(),
                invite.getAcceptedBy() != null ? invite.getAcceptedBy().getEmail() : null,
                invite.getAcceptedAt()
        );
    }
}
