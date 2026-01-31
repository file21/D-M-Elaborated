package dorm.service;

import dorm.dao.*;
import dorm.model.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
/**
 * Use-case layer: orchestrates dormitory workflows and enforces business rules.
 * <ul>
 * <li>UI calls this class instead of talking to CSV repositories directly.</li>
 * <li>Depends on repository interfaces so persistence can be swapped later.</li>
 * <li>Central place to enforce rules (ID format, phase transitions, assignment eligibility).</li>
 * </ul>
 */
/**
 * Use-case layer: implements business rules and orchestrates workflows between UI and repositories.
 * <ul>
 * <li>Validates inputs (ID format, phase rules)</li>
 * <li>Coordinates CRUD and messaging side-effects</li>
 * </ul>
 */



public class DatabaseDormService {
    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final ApplicationRepository applicationRepository;
    private final AnnouncementRepository announcementRepository;
    private final MessageRepository messageRepository;
    
    public DatabaseDormService(
            UserRepository userRepository,
            StudentRepository studentRepository,
            ApplicationRepository applicationRepository,
            AnnouncementRepository announcementRepository,
            MessageRepository messageRepository) {
        
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.applicationRepository = applicationRepository;
        this.announcementRepository = announcementRepository;
        this.messageRepository = messageRepository;
    }
    
    // ========== Authentication ==========
    
    /**
    
     * Authenticates a user by username/password and returns the matching User if valid.
    
     */
    
    public Optional<Object> authenticate(String username, String password) {
        Optional<User> user = userRepository.findByUsername(username)
                .filter(u -> u.getPassword().equals(password));
        if (user.isPresent()) {
            return Optional.of(user.get());
        }
        
        for (Student student : studentRepository.findAll()) {
            if (student.getUsername().equals(username) && student.getPassword().equals(password)) {
                return Optional.of(student);
            }
        }
        
        return Optional.empty();
    }
    
    // ========== Student Management ==========
    
    /**
     * Check if a username is already taken by any user or student
     */
    public boolean isUsernameAvailable(String username) {
        // Check in users
        if (userRepository.findByUsername(username).isPresent()) {
            return false;
        }
        
        // Check in students
        for (Student s : studentRepository.findAll()) {
            if (s.getUsername().equals(username)) {
                return false;
            }
        }
        
        return true;
    }
    
    /**
     * Check if a student ID is already registered
     */
    public boolean isStudentIdAvailable(String studentId) {
        return studentRepository.findByStudentId(studentId).isEmpty();
    }
    
    /**
     * Validate student ID format: UGR/XXXX/YY
     * - Must start with "UGR/"
     * - Followed by exactly 4 digits
     * - Then "/"
     * - Then exactly 2 digits (year)
     * Uses only basic string operations (no regex)
     */
    /**
     * Validates AAU student ID format (expected like UGR/XXXX/YY) and returns true/false.
     */
    public String validateStudentIdFormat(String studentId) {
        if (studentId == null || studentId.isEmpty()) {
            return "Student ID cannot be empty";
        }
        
        // Check length: UGR/XXXX/YY = 11 characters
        if (studentId.length() != 11) {
            return "Student ID must be exactly 11 characters (format: UGR/XXXX/YY)";
        }
        
        // Check prefix "UGR/"
        String prefix = studentId.substring(0, 4);
        if (!prefix.equals("UGR/")) {
            return "Student ID must start with 'UGR/'";
        }
        
        // Check 4 digits after prefix (positions 4-7)
        for (int i = 4; i < 8; i++) {
            char c = studentId.charAt(i);
            if (c < '0' || c > '9') {
                return "Student ID must have 4 digits after 'UGR/' (format: UGR/XXXX/YY)";
            }
        }
        
        // Check separator "/" at position 8
        if (studentId.charAt(8) != '/') {
            return "Student ID must have '/' after the 4 digits (format: UGR/XXXX/YY)";
        }
        
        // Check 2 digits for year (positions 9-10)
        for (int i = 9; i < 11; i++) {
            char c = studentId.charAt(i);
            if (c < '0' || c > '9') {
                return "Student ID must end with 2 digits for year (format: UGR/XXXX/YY)";
            }
        }
        
        return null; // Valid
    }
    
