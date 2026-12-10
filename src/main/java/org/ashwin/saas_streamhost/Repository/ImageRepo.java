package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.Image;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ImageRepo extends JpaRepository<Image, Long> {

    List<Image> findByUserId(Long userId);

    Page<Image> findByUserId(Long userId, Pageable pageable);

    Page<Image> findByUserIdAndOrganizationIsNull(Long userId, Pageable pageable);

    Page<Image> findByOrganizationId(Long organizationId, Pageable pageable);

    Page<Image> findByUserIdAndOrganizationIsNullAndNameContainingIgnoreCase(Long userId, String keyword, Pageable pageable);

    Page<Image> findByOrganizationIdAndNameContainingIgnoreCase(Long organizationId, String keyword, Pageable pageable);

    List<Image> findByCollectionId(Long collectionId);

    @Query("SELECT COALESCE(SUM(i.size), 0) FROM Image i WHERE i.user.id = :userId OR (i.organization IS NOT NULL AND i.organization.owner.id = :userId)")
    Long sumSizeByUserId(@Param("userId") Long userId);
}
