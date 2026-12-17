package in.ignishers.eduportal.service;

import in.ignishers.eduportal.dto.attendance.ClassSessionRequest;
import in.ignishers.eduportal.dto.attendance.ClassSessionResponse;
import in.ignishers.eduportal.dto.attendance.RecurringScheduleRequest;
import in.ignishers.eduportal.dto.attendance.SectionTimetableSlotRequest;
import in.ignishers.eduportal.enums.ClassStatus;
import in.ignishers.eduportal.enums.SessionType;
import in.ignishers.eduportal.models.attendance.ClassSession;
import in.ignishers.eduportal.models.auth.User;
import in.ignishers.eduportal.models.curriculum.AcademicSession;
import in.ignishers.eduportal.models.curriculum.Section;
import in.ignishers.eduportal.models.curriculum.Subject;
import in.ignishers.eduportal.models.institutional.College;
import in.ignishers.eduportal.models.institutional.Department;
import in.ignishers.eduportal.models.institutional.DepartmentProgram;
import in.ignishers.eduportal.models.people.Faculty;
import in.ignishers.eduportal.models.people.TeachingAssignment;
import in.ignishers.eduportal.repos.attendance.ClassSessionRepository;
import in.ignishers.eduportal.repos.curriculum.SectionRepository;
import in.ignishers.eduportal.repos.curriculum.SubjectRepository;
import in.ignishers.eduportal.repos.people.FacultyRepository;
import in.ignishers.eduportal.repos.people.TeachingAssignmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClassSessionServiceTest {

    @Mock
    private ClassSessionRepository classSessionRepo;

    @Mock
    private TeachingAssignmentRepository assignmentRepo;

    @Mock
    private SectionRepository sectionRepo;

    @Mock
    private SubjectRepository subjectRepo;

    @Mock
    private FacultyRepository facultyRepo;

    @InjectMocks
    private ClassSessionService classSessionService;

    private TeachingAssignment assignment;
    private Section section;
    private Faculty faculty;
    private Faculty coordinator;
    private Subject subject;

    @BeforeEach
    void setUp() {
        College college = new College();
        college.setId(1L);
        college.setName("Tech Institute");

        Department department = new Department();
        department.setId(2L);
        department.setName("CSE");
        department.setCollege(college);

        DepartmentProgram deptProgram = new DepartmentProgram();
        deptProgram.setId(3L);
        deptProgram.setDepartment(department);

        User facultyUser = new User();
        facultyUser.setId(100L);

        faculty = new Faculty();
        faculty.setId(10L);
        faculty.setUser(facultyUser);
        faculty.setFirstName("Anjali");
        faculty.setLastName("Sharma");
        faculty.setCollege(college);
        faculty.setDepartment(department);

        User coordUser = new User();
        coordUser.setId(200L);

        coordinator = new Faculty();
        coordinator.setId(11L);
        coordinator.setUser(coordUser);
        coordinator.setFirstName("Rajesh");
        coordinator.setLastName("Verma");
        coordinator.setCollege(college);
        coordinator.setDepartment(department);

        subject = new Subject();
        subject.setId(20L);
        subject.setName("Operating Systems");
        subject.setCode("CS-501");

        AcademicSession academicSession = new AcademicSession();
        academicSession.setId(30L);
        academicSession.setName("2026-2027");
        academicSession.setStartDate(LocalDate.of(2026, 7, 1));
        academicSession.setEndDate(LocalDate.of(2026, 12, 31));

        section = new Section();
        section.setId(40L);
        section.setName("A");
        section.setSemester(5);
        section.setAcademicSession(academicSession);
        section.setDepartmentProgram(deptProgram);
        section.setCoordinator(coordinator);

        assignment = new TeachingAssignment();
        assignment.setId(50L);
        assignment.setFaculty(faculty);
        assignment.setSubject(subject);
        assignment.setSection(section);
        assignment.setAcademicSession(academicSession);
    }

    @Test
    void scheduleClass_shouldAllowFacultyOwnOneTimeManualSession() {
        LocalDate date = LocalDate.of(2026, 9, 10);
        LocalTime start = LocalTime.of(9, 0);
        LocalTime end = LocalTime.of(10, 0);

        when(assignmentRepo.findById(50L)).thenReturn(Optional.of(assignment));
        when(classSessionRepo.existsFacultyConflict(10L, date, start, end, null)).thenReturn(false);
        when(classSessionRepo.existsSectionConflict(40L, date, start, end, null)).thenReturn(false);
        when(classSessionRepo.existsRoomConflict(1L, "LH-101", date, start, end, null)).thenReturn(false);
        when(classSessionRepo.save(any(ClassSession.class))).thenAnswer(inv -> {
            ClassSession saved = inv.getArgument(0);
            saved.setId(100L);
            return saved;
        });

        ClassSessionResponse response = classSessionService.scheduleClass(
                new ClassSessionRequest(50L, date, start, end, " LH-101 "),
                100L,
                false
        );

        assertEquals(100L, response.id());
        assertEquals("LH-101", response.room());
        assertEquals(ClassStatus.SCHEDULED, response.status());
        assertEquals(SessionType.MANUAL_ONE_TIME, response.sessionType());
    }

    @Test
    void scheduleClass_shouldRejectFacultyConflict() {
        LocalDate date = LocalDate.of(2026, 9, 10);
        LocalTime start = LocalTime.of(9, 0);
        LocalTime end = LocalTime.of(10, 0);

        when(assignmentRepo.findById(50L)).thenReturn(Optional.of(assignment));
        when(classSessionRepo.existsFacultyConflict(10L, date, start, end, null)).thenReturn(true);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> classSessionService.scheduleClass(new ClassSessionRequest(50L, date, start, end, "LH-101"), 1L, true));

        assertTrue(ex.getMessage().contains("Faculty is already booked"));
        verify(classSessionRepo, never()).save(any());
    }

    @Test
    void scheduleClass_shouldRejectDateOutsideAcademicSession() {
        LocalDate outOfTerm = LocalDate.of(2027, 2, 1);
        when(assignmentRepo.findById(50L)).thenReturn(Optional.of(assignment));

        assertThrows(IllegalArgumentException.class, () -> classSessionService.scheduleClass(
                new ClassSessionRequest(50L, outOfTerm, LocalTime.of(9, 0), LocalTime.of(10, 0), "LH-101"),
                1L,
                true
        ));
    }

    @Test
    void scheduleRecurringClasses_shouldRejectRegularNonCoordinatorFaculty() {
        LocalDate from = LocalDate.of(2026, 9, 7);
        LocalDate to = LocalDate.of(2026, 9, 28);
        when(assignmentRepo.findById(50L)).thenReturn(Optional.of(assignment));

        assertThrows(AccessDeniedException.class, () -> classSessionService.scheduleRecurringClasses(
                new RecurringScheduleRequest(50L, DayOfWeek.MONDAY, from, to, LocalTime.of(10, 0), LocalTime.of(11, 0), null),
                100L, // regular faculty, NOT coordinator (200L)
                false
        ));
    }

    @Test
    void scheduleRecurringClasses_shouldAllowSectionCoordinator() {
        LocalDate from = LocalDate.of(2026, 9, 7); // Monday
        LocalDate to = LocalDate.of(2026, 9, 28);  // Monday (4 Mondays total)
        LocalTime start = LocalTime.of(10, 0);
        LocalTime end = LocalTime.of(11, 0);

        when(assignmentRepo.findById(50L)).thenReturn(Optional.of(assignment));
        when(classSessionRepo.existsFacultyConflict(anyLong(), any(), any(), any(), isNull())).thenReturn(false);
        when(classSessionRepo.existsSectionConflict(anyLong(), any(), any(), any(), isNull())).thenReturn(false);
        when(classSessionRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<ClassSessionResponse> responses = classSessionService.scheduleRecurringClasses(
                new RecurringScheduleRequest(50L, DayOfWeek.MONDAY, from, to, start, end, null),
                200L, // section coordinator
                false
        );

        assertEquals(4, responses.size());
        assertEquals(SessionType.TIMETABLE, responses.get(0).sessionType());
        assertEquals(LocalDate.of(2026, 9, 7), responses.get(0).classDate());
        assertEquals(LocalDate.of(2026, 9, 28), responses.get(3).classDate());
    }

    @Test
    void scheduleSectionTimetableSlot_shouldAutoCreateAssignmentAndAllocateToFaculty() {
        LocalDate from = LocalDate.of(2026, 9, 7); // Monday
        LocalDate to = LocalDate.of(2026, 9, 13);  // Sunday (1 Mon + 1 Wed = 2 sessions)
        LocalTime start = LocalTime.of(9, 0);
        LocalTime end = LocalTime.of(10, 0);

        when(sectionRepo.findByIdAndDeletedFalse(40L)).thenReturn(Optional.of(section));
        when(subjectRepo.findByIdAndDeletedFalse(20L)).thenReturn(Optional.of(subject));
        when(facultyRepo.findByIdAndDeletedFalse(10L)).thenReturn(Optional.of(faculty));
        when(assignmentRepo.findByFacultyIdAndSubjectIdAndSectionIdAndAcademicSessionId(10L, 20L, 40L, 30L))
                .thenReturn(Optional.empty());
        when(assignmentRepo.save(any(TeachingAssignment.class))).thenReturn(assignment);
        when(classSessionRepo.existsFacultyConflict(anyLong(), any(), any(), any(), isNull())).thenReturn(false);
        when(classSessionRepo.existsSectionConflict(anyLong(), any(), any(), any(), isNull())).thenReturn(false);
        when(classSessionRepo.existsRoomConflict(anyLong(), anyString(), any(), any(), any(), isNull())).thenReturn(false);
        when(classSessionRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<ClassSessionResponse> responses = classSessionService.scheduleSectionTimetableSlot(
                40L,
                new SectionTimetableSlotRequest(
                        20L, 10L, List.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), from, to, start, end, "LH-202"
                ),
                200L, // coordinator
                false
        );

        assertEquals(2, responses.size());
        assertEquals(10L, responses.get(0).facultyId());
        assertEquals(SessionType.TIMETABLE, responses.get(0).sessionType());
        verify(assignmentRepo).save(any(TeachingAssignment.class));
    }
}