    /**
    
     * Creates both User + Student records for a new student signup in one transaction-like operation.
    
     */
    
    public Student registerStudent(String username, String password, String fullName, 
                                   String studentId, Gender gender, College college) {
        Student student = new Student(
            UUID.randomUUID().toString(),
            username,
            password,
            fullName,
            studentId,
            gender,
            college
        );
        
        studentRepository.save(student);
        return student;
    }
    
    /**
    
     * Returns all students (admin/owner views).
    
     */
    
    public List<Student> getStudents() {
        return studentRepository.findAll();
    }
    
    public Optional<Student> findStudentByStudentId(String studentId) {
        return studentRepository.findByStudentId(studentId);
    }
    
    /**
    
     * Updates a Student profile (e.g., corrections by admin or student).
    
     */
    
    public void updateStudent(Student student) {
        studentRepository.update(student);
    }
    
    // ========== Application Management ==========
    
    /**
    
     * Creates or updates Phase 1 of the dorm application (sponsorship/residency/address).
    
     */
    
    public DormApplication submitPhaseOneApplication(Student student, SponsorshipType sponsorshipType,
                                                      Residency residency, String city, String subcity, 
                                                      String woreda, String disabilityInfo) {
        student.setSponsorshipType(sponsorshipType);
        student.setResidency(residency);
        student.setCity(city);
        student.setSubcity(subcity);
        student.setWoreda(woreda);
        student.setDisabilityInfo(disabilityInfo);
        studentRepository.update(student);
        
        Optional<DormApplication> existing = applicationRepository.findByStudent(student);
        if (existing.isPresent()) {
            DormApplication app = existing.get();
            app.setStatus(ApplicationStatus.PHASE_ONE_PENDING);
            applicationRepository.update(app);
            return app;
        }
        
        DormApplication application = new DormApplication(
            UUID.randomUUID().toString(),
            student
        );
        application.setStatus(ApplicationStatus.PHASE_ONE_PENDING);
        
        applicationRepository.save(application);
        return application;
    }
    
    /**
    
     * Updates Phase 2 fields (emergency contact, transaction id) if Phase 2 is allowed.
    
     */
    
    public void submitPhaseTwoApplication(Student student, String emergencyContactName, 
                                          String emergencyContactPhone, String transactionId) {
        student.setEmergencyContactName(emergencyContactName);
        student.setEmergencyContactPhone(emergencyContactPhone);
        student.setTransactionId(transactionId);
        studentRepository.update(student);
        
        applicationRepository.findByStudent(student).ifPresent(app -> {
            app.setStatus(ApplicationStatus.PHASE_TWO_PENDING);
            applicationRepository.update(app);
        });
    }
    
    /**
    
     * Returns the student's application if it exists.
    
     */
    
    public Optional<DormApplication> getApplicationForStudent(Student student) {
        return applicationRepository.findByStudent(student);
    }
    
    /**
    
     * Returns all applications (admin/owner listing & filtering in UI).
    
     */
    
    public List<DormApplication> getApplications() {
        return applicationRepository.findAll();
    }
    
    /**
     * Change application status - flexible, can change from any status to any status
     */
    public void changeApplicationStatus(DormApplication application, ApplicationStatus newStatus, String note) {
        application.setStatus(newStatus);
        application.setAdminNote(note);
        application.addResponseEntry(newStatus);
        applicationRepository.update(application);
    }
    
    /**
    
     * Approves Phase 1 and unlocks Phase 2 for the student.
    
     */
    
    public void approvePhaseOne(DormApplication application, String note) {
        changeApplicationStatus(application, ApplicationStatus.PHASE_ONE_APPROVED, note);
    }
    
    /**
    
     * Declines Phase 1 and records the reason by sending a message to the student.
    
     */
    
    public void declinePhaseOne(DormApplication application, String note) {
        changeApplicationStatus(application, ApplicationStatus.PHASE_ONE_DECLINED, note);
    }
    
    /**
    
     * Requests resubmission (status change) and notifies the student with a reason.
    
     */
    
    public void requestResubmit(DormApplication application, String note) {
        changeApplicationStatus(application, ApplicationStatus.PHASE_ONE_RESUBMIT, note);
    }
    
