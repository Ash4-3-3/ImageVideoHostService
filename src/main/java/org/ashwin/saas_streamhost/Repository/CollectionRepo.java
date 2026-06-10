package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CollectionRepo extends JpaRepository<Collection, Long> {

    List<Collection> findByUserId(Long userId);

    long countByUserId(Long userId);
}
