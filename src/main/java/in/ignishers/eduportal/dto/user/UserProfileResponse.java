package in.ignishers.eduportal.dto.user;

import in.ignishers.eduportal.enums.FacultyRole;
import in.ignishers.eduportal.enums.UserRole;

import java.time.LocalDateTime;
import java.util.List;

public record UserProfileResponse(
        Long userId,
        String email,
        UserRole role,
        boolean active,
        LocalDateTime createdAt,
        String fullName,
        Long collegeId,
        String collegeName,
        Long departmentId,
        String departmentName,
        Long facultyId,
        String employeeNumber,
        String designation,
        FacultyRole facultyRole,
        List<Long> coordinatedSectionIds,
        Long studentId,
        String enrollmentNumber,
        List<Long> enrolledSectionIds,
        Long currentAcademicSessionId,
        String currentAcademicSessionName
) {
}
