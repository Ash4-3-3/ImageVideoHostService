package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.OrgRole;
import org.ashwin.saas_streamhost.model.OrganizationMember;

import java.time.LocalDateTime;

public record OrganizationMemberResponse(
        Long id,
        Long userId,
        String name,
        String email,
        OrgRole role,
        LocalDateTime joinedAt
) {
    public static OrganizationMemberResponse from(OrganizationMember member) {
        return new OrganizationMemberResponse(
                member.getId(),
                member.getUser().getId(),
                member.getUser().getName(),
                member.getUser().getEmail(),
                member.getRole(),
                member.getCreatedAt()
        );
    }
}
