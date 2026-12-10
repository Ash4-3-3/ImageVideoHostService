package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.OrganizationInvite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OrganizationInviteRepo extends JpaRepository<OrganizationInvite, Long> {

    Optional<OrganizationInvite> findByToken(String token);

    List<OrganizationInvite> findByOrganizationIdOrderByCreatedAtDesc(Long organizationId);
}
