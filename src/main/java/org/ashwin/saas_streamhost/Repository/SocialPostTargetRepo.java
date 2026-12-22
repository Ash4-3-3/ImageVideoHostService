package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.SocialPostTarget;
import org.ashwin.saas_streamhost.model.SocialPublishStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SocialPostTargetRepo extends JpaRepository<SocialPostTarget, Long> {

    @EntityGraph(attributePaths = {"socialPost", "socialPost.user", "socialPost.organization", "socialAccount"})
    List<SocialPostTarget> findByStatusOrderByCreatedAtAsc(SocialPublishStatus status);

    @EntityGraph(attributePaths = {"socialPost", "socialPost.user", "socialPost.organization", "socialAccount"})
    java.util.Optional<SocialPostTarget> findWithDetailsById(Long id);

    void deleteBySocialAccountId(Long socialAccountId);
}
