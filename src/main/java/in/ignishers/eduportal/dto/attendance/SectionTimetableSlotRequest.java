package in.ignishers.eduportal.dto.attendance;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record SectionTimetableSlotRequest(
        @NotNull(message = "Subject ID is required")
        Long subjectId,

        @NotNull(message = "Faculty ID is required")
        Long facultyId,

        @NotEmpty(message = "At least one day of week is required")
        List<DayOfWeek> daysOfWeek,

        LocalDate startDate,

        LocalDate endDate,

        @NotNull(message = "Start time is required")
        LocalTime startTime,

        @NotNull(message = "End time is required")
        LocalTime endTime,

        @Size(max = 100, message = "Room cannot exceed 100 characters")
        String room
) {}
