package in.ignishers.eduportal.service;

import in.ignishers.eduportal.dto.attendance.ClassSessionRequest;
import in.ignishers.eduportal.dto.attendance.ClassSessionResponse;
import in.ignishers.eduportal.dto.attendance.ClassStatusUpdateRequest;
import in.ignishers.eduportal.dto.attendance.RecurringScheduleRequest;
import in.ignishers.eduportal.dto.attendance.SectionTimetableSlotRequest;
import in.ignishers.eduportal.enums.ClassStatus;
import in.ignishers.eduportal.enums.SessionType;
import in.ignishers.eduportal.exception.custom.ResourceNotFoundException;
import in.ignishers.eduportal.models.attendance.ClassSession;
import in.ignishers.eduportal.models.curriculum.AcademicSession;
import in.ignishers.eduportal.models.curriculum.Section;
import in.ignishers.eduportal.models.curriculum.Subject;
import in.ignishers.eduportal.models.people.Faculty;
import in.ignishers.eduportal.models.people.TeachingAssignment;
import in.ignishers.eduportal.repos.attendance.ClassSessionRepository;
import in.ignishers.eduportal.repos.curriculum.SectionRepository;
import in.ignishers.eduportal.repos.curriculum.SubjectRepository;
import in.ignishers.eduportal.repos.people.FacultyRepository;
import in.ignishers.eduportal.repos.people.TeachingAssignmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ClassSessionService {

    private final ClassSessionRepository classSessionRepo;
    private final TeachingAssignmentRepository assignmentRepo;
    private final SectionRepository sectionRepo;
    private final SubjectRepository subjectRepo;
    private final FacultyRepository facultyRepo;

    /**
     * Schedules a single one-time session.
     * Regular faculty can only schedule one-time manual sessions for their own teaching assignments.
     */
    @Transactional
    public ClassSessionResponse scheduleClass(ClassSessionRequest request, Long actorUserId, boolean isAdmin) {
        TeachingAssignment assignment = assignmentRepo.findById(request.teachingAssignmentId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Teaching assignment not found with id: " + request.teachingAssignmentId()));

        if (!isAdmin) {
            boolean isAssignedFaculty = assignment.getFaculty().getUser() != null
                    && assignment.getFaculty().getUser().getId().equals(actorUserId);
            boolean isSectionCoordinator = isCoordinatorOf(assignment.getSection(), actorUserId);

            if (!isAssignedFaculty && !isSectionCoordinator) {
                throw new AccessDeniedException(
                        "Faculty can only schedule one-time manual sessions for their own assigned subjects");
            }
        }

        String normalizedRoom = normalizeRoom(request.room());
        validateTimeSlot(request.startTime(), request.endTime());
        validateWithinAcademicSession(request.classDate(), assignment.getAcademicSession());
        checkConflicts(assignment, request.classDate(), request.startTime(), request.endTime(), normalizedRoom, null);

        ClassSession session = new ClassSession();
        session.setTeachingAssignment(assignment);
        session.setClassDate(request.classDate());
        session.setStartTime(request.startTime());
        session.setEndTime(request.endTime());
        session.setRoom(normalizedRoom);
        session.setStatus(ClassStatus.SCHEDULED);
        session.setSessionType(SessionType.MANUAL_ONE_TIME);

        session = classSessionRepo.save(session);
        return toResponse(session);
    }

    /**
     * Schedules recurring weekly timetable sessions for an existing teaching assignment.
     * Restricted to Admins and the Class Coordinator of that section.
     */
    @Transactional
    public List<ClassSessionResponse> scheduleRecurringClasses(
            RecurringScheduleRequest request,
            Long actorUserId,
            boolean isAdmin
    ) {
        TeachingAssignment assignment = assignmentRepo.findById(request.teachingAssignmentId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Teaching assignment not found with id: " + request.teachingAssignmentId()));

        if (!isAdmin && !isCoordinatorOf(assignment.getSection(), actorUserId)) {
            throw new AccessDeniedException(
                    "Only Admins or the Class Coordinator can build recurring timetables. Faculty may only schedule one-time manual sessions.");
        }

        if (request.startDate().isAfter(request.endDate())) {
            throw new IllegalArgumentException("Schedule start date cannot be after end date");
        }

        validateTimeSlot(request.startTime(), request.endTime());
        validateWithinAcademicSession(request.startDate(), assignment.getAcademicSession());
        validateWithinAcademicSession(request.endDate(), assignment.getAcademicSession());

        String normalizedRoom = normalizeRoom(request.room());
        LocalDate current = request.startDate().with(TemporalAdjusters.nextOrSame(request.dayOfWeek()));

        List<ClassSession> sessionsToCreate = new ArrayList<>();
        while (!current.isAfter(request.endDate())) {
            checkConflicts(assignment, current, request.startTime(), request.endTime(), normalizedRoom, null);

            ClassSession session = new ClassSession();
            session.setTeachingAssignment(assignment);
            session.setClassDate(current);
            session.setStartTime(request.startTime());
            session.setEndTime(request.endTime());
            session.setRoom(normalizedRoom);
            session.setStatus(ClassStatus.SCHEDULED);
            session.setSessionType(SessionType.TIMETABLE);

            sessionsToCreate.add(session);
            current = current.plusWeeks(1);
        }

        if (sessionsToCreate.isEmpty()) {
            throw new IllegalArgumentException("No matching dates found for " + request.dayOfWeek() + " in the given range");
        }

        return classSessionRepo.saveAll(sessionsToCreate)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Unified Class Timetable Builder for Class Coordinators and Admins.
     * Automatically creates/reuses the TeachingAssignment for (faculty, subject, section, academicSession)
     * and allocates recurring TIMETABLE sessions directly to the respective faculty's ID.
     */
    @Transactional
    public List<ClassSessionResponse> scheduleSectionTimetableSlot(
            Long sectionId,
            SectionTimetableSlotRequest request,
            Long actorUserId,
            boolean isAdmin
    ) {
        Section section = sectionRepo.findByIdAndDeletedFalse(sectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Section not found with id: " + sectionId));

        if (!isAdmin && !isCoordinatorOf(section, actorUserId)) {
            throw new AccessDeniedException(
                    "Only Admins or the assigned Class Coordinator can manage this section's timetable");
        }

        Subject subject = subjectRepo.findByIdAndDeletedFalse(request.subjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Subject not found with id: " + request.subjectId()));

        Faculty faculty = facultyRepo.findByIdAndDeletedFalse(request.facultyId())
                .orElseThrow(() -> new ResourceNotFoundException("Faculty not found with id: " + request.facultyId()));

        Long sectionCollegeId = section.getDepartmentProgram().getDepartment().getCollege().getId();
        if (!faculty.getCollege().getId().equals(sectionCollegeId)) {
            throw new IllegalArgumentException("Selected faculty does not belong to this section's college");
        }

        AcademicSession academicSession = section.getAcademicSession();
        LocalDate startDate = request.startDate() != null ? request.startDate() : academicSession.getStartDate();
        LocalDate endDate = request.endDate() != null ? request.endDate() : academicSession.getEndDate();

        if (startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("Schedule start date cannot be after end date");
        }

        validateTimeSlot(request.startTime(), request.endTime());
        validateWithinAcademicSession(startDate, academicSession);
        validateWithinAcademicSession(endDate, academicSession);

        // Automatically find or create the TeachingAssignment so coordinator doesn't have to do it separately
        TeachingAssignment assignment = assignmentRepo
                .findByFacultyIdAndSubjectIdAndSectionIdAndAcademicSessionId(
                        faculty.getId(), subject.getId(), section.getId(), academicSession.getId())
                .orElseGet(() -> {
                    TeachingAssignment created = new TeachingAssignment();
                    created.setFaculty(faculty);
                    created.setSubject(subject);
                    created.setSection(section);
                    created.setAcademicSession(academicSession);
                    return assignmentRepo.save(created);
                });

        String normalizedRoom = normalizeRoom(request.room());
        Set<DayOfWeek> uniqueDays = new LinkedHashSet<>(request.daysOfWeek());
        List<ClassSession> sessionsToCreate = new ArrayList<>();

        for (DayOfWeek day : uniqueDays) {
            LocalDate current = startDate.with(TemporalAdjusters.nextOrSame(day));
            while (!current.isAfter(endDate)) {
                checkConflicts(assignment, current, request.startTime(), request.endTime(), normalizedRoom, null);

                ClassSession session = new ClassSession();
                session.setTeachingAssignment(assignment);
                session.setClassDate(current);
                session.setStartTime(request.startTime());
                session.setEndTime(request.endTime());
                session.setRoom(normalizedRoom);
                session.setStatus(ClassStatus.SCHEDULED);
                session.setSessionType(SessionType.TIMETABLE);

                sessionsToCreate.add(session);
                current = current.plusWeeks(1);
            }
        }

        if (sessionsToCreate.isEmpty()) {
            throw new IllegalArgumentException("No matching dates found for the selected days in the given range");
        }

        sessionsToCreate.sort(Comparator.comparing(ClassSession::getClassDate).thenComparing(ClassSession::getStartTime));

        return classSessionRepo.saveAll(sessionsToCreate)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ClassSessionResponse getClassSessionById(Long id) {
        ClassSession session = classSessionRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Class session not found with id: " + id));
        return toResponse(session);
    }

    @Transactional(readOnly = true)
    public List<ClassSessionResponse> getSectionTimetable(Long sectionId, LocalDate from, LocalDate to) {
        LocalDate start = from != null ? from : LocalDate.now();
        LocalDate end = to != null ? to : start.plusDays(7);
        return classSessionRepo
                .findAllByTeachingAssignmentSectionIdAndClassDateBetweenOrderByClassDateAscStartTimeAsc(sectionId, start, end)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ClassSessionResponse> getFacultyTimetable(Long facultyId, LocalDate from, LocalDate to) {
        LocalDate start = from != null ? from : LocalDate.now();
        LocalDate end = to != null ? to : start.plusDays(7);
        return classSessionRepo
                .findAllByTeachingAssignmentFacultyIdAndClassDateBetweenOrderByClassDateAscStartTimeAsc(facultyId, start, end)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ClassSessionResponse> getMyFacultyTimetable(Long actorUserId, LocalDate from, LocalDate to) {
        Faculty faculty = facultyRepo.findByUserIdAndDeletedFalse(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Faculty profile not found for current user"));
        return getFacultyTimetable(faculty.getId(), from, to);
    }

    @Transactional
    public ClassSessionResponse updateClassSession(Long id, ClassSessionRequest request) {
        ClassSession session = classSessionRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Class session not found with id: " + id));

        TeachingAssignment assignment = assignmentRepo.findById(request.teachingAssignmentId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Teaching assignment not found with id: " + request.teachingAssignmentId()));

        String normalizedRoom = normalizeRoom(request.room());
        validateTimeSlot(request.startTime(), request.endTime());
        validateWithinAcademicSession(request.classDate(), assignment.getAcademicSession());
        checkConflicts(assignment, request.classDate(), request.startTime(), request.endTime(), normalizedRoom, id);

        session.setTeachingAssignment(assignment);
        session.setClassDate(request.classDate());
        session.setStartTime(request.startTime());
        session.setEndTime(request.endTime());
        session.setRoom(normalizedRoom);

        session = classSessionRepo.save(session);
        return toResponse(session);
    }

    @Transactional
    public ClassSessionResponse updateStatus(Long id, ClassStatusUpdateRequest request) {
        ClassSession session = classSessionRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Class session not found with id: " + id));

        session.setStatus(request.status());
        session = classSessionRepo.save(session);
        return toResponse(session);
    }

    private boolean isCoordinatorOf(Section section, Long actorUserId) {
        return section.getCoordinator() != null
                && section.getCoordinator().getUser() != null
                && section.getCoordinator().getUser().getId().equals(actorUserId);
    }

    private void validateTimeSlot(LocalTime startTime, LocalTime endTime) {
        if (!startTime.isBefore(endTime)) {
            throw new IllegalArgumentException("Start time must be strictly before end time");
        }
    }

    private void validateWithinAcademicSession(LocalDate date, AcademicSession academicSession) {
        if (date.isBefore(academicSession.getStartDate()) || date.isAfter(academicSession.getEndDate())) {
            throw new IllegalArgumentException(
                    "Class date " + date + " must fall within academic session '" + academicSession.getName()
                            + "' (" + academicSession.getStartDate() + " to " + academicSession.getEndDate() + ")");
        }
    }

    private void checkConflicts(
            TeachingAssignment assignment,
            LocalDate classDate,
            LocalTime startTime,
            LocalTime endTime,
            String room,
            Long excludeId
    ) {
        Long facultyId = assignment.getFaculty().getId();
        Long sectionId = assignment.getSection().getId();
        Long collegeId = assignment.getFaculty().getCollege().getId();

        if (classSessionRepo.existsFacultyConflict(facultyId, classDate, startTime, endTime, excludeId)) {
            throw new IllegalArgumentException(
                    "Schedule clash: Faculty is already booked on " + classDate + " between " + startTime + " and " + endTime);
        }

        if (classSessionRepo.existsSectionConflict(sectionId, classDate, startTime, endTime, excludeId)) {
            throw new IllegalArgumentException(
                    "Schedule clash: Section already has another class on " + classDate + " between " + startTime + " and " + endTime);
        }

        if (room != null && classSessionRepo.existsRoomConflict(collegeId, room, classDate, startTime, endTime, excludeId)) {
            throw new IllegalArgumentException(
                    "Schedule clash: Room '" + room + "' is already occupied on " + classDate + " between " + startTime + " and " + endTime);
        }
    }

    private String normalizeRoom(String room) {
        return (room != null && !room.isBlank()) ? room.trim() : null;
    }

    private ClassSessionResponse toResponse(ClassSession cs) {
        TeachingAssignment ta = cs.getTeachingAssignment();
        return new ClassSessionResponse(
                cs.getId(),
                ta.getId(),
                ta.getFaculty().getId(),
                ta.getFaculty().getFirstName() + (ta.getFaculty().getLastName() != null ? " " + ta.getFaculty().getLastName() : ""),
                ta.getSubject().getId(),
                ta.getSubject().getName(),
                ta.getSubject().getCode(),
                ta.getSection().getId(),
                ta.getSection().getName(),
                ta.getSection().getSemester(),
                cs.getClassDate(),
                cs.getStartTime(),
                cs.getEndTime(),
                cs.getRoom(),
                cs.getStatus(),
                cs.getSessionType() != null ? cs.getSessionType() : SessionType.TIMETABLE,
                cs.getCreatedAt()
        );
    }
}
