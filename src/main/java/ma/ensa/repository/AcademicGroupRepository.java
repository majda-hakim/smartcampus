package ma.ensa.repository;

import ma.ensa.entity.AcademicGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AcademicGroupRepository extends JpaRepository<AcademicGroup, Long> {

    List<AcademicGroup> findAllByOrderByDepartment_NameAscGroupCodeAsc();
}
