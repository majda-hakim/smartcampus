package ma.ensa.repository;

import ma.ensa.entity.AcademicDepartment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademicDepartmentRepository extends JpaRepository<AcademicDepartment, Long> {
}
