package com.axiom.curriculum;

import java.util.List;

import org.springframework.data.repository.ListCrudRepository;

import com.axiom.userdata.SharedData;

@SharedData("the curriculum is the same for every user")
interface LearningResourceRepository extends ListCrudRepository<LearningResource, Long> {

    List<LearningResource> findByTopicIdOrderBySortOrderAscIdAsc(long topicId);
}
