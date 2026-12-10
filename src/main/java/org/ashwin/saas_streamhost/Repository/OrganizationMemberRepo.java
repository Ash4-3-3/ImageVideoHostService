package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.OrganizationMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OrganizationMemberRepo extends JpaRepository<OrganizationMember, Long> {

    List<OrganizationMember> findByUserIdOrderByCreatedAtAsc(Long userId);

    List<OrganizationMember> findByOrganizationIdOrderByCreatedAtAsc(Long organizationId);

    Optional<OrganizationMember> findByOrganizationIdAndUserId(Long organizationId, Long userId);

    boolean existsByOrganizationIdAndUserId(Long organizationId, Long userId);
}
