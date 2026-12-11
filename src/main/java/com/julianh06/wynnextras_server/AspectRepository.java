package com.julianh06.wynnextras_server;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;

@Repository
public interface AspectRepository extends JpaRepository<Aspect, Long> {
    @Modifying
    @Query("DELETE FROM Aspect a WHERE a.name = :name")
    int deleteByName(@Param("name") String name);

    @Modifying
    @Query("DELETE FROM Aspect a WHERE a.name NOT IN (:currentNames)")
    int deleteByNameNotIn(@Param("currentNames") Collection<String> currentNames);
}
