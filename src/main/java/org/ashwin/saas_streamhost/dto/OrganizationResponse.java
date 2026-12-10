package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.OrgRole;
import org.ashwin.saas_streamhost.model.Organization;
import org.ashwin.saas_streamhost.model.Plan;

import java.time.LocalDateTime;

public record OrganizationResponse(
        Long id,
        String name,
        String slug,
        String allowedEmbedDomains,
        String ownerEmail,
        Plan ownerPlan,
        OrgRole myRole,
        int memberCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static OrganizationResponse from(Organization org, OrgRole myRole, int memberCount) {
        return new OrganizationResponse(
                org.getId(),
                org.getName(),
                org.getSlug(),
                org.getAllowedEmbedDomains(),
                org.getOwner() != null ? org.getOwner().getEmail() : null,
                org.getOwner() != null ? org.getOwner().getPlan() : Plan.FREE,
                myRole,
                memberCount,
                org.getCreatedAt(),
                org.getUpdatedAt()
        );
    }
}
