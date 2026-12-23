package com.axiom.goals;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.axiom.userdata.SharedData;

@Repository
@SharedData("career tracks are fixed and the same for every user")
class CareerTrackRepository {

    private final JdbcClient jdbc;

    CareerTrackRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<CareerTrack> findAll() {
        return jdbc.sql("select id, name from career_tracks order by sort_order, id").query(CareerTrack.class).list();
    }

    boolean exists(String id) {
        return jdbc.sql("select exists (select 1 from career_tracks where id = :id)")
                .param("id", id).query(Boolean.class).single();
    }
}
