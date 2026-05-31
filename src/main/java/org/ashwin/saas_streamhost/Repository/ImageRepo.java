package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.Image;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ImageRepo extends JpaRepository<Image, Long> {

    List<Image> findByUserId(Long userId);

    List<Image> findByCollectionId(Long collectionId);
}
