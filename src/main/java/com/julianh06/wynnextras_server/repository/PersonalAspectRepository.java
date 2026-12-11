package com.julianh06.wynnextras_server.repository;

import com.julianh06.wynnextras_server.entity.PersonalAspect;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PersonalAspectRepository extends JpaRepository<PersonalAspect, Long> {
    List<PersonalAspect> findByPlayerUuid(String playerUuid);
    List<PersonalAspect> findByPlayerUuidAndPublishedTrue(String playerUuid);
    Optional<PersonalAspect> findByPlayerUuidAndAspectName(String playerUuid, String aspectName);
    void deleteByPlayerUuid(String playerUuid);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PersonalAspect p SET p.published = :published WHERE p.playerUuid = :playerUuid")
    int setPublishedByPlayerUuid(@Param("playerUuid") String playerUuid, @Param("published") boolean published);

    @Modifying
    @Query("DELETE FROM PersonalAspect p WHERE p.aspectName = :name")
    int deleteByAspectName(@Param("name") String name);

    @Query("""
        SELECT p.aspectName AS aspectName, COUNT(p) AS entryCount
        FROM PersonalAspect p
        GROUP BY p.aspectName
        ORDER BY p.aspectName
        """)
    List<AspectNameCount> findAspectNameCounts();

    @Modifying
    @Query("DELETE FROM PersonalAspect p WHERE p.aspectName NOT IN (:currentNames)")
    int deleteByAspectNameNotIn(@Param("currentNames") Collection<String> currentNames);

    interface AspectNameCount {
        String getAspectName();
        long getEntryCount();
    }

    /**
     * Get leaderboard of players with most max aspects
     * Max amounts: Mythic=15, Fabled=75, Legendary=150
     * Returns list of [playerUuid, playerName, maxAspectCount]
     */
    @Query("""
        SELECT p.playerUuid, p.playerName, COUNT(DISTINCT p.aspectName) as maxCount
        FROM PersonalAspect p
        WHERE p.published = true
          AND p.aspectName IN (:currentNames)
          AND ((p.rarity = 'Mythic' AND p.amount = 15)
            OR (p.rarity = 'Fabled' AND p.amount = 75)
            OR (p.rarity = 'Legendary' AND p.amount = 150))
        GROUP BY p.playerUuid, p.playerName
        ORDER BY maxCount DESC
        LIMIT :limit
        """)
    List<Object[]> findTopPlayersByMaxAspects(@Param("currentNames") Collection<String> currentNames,
                                               @Param("limit") int limit);

    /**
     * Get all players who have aspects in the database
     * Returns list of [playerUuid, playerName, modVersion, updatedAt, aspectCount]
     * Ordered by most recently updated first
     */
    @Query("""
        SELECT p.playerUuid, p.playerName, p.modVersion, MAX(p.updatedAt), COUNT(*)
        FROM PersonalAspect p
        WHERE p.published = true
        GROUP BY p.playerUuid, p.playerName, p.modVersion
        ORDER BY MAX(p.updatedAt) DESC
        """)
    List<Object[]> findAllPlayersWithAspects();
}