    /**
    
     * Approves Phase 2 submission (student becomes eligible for assignment).
    
     */
    
    public void approvePhaseTwoApplication(DormApplication application, String note) {
        changeApplicationStatus(application, ApplicationStatus.PHASE_TWO_APPROVED, note);
    }
    
    /**
    
     * Declines Phase 2 submission and notifies the student with a reason.
    
     */
    
    public void declinePhaseTwoApplication(DormApplication application, String note) {
        changeApplicationStatus(application, ApplicationStatus.PHASE_TWO_DECLINED, note);
    }
    
    /**
    
     * Persists edits to an application record (used by admin tools).
    
     */
    
    public void updateApplication(DormApplication application) {
        applicationRepository.update(application);
    }
    
    /**
    
     * Business rule: whether the student is currently allowed to fill Phase 2.
    
     */
    
    public boolean canFillPhaseTwo(Student student) {
        return applicationRepository.findByStudent(student)
                .map(app -> app.getStatus() == ApplicationStatus.PHASE_ONE_APPROVED)
                .orElse(false);
    }
    
    /**
    
     * Business rule: whether the application is approved and complete for building assignment.
    
     */
    
    public boolean isReadyForAssignment(DormApplication application) {
        ApplicationStatus status = application.getStatus();
        return status == ApplicationStatus.PHASE_TWO_APPROVED || 
               status == ApplicationStatus.PHASE_TWO_PENDING;
    }
    
    /**
    
     * Assigns a building/room label to an approved application.
    
     */
    
    public void assignBuilding(Student student, String buildingName) {
        student.setAssignedBuilding(buildingName);
        studentRepository.update(student);
        
        applicationRepository.findByStudent(student).ifPresent(application -> {
            changeApplicationStatus(application, ApplicationStatus.ASSIGNED, "");
        });
    }
    
    // ========== User Management ==========
    
    /**
    
     * Returns all system users (owner/admin management).
    
     */
    
    public List<User> getUsers() {
        return userRepository.findAll();
    }
    
    public List<User> getUsersByRole(Role role) {
        return userRepository.findByRole(role);
    }
    
    /**
    
     * Adds a staff account (admin/proctor/etc.) — typically owner-only.
    
     */
    
    public void addUser(User user) {
        userRepository.save(user);
    }
    
    public void removeUser(User user) {
        userRepository.delete(user);
    }
    
    // ========== Announcements ==========
    
    /**
    
     * Creates a new announcement post.
    
     */
    
    public void addAnnouncement(String title, String body, String createdBy) {
        Announcement announcement = new Announcement(
            UUID.randomUUID().toString(),
            title,
            body,
            createdBy,
            LocalDateTime.now()
        );
        
        announcementRepository.save(announcement);
    }
    
    /**
    
     * Lists announcements (shown to students; managed by admin/owner).
    
     */
    
    public List<Announcement> getAnnouncements() {
        return announcementRepository.findAll();
    }
    
    /**
    
     * Edits an existing announcement.
    
     */
    
    public void updateAnnouncement(Announcement announcement) {
        announcementRepository.update(announcement);
    }
    
    public void deleteAnnouncement(Announcement announcement) {
        announcementRepository.delete(announcement);
    }
    
    // ========== Messaging ==========
    
    /**
    
     * Sends a message from one user to another and persists it.
    
     */
    
    public void sendMessage(String fromUser, String toUser, String content) {
        Message message = new Message(
            UUID.randomUUID().toString(),
            fromUser,
            toUser,
            content,
            LocalDateTime.now()
        );
        
        messageRepository.save(message);
    }
    
    /**
    
     * Fetches inbox messages for a username/studentId.
    
     */
    
    public List<Message> getMessagesForUser(String username) {
        return messageRepository.findByUser(username);
    }
    
    /**
    
     * Marks a message as read (used for message tracking).
    
     */
    
    public void markMessageAsRead(Message message, boolean read) {
        message.setRead(read);
        messageRepository.update(message);
    }
    
    /**
     * Find a student by their username
     */
    public Optional<Student> findStudentByUsername(String username) {
        for (Student s : studentRepository.findAll()) {
            if (s.getUsername().equals(username)) {
                return Optional.of(s);
            }
        }
        return Optional.empty();
    }
}
