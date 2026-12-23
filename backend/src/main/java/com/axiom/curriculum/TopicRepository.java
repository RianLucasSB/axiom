package com.axiom.curriculum;

import org.springframework.data.repository.ListCrudRepository;

import com.axiom.userdata.SharedData;

@SharedData("the curriculum is the same for every user")
interface TopicRepository extends ListCrudRepository<Topic, Long> {
}
