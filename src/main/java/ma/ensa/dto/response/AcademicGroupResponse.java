package ma.ensa.dto.response;

import ma.ensa.entity.AcademicGroup;

public record AcademicGroupResponse(Long id, String department, String code) {

    public static AcademicGroupResponse from(AcademicGroup group) {
        return new AcademicGroupResponse(group.getId(), group.getDepartment().getName(), group.getGroupCode());
    }
}
