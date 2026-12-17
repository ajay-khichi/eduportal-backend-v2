package in.ignishers.eduportal.service;

import in.ignishers.eduportal.dto.user.ChangePasswordRequest;
import in.ignishers.eduportal.dto.user.UserProfileResponse;
import in.ignishers.eduportal.enums.FacultyRole;
import in.ignishers.eduportal.enums.UserRole;
import in.ignishers.eduportal.exception.custom.ResourceNotFoundException;
import in.ignishers.eduportal.models.auth.User;
import in.ignishers.eduportal.models.curriculum.AcademicSession;
import in.ignishers.eduportal.models.curriculum.Section;
import in.ignishers.eduportal.models.institutional.College;
import in.ignishers.eduportal.models.people.Faculty;
import in.ignishers.eduportal.models.people.Student;
import in.ignishers.eduportal.repos.auth.UserRepository;
import in.ignishers.eduportal.repos.curriculum.AcademicSessionRepository;
import in.ignishers.eduportal.repos.curriculum.SectionRepository;
import in.ignishers.eduportal.repos.institutional.CollegeRepository;
import in.ignishers.eduportal.repos.people.EnrollmentRepository;
import in.ignishers.eduportal.repos.people.FacultyRepository;
import in.ignishers.eduportal.repos.people.StudentRepository;
import in.ignishers.eduportal.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepo;
    private final CollegeRepository collegeRepo;
    private final FacultyRepository facultyRepo;
    private final StudentRepository studentRepo;
    private final SectionRepository sectionRepo;
    private final EnrollmentRepository enrollmentRepo;
    private final AcademicSessionRepository academicSessionRepo;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;

    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentUser(UserPrincipal principal) {
        User user = userRepo.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String fullName = null;
        Long collegeId = null;
        String collegeName = null;
        Long departmentId = null;
        String departmentName = null;
        Long facultyId = null;
        String employeeNumber = null;
        String designation = null;
        FacultyRole facultyRole = null;
        List<Long> coordinatedSectionIds = List.of();
        Long studentId = null;
        String enrollmentNumber = null;
        List<Long> enrolledSectionIds = List.of();

        if (user.getRole() == UserRole.COLLEGE_ADMIN) {
            College college = collegeRepo.findByAdminId(user.getId()).orElse(null);
            if (college != null && !college.isDeleted()) {
                collegeId = college.getId();
                collegeName = college.getName();
            }
        } else if (user.getRole() == UserRole.FACULTY) {
            Faculty faculty = facultyRepo.findByUserIdAndDeletedFalse(user.getId()).orElse(null);
            if (faculty != null) {
                facultyId = faculty.getId();
                fullName = faculty.getFirstName() + (faculty.getLastName() != null ? " " + faculty.getLastName() : "");
                collegeId = faculty.getCollege().getId();
                collegeName = faculty.getCollege().getName();
                departmentId = faculty.getDepartment().getId();
                departmentName = faculty.getDepartment().getName();
                employeeNumber = faculty.getEmployeeNumber();
                designation = faculty.getDesignation();
                facultyRole = faculty.getRole();
                coordinatedSectionIds = sectionRepo.findAllByCoordinatorIdAndDeletedFalse(faculty.getId())
                        .stream()
                        .map(Section::getId)
                        .toList();
            }
        } else if (user.getRole() == UserRole.STUDENT) {
            Student student = studentRepo.findByUserIdAndDeletedFalse(user.getId()).orElse(null);
            if (student != null) {
                studentId = student.getId();
                fullName = student.getFirstName() + (student.getLastName() != null ? " " + student.getLastName() : "");
                collegeId = student.getCollege().getId();
                collegeName = student.getCollege().getName();
                departmentId = student.getDepartment().getId();
                departmentName = student.getDepartment().getName();
                enrollmentNumber = student.getEnrollmentNumber();
                enrolledSectionIds = enrollmentRepo.findAllByStudentId(student.getId())
                        .stream()
                        .map(e -> e.getSection().getId())
                        .toList();
            }
        }

        Long currentSessionId = null;
        String currentSessionName = null;
        if (collegeId != null) {
            AcademicSession currentSession = academicSessionRepo
                    .findByCollegeIdAndCurrentTrueAndDeletedFalse(collegeId)
                    .orElse(null);
            if (currentSession != null) {
                currentSessionId = currentSession.getId();
                currentSessionName = currentSession.getName();
            }
        }

        return new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.getCreatedAt(),
                fullName,
                collegeId,
                collegeName,
                departmentId,
                departmentName,
                facultyId,
                employeeNumber,
                designation,
                facultyRole,
                coordinatedSectionIds,
                studentId,
                enrollmentNumber,
                enrolledSectionIds,
                currentSessionId,
                currentSessionName
        );
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = userRepo.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadCredentialsException("Current password is incorrect");
        }

        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new IllegalArgumentException("New password cannot be the same as the current password");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepo.save(user);

        authService.revokeAllUserTokens(userId);
    }
}
