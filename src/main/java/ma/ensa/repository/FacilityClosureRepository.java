package ma.ensa.repository;

import ma.ensa.entity.FacilityClosure;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface FacilityClosureRepository extends JpaRepository<FacilityClosure, Long> {

    @Query("""
        SELECT c FROM FacilityClosure c
        LEFT JOIN FETCH c.facility
        WHERE c.startDate <= :to AND c.endDate >= :from
        ORDER BY c.startDate, c.id
        """)
    List<FacilityClosure> findAllOverlapping(@Param("from") LocalDate from,
                                             @Param("to") LocalDate to);

    @Query("""
        SELECT c FROM FacilityClosure c
        LEFT JOIN FETCH c.facility
        WHERE c.startDate <= :to AND c.endDate >= :from
          AND (c.facility IS NULL OR c.facility.id = :facilityId)
        ORDER BY c.startDate, c.id
        """)
    List<FacilityClosure> findOverlapping(@Param("facilityId") Long facilityId,
                                          @Param("from") LocalDate from,
                                          @Param("to") LocalDate to);

    @Query("""
        SELECT COUNT(c) > 0 FROM FacilityClosure c
        WHERE c.startDate <= :date AND c.endDate >= :date
          AND (c.facility IS NULL OR c.facility.id = :facilityId)
        """)
    boolean isClosed(@Param("facilityId") Long facilityId, @Param("date") LocalDate date);
}
