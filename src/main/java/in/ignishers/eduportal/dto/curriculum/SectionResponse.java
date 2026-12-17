package in.ignishers.eduportal.dto.curriculum;

import java.time.LocalDateTime;

public record SectionResponse(
        Long id,
        Long departmentProgramId,
        Long departmentId,
        String departmentName,
        String programName,
        String programCode,
        Long academicSessionId,
        String academicSessionName,
        Integer semester,
        String name,
        Long coordinatorFacultyId,
        String coordinatorName,
        String coordinatorEmail,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}