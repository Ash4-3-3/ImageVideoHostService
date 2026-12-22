package org.ashwin.saas_streamhost.dto;

import org.ashwin.saas_streamhost.model.SocialAccount;
import org.ashwin.saas_streamhost.model.SocialPlatform;

import java.time.LocalDateTime;

public record SocialAccountResponse(
        Long id,
        SocialPlatform platform,
        String accountHandle,
        String displayName,
        String externalAccountId,
        boolean sandbox,
        boolean active,
        Long organizationId,
        LocalDateTime tokenExpiresAt,
        LocalDateTime createdAt
) {
    public static SocialAccountResponse from(SocialAccount account) {
        return new SocialAccountResponse(
                account.getId(),
                account.getPlatform(),
                account.getAccountHandle(),
                account.getDisplayName(),
                account.getExternalAccountId(),
                account.isSandbox(),
                account.isActive(),
                account.getOrganization() != null ? account.getOrganization().getId() : null,
                account.getTokenExpiresAt(),
                account.getCreatedAt()
        );
    }
}
