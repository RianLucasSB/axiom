package com.axiom.curriculum;

import java.util.List;

import org.springframework.data.repository.ListCrudRepository;

import com.axiom.userdata.SharedData;

@SharedData("the curriculum is the same for every user")
interface LearningObjectiveRepository extends ListCrudRepository<LearningObjective, Long> {

    List<LearningObjective> findByTopicIdOrderBySortOrderAscIdAsc(long topicId);
}
