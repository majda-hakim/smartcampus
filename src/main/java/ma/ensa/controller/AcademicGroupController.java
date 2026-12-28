package ma.ensa.controller;

import lombok.RequiredArgsConstructor;
import ma.ensa.dto.response.AcademicGroupResponse;
import ma.ensa.repository.AcademicGroupRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/academic-groups")
@RequiredArgsConstructor
public class AcademicGroupController {

    private final AcademicGroupRepository groupRepository;

    @GetMapping
    @Transactional(readOnly = true)
    public Map<String, List<AcademicGroupResponse>> getAll() {
        return Map.of("data", groupRepository.findAllByOrderByDepartment_NameAscGroupCodeAsc()
                .stream().map(AcademicGroupResponse::from).toList());
    }
}
