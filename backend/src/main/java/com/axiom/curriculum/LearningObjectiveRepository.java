package com.axiom.curriculum;

import java.util.List;

import org.springframework.data.repository.ListCrudRepository;

interface LearningObjectiveRepository extends ListCrudRepository<LearningObjective, Long> {

    List<LearningObjective> findByTopicIdOrderBySortOrderAscIdAsc(long topicId);
}
