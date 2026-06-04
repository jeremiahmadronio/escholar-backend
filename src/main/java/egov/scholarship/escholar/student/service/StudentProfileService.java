package egov.scholarship.escholar.student.service;

import egov.scholarship.escholar.auth.model.User;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.exception.ResourceNotFoundException;
import egov.scholarship.escholar.student.dto.StudentProfileSetupRequest;
import egov.scholarship.escholar.student.dto.StudentProfileSummaryResponse;
import egov.scholarship.escholar.student.model.StudentProfile;
import egov.scholarship.escholar.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Provides student profile summary details for the student portal. */
@Service
@RequiredArgsConstructor
public class StudentProfileService {

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;

    /** Returns the student's formatted name, school, course, year level, and GWA. */
    @Transactional(readOnly = true)
    public StudentProfileSummaryResponse getMyProfileSummary(String email) {
        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(email, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        StudentProfile profile = studentProfileRepository.findById(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));

        StringBuilder fullName = new StringBuilder();
        fullName.append(profile.getLastName().trim()).append(", ").append(profile.getFirstName().trim());
        if (profile.getMiddleName() != null && !profile.getMiddleName().isBlank()) {
            fullName.append(" ").append(profile.getMiddleName().trim());
        }

        return new StudentProfileSummaryResponse(
                fullName.toString(),
                profile.getGpa(),
                profile.getSchool(),
                profile.getCourse(),
                profile.getYearLevel()
        );
    }

    /** Saves required personal, address, and academic fields during student onboarding. */
    @Transactional
    public void completeProfileSetup(String email, StudentProfileSetupRequest request) {
        User user = userRepository.findByEmailIgnoreCaseAndDeleteStageNot(email, DeleteStage.HARD_DELETE)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        StudentProfile profile = studentProfileRepository.findById(user.getId())
                .orElseGet(() -> {
                    StudentProfile created = new StudentProfile();
                    created.setUser(user);
                    created.setFirstName("Student");
                    created.setLastName("User");
                    return created;
                });

        profile.setBirthdate(request.birthdate());
        profile.setContactNo(request.contactNo().trim());
        profile.setSchool(request.school().trim());
        profile.setCourse(request.course().trim());
        profile.setYearLevel(request.yearLevel().trim());

        if (request.city() != null && !request.city().isBlank()) {
            profile.setCity(request.city().trim());
        }
        if (request.province() != null && !request.province().isBlank()) {
            profile.setProvince(request.province().trim());
        }
        if (request.gpa() != null) {
            profile.setGpa(request.gpa());
        }
        if (request.street() != null && !request.street().isBlank()) {
            profile.setStreet(request.street().trim());
        }
        if (request.barangay() != null && !request.barangay().isBlank()) {
            profile.setBarangay(request.barangay().trim());
        }
        if (request.zipCode() != null && !request.zipCode().isBlank()) {
            profile.setZipCode(request.zipCode().trim());
        }
        if (request.middleName() != null && !request.middleName().isBlank()) {
            profile.setMiddleName(request.middleName().trim());
        }

        studentProfileRepository.save(profile);
    }
}
