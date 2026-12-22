package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.SocialAccount;
import org.ashwin.saas_streamhost.model.SocialPlatform;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SocialAccountRepo extends JpaRepository<SocialAccount, Long> {

    List<SocialAccount> findByUserIdAndOrganizationIsNullAndActiveTrueOrderByCreatedAtDesc(Long userId);

    List<SocialAccount> findByOrganizationIdAndActiveTrueOrderByCreatedAtDesc(Long organizationId);

    Optional<SocialAccount> findByUserIdAndOrganizationIsNullAndPlatformAndExternalAccountId(
            Long userId, SocialPlatform platform, String externalAccountId);

    Optional<SocialAccount> findByOrganizationIdAndPlatformAndExternalAccountId(
            Long organizationId, SocialPlatform platform, String externalAccountId);
}
