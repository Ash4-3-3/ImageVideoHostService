package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.SocialPost;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SocialPostRepo extends JpaRepository<SocialPost, Long> {

    Page<SocialPost> findByUserIdAndOrganizationIsNullOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Page<SocialPost> findByOrganizationIdOrderByCreatedAtDesc(Long organizationId, Pageable pageable);
}
