package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CollectionRepo extends JpaRepository<Collection, Long> {

    List<Collection> findByUserId(Long userId);

    List<Collection> findByUserIdAndOrganizationIsNull(Long userId);

    List<Collection> findByOrganizationId(Long organizationId);

    Optional<Collection> findByShareTokenAndIsPublicTrue(String shareToken);

    long countByUserId(Long userId);
}
