package com.pps.smartenglish.catalog.repository;

import com.pps.smartenglish.catalog.domain.TopicSection;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TopicSectionRepository extends JpaRepository<TopicSection, Long> {

    /** Một truy vấn cho nhiều topic. */
    List<TopicSection> findByTopicIdInOrderBySortOrderAscIdAsc(Collection<Long> topicIds);
}
