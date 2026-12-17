package in.ignishers.eduportal.controller;

import in.ignishers.eduportal.dto.attendance.ClassSessionRequest;
import in.ignishers.eduportal.dto.attendance.ClassSessionResponse;
import in.ignishers.eduportal.dto.attendance.ClassStatusUpdateRequest;
import in.ignishers.eduportal.dto.attendance.RecurringScheduleRequest;
import in.ignishers.eduportal.dto.attendance.SectionTimetableSlotRequest;
import in.ignishers.eduportal.security.UserPrincipal;
import in.ignishers.eduportal.service.ClassSessionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class ClassSessionController {

    private final ClassSessionService classSessionService;

    @PostMapping("/class-sessions")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMIN', 'FACULTY')")
    public ResponseEntity<ClassSessionResponse> scheduleClass(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ClassSessionRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(classSessionService.scheduleClass(request, principal.getId(), isAdmin(principal)));
    }

    @PostMapping("/class-sessions/recurring")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMIN', 'FACULTY')")
    public ResponseEntity<List<ClassSessionResponse>> scheduleRecurringClasses(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody RecurringScheduleRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(classSessionService.scheduleRecurringClasses(request, principal.getId(), isAdmin(principal)));
    }

    @PostMapping("/sections/{sectionId}/timetable/slots")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMIN', 'FACULTY')")
    public ResponseEntity<List<ClassSessionResponse>> scheduleSectionTimetableSlot(
            @PathVariable Long sectionId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody SectionTimetableSlotRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(classSessionService.scheduleSectionTimetableSlot(sectionId, request, principal.getId(), isAdmin(principal)));
    }

    @GetMapping("/class-sessions/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMIN', 'FACULTY', 'STUDENT')")
    public ResponseEntity<ClassSessionResponse> getClassSessionById(
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(classSessionService.getClassSessionById(id));
    }

    @GetMapping("/sections/{sectionId}/timetable")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMIN', 'FACULTY', 'STUDENT')")
    public ResponseEntity<List<ClassSessionResponse>> getSectionTimetable(
            @PathVariable Long sectionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return ResponseEntity.ok(classSessionService.getSectionTimetable(sectionId, from, to));
    }

    @GetMapping("/faculty/me/timetable")
    @PreAuthorize("hasRole('FACULTY')")
    public ResponseEntity<List<ClassSessionResponse>> getMyFacultyTimetable(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return ResponseEntity.ok(classSessionService.getMyFacultyTimetable(principal.getId(), from, to));
    }

    @GetMapping("/faculty/{facultyId}/timetable")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMIN', 'FACULTY')")
    public ResponseEntity<List<ClassSessionResponse>> getFacultyTimetable(
            @PathVariable Long facultyId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return ResponseEntity.ok(classSessionService.getFacultyTimetable(facultyId, from, to));
    }

    @PutMapping("/class-sessions/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMIN', 'FACULTY')")
    public ResponseEntity<ClassSessionResponse> updateClassSession(
            @PathVariable Long id,
            @Valid @RequestBody ClassSessionRequest request
    ) {
        return ResponseEntity.ok(classSessionService.updateClassSession(id, request));
    }

    @PatchMapping("/class-sessions/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMIN', 'FACULTY')")
    public ResponseEntity<ClassSessionResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody ClassStatusUpdateRequest request
    ) {
        return ResponseEntity.ok(classSessionService.updateStatus(id, request));
    }

    private boolean isAdmin(UserPrincipal principal) {
        return principal.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_SUPER_ADMIN")
                        || a.getAuthority().equals("ROLE_COLLEGE_ADMIN"));
    }
}
