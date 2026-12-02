package application;

import calendar.CalendarEvent;
import calendar.CalendarExportGateway;
import domain.RecurrencePattern;
import domain.AvailabilityCsv;
import domain.Appointment;
import domain.AdministrativeStaff;
import domain.AuthorizedClinicStaff;
import domain.ClinicalRecord;
import domain.Consultation;
import domain.DateRange;
import domain.ExternalPhysician;
import domain.HealthcareProfessional;
import domain.Insurance;
import domain.MedicalService;
import domain.MedicalSpecialty;
import domain.Patient;
import domain.Referral;
import domain.ReferralPriority;
import domain.ReferralStatus;
import domain.ReferralType;
import domain.Resource;
import domain.ResourceType;
import domain.TimeSlot;
import domain.User;
import domain.AppointmentStatus;
import domain.WaitlistEntry;
import domain.catalog.WaitlistCatalog;
import domain.catalog.AppointmentCatalog;
import domain.catalog.PatientCatalog;
import domain.catalog.ReferralCatalog;
import domain.catalog.ResourceCatalog;
import domain.catalog.ServiceCatalog;
import domain.catalog.SpecialtyCatalog;
import domain.catalog.StaffCatalog;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import java.time.Duration;
import java.time.LocalTime;
import java.sql.SQLException;
import domain.ActivityLog;
import java.time.LocalDateTime;
import persistence.ActivityLogMapper;
import persistence.AppointmentMapper;
import persistence.ConsultationMapper;
import persistence.Database;
import persistence.ExternalPhysicianMapper;
import persistence.MedicalServiceMapper;
import persistence.PatientMapper;
import persistence.ReferralMapper;
import persistence.ResourceMapper;
import persistence.SpecialtyMapper;
import persistence.StaffMapper;
import persistence.TimeSlotMapper;
import persistence.WaitlistEntryMapper;

// Controller: Receives the system operations from the UI
public class Console {
    private PatientCatalog patientCatalog;
    private StaffCatalog staffCatalog;
    private SpecialtyCatalog specialtyCatalog;
    private ServiceCatalog serviceCatalog;
    private ReferralCatalog referralCatalog;
    private AppointmentCatalog appointmentCatalog;
    private AvailabilityCsv availabilityCsv;
    private WaitlistCatalog waitlistCatalog;
    private ResourceCatalog resourceCatalog;
    private User currentUser;
    private HealthcareProfessional currentProfessional;
    private Database database;

    public Console(PatientCatalog patientCatalog, StaffCatalog staffCatalog,
                   SpecialtyCatalog specialtyCatalog, ServiceCatalog serviceCatalog,
                   ReferralCatalog referralCatalog, AppointmentCatalog appointmentCatalog,
                   AvailabilityCsv availabilityCsv) {
        this(patientCatalog, staffCatalog, specialtyCatalog, serviceCatalog, referralCatalog, appointmentCatalog,
                availabilityCsv, null);
    }

    public Console(PatientCatalog patientCatalog, StaffCatalog staffCatalog,
                   SpecialtyCatalog specialtyCatalog, ServiceCatalog serviceCatalog,
                   ReferralCatalog referralCatalog, AppointmentCatalog appointmentCatalog,
                   AvailabilityCsv availabilityCsv, Database database) {
        this(patientCatalog, staffCatalog, specialtyCatalog, serviceCatalog, referralCatalog, appointmentCatalog,
                availabilityCsv, new WaitlistCatalog(), database);
    }

    public Console(PatientCatalog patientCatalog, StaffCatalog staffCatalog,
                   SpecialtyCatalog specialtyCatalog, ServiceCatalog serviceCatalog,
                   ReferralCatalog referralCatalog, AppointmentCatalog appointmentCatalog,
                   AvailabilityCsv availabilityCsv, WaitlistCatalog waitlistCatalog, Database database) {
        this(patientCatalog, staffCatalog, specialtyCatalog, serviceCatalog, referralCatalog, appointmentCatalog,
                availabilityCsv, waitlistCatalog, new ResourceCatalog(), database);
    }

    // Saves every change to the database
    public Console(PatientCatalog patientCatalog, StaffCatalog staffCatalog,
                   SpecialtyCatalog specialtyCatalog, ServiceCatalog serviceCatalog,
                   ReferralCatalog referralCatalog, AppointmentCatalog appointmentCatalog,
                   AvailabilityCsv availabilityCsv, WaitlistCatalog waitlistCatalog,
                   ResourceCatalog resourceCatalog, Database database) {
        this.database = database;
        this.resourceCatalog = resourceCatalog;
        this.waitlistCatalog = Objects.requireNonNull(waitlistCatalog);
        this.patientCatalog = Objects.requireNonNull(patientCatalog);
        this.staffCatalog = Objects.requireNonNull(staffCatalog);
        this.specialtyCatalog = Objects.requireNonNull(specialtyCatalog);
        this.serviceCatalog = Objects.requireNonNull(serviceCatalog);
        this.referralCatalog = Objects.requireNonNull(referralCatalog);
        this.appointmentCatalog = Objects.requireNonNull(appointmentCatalog);
        this.availabilityCsv = Objects.requireNonNull(availabilityCsv);
    }

    // Ids are unique across staff and patients, so one login works for every role
    public void login(int id, String password) {
        currentUser = null;
        User user = findUser(id);
        if (user == null) throw new IllegalArgumentException("Invalid id or password.");
        user.login(id, password);
        currentUser = user;
        log(currentUser, "Logged in");
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public void logout() {
        if (currentUser != null) {
            log(currentUser, "Logged out");
        }
        currentUser = null;
        currentProfessional = null;
    }

    // Anyone can create the first administrator; after that only administrative staff can add staff
    public AdministrativeStaff registerStaff(int id, String password, String firstName, String lastName) {
        if (hasAdministrator()) {
            requireAdmin();
        }
        requireId(id);
        if (findUser(id) != null) {
            throw new IllegalArgumentException("A user already has that id.");
        }
        requiredText(password, "Password");
        AdministrativeStaff staff = new AdministrativeStaff(id, password,
                requiredText(firstName, "First name"), requiredText(lastName, "Last name"));
        staffCatalog.add(staff);
        if (database != null) {
            try {
                database.begin();
                new StaffMapper(database).insert(staff);
                log(currentUser == null ? staff : currentUser, "Added staff " + staff.getId() + " (" + staff.getFullName() + ")");
                database.commit();
            } catch (SQLException e) {
                throw saveFailed(e);
            }
        }
        return staff;
    }

    public Patient registerPatient(int id, String password, String firstName, String lastName,
                                   LocalDate birthDate, String phone, Insurance insurance) {
        requireAdmin();
        requireId(id);
        if (findUser(id) != null) {
            throw new IllegalArgumentException("A user already has that id.");
        }
        if (birthDate == null) throw new IllegalArgumentException("Date of birth is required.");
        if (insurance != null) requiredText(insurance.getHealthInsuranceNum(), "Insurance number");
        requiredText(password, "Password");
        Patient patient = new Patient(id, password,
                requiredText(firstName, "First name"), requiredText(lastName, "Last name"),
                birthDate, requiredText(phone, "Phone number"));
        if (insurance != null) patient.addInsurance(insurance);
        patientCatalog.add(patient);
        if (database != null) {
            try {
                database.begin();
                new PatientMapper(database).insert(patient);
                log(currentUser, "Registered patient " + patient.getId() + " (" + patient.getFullName() + ")");
                database.commit();
            } catch (SQLException e) {
                throw saveFailed(e);
            }
        }
        return patient;
    }

    // First run: saves the predefined resources, so services can be registered with them
    public void registerPredefinedResources() {
        if (!resourceCatalog.getAll().isEmpty()) {
            return;
        }
        for (Resource resource : ResourceCatalog.predefinedResources()) {
            registerResource(resource.getType(), resource.getName());
        }
    }

    // A room, piece of equipment or human role that services can need
    public Resource registerResource(ResourceType type, String name) {
        if (type == null) throw new IllegalArgumentException("Resource type is required.");
        Resource resource = new Resource(type, requiredText(name, "Resource name"));
        resourceCatalog.add(resource);
        if (database != null) {
            try {
                database.begin();
                new ResourceMapper(database).insert(resource);
                database.commit();
            } catch (SQLException e) {
                throw saveFailed(e);
            }
        }
        return resource;
    }

    // The predefined resources a service can need
    public List<Resource> getResources() {
        requireAdmin();
        return resourceCatalog.getAll();
    }

    public MedicalService registerService(String name, int duration, boolean requiresReferral, Resource... resources) {
        name = requiredText(name, "Service name");
        if (serviceCatalog.findService(name) != null) {
            throw new IllegalArgumentException("A service already has that name.");
        }
        MedicalService service = new MedicalService(name, duration, requiresReferral);
        for (Resource resource : resources) {
            if (!resourceCatalog.getAll().contains(resource)) {
                throw new IllegalArgumentException("Choose resources from the predefined list.");
            }
            service.addResource(resource);
        }
        serviceCatalog.add(service);
        if (database != null) {
            try {
                database.begin();
                new MedicalServiceMapper(database).insert(service);
                database.commit();
            } catch (SQLException e) {
                throw saveFailed(e);
            }
        }
        return service;
    }

    // Record an existing external referral; this does not send or issue a referral.
    public Referral recordReferral(Patient patient, MedicalSpecialty specialty, ExternalPhysician physician,
                                   String reason, ReferralPriority priority, ReferralType type, boolean confirmed) {
        requireAdmin();
        if (patient == null || !patientCatalog.getAll().contains(patient)) {
            throw new IllegalArgumentException("Patient not found.");
        }
        if (specialty == null || !specialtyCatalog.getAll().contains(specialty)) {
            throw new IllegalArgumentException("Specialty not found. Import professional availability first.");
        }
        if (physician == null || priority == null || type == null) {
            throw new IllegalArgumentException("Referring physician, priority and type are required.");
        }
        requiredText(physician.getLicenseNumber(), "Referring physician licence");
        requiredText(physician.getName(), "Referring physician name");
        Referral referral = new Referral(requiredText(reason, "Clinical reason"), priority, type,
                patient, specialty, null, physician);
        if (confirmed) referral.setStatus(ReferralStatus.CONFIRMED);
        referralCatalog.add(referral);
        if (database != null) {
            try {
                database.begin();
                new ExternalPhysicianMapper(database).insert(physician);
                new ReferralMapper(database).insert(referral);
                log(currentUser, "Recorded referral " + referral.getId() + " for patient " + patient.getId()+ " to " + specialty.getName());
                database.commit();
            } catch (SQLException e) {
                throw saveFailed(e);
            }
        }
        return referral;
    }

    public Referral issueReferral(Patient patient, MedicalSpecialty specialty, HealthcareProfessional professional,
                                  String reason, ReferralPriority priority, ReferralType type) {
        HealthcareProfessional issuer = requireProfessional();
        if (patient == null || !patientCatalog.getAll().contains(patient)) {
            throw new IllegalArgumentException("Patient not found.");
        }
        if (specialty != null && !specialtyCatalog.getAll().contains(specialty)) {
            throw new IllegalArgumentException("Specialty not found.");
        }
        if (professional != null && !staffCatalog.getAll().contains(professional)) {
            throw new IllegalArgumentException("Requested professional not found.");
        }
        if (priority == null || type == null) {
            throw new IllegalArgumentException("Referral priority and type are required.");
        }
        Referral referral = new Referral(requiredText(reason, "Clinical reason"), priority, type,
                patient, specialty, professional, issuer);
        if (professional != null && !referral.matchesTarget(professional)) {
            throw new IllegalArgumentException("The requested professional does not match the selected specialty.");
        }
        referral.setStatus(ReferralStatus.CONFIRMED);
        if (database != null) {
            try {
                database.begin();
                new ReferralMapper(database).insert(referral);
                log(issuer, "Issued referral " + referral.getId() + " for patient " + patient.getId());
                database.commit();
            } catch (SQLException e) {
                throw saveFailed(e);
            }
        }
        referralCatalog.add(referral);
        return referral;
    }

    public List<MedicalService> getServices() {
        requireLogin();
        return serviceCatalog.getAll();
    }

    public MedicalSpecialty findSpecialty(String name) {
        requireLogin();
        MedicalSpecialty specialty = specialtyCatalog.findSpecialty(requiredText(name, "Specialty"));
        if (specialty == null) throw new IllegalArgumentException("Specialty not found: " + name);
        return specialty;
    }

    private static void requireId(int id) {
        if (id <= 0) throw new IllegalArgumentException("Id must be a positive integer.");
    }

    private static String requiredText(String text, String field) {
        if (text == null || text.isBlank()) throw new IllegalArgumentException(field + " is required.");
        return text.trim();
    }

    // Viewing a patient's record is logged to protect confidentiality
    public Patient searchPatient(String insuranceNumber) {
        requireStaff();
        Patient patient = patientCatalog.findPatient(insuranceNumber);
        if (patient != null) {
            log(currentUser, "Looked up patient " + patient.getId());
        }
        return patient;
    }

    public Patient searchPatient(int id) {
        requireStaff();
        Patient patient = patientCatalog.findPatient(id);
        if (patient != null) {
            log(currentUser, "Looked up patient " + patient.getId());
        }
        return patient;
    }

    public List<TimeSlot> searchAvailability(String professional, MedicalSpecialty specialty, DateRange range) {
        requireLogin();
        if (range == null) throw new IllegalArgumentException("A date range is required.");
        List<TimeSlot> available = new ArrayList<>();
        for (HealthcareProfessional hcp : staffCatalog.findProfessionals(professional, specialty)) {
            available.addAll(hcp.getSchedule().findAvailable(range));
        }
        available.sort(Comparator.comparing(TimeSlot::getDate)
                .thenComparing(TimeSlot::getStartTime)
                .thenComparing(slot -> slot.getProfessional().getFullName()));
        return available;
    }

    public Appointment requestAppointment(Patient patient, HealthcareProfessional professional,
                                          TimeSlot slot, MedicalService service) {
        requireLogin();
        // A patient can only request an appointment for themselves
        if (currentUser instanceof Patient && patient != currentUser) {
            throw new IllegalStateException("Patients can only request appointments for themselves.");
        }
        Appointment appointment = book(patient, professional, slot, service);
        if (database != null) {
            try {
                database.begin();
                new TimeSlotMapper(database).update(slot);
                new AppointmentMapper(database).insert(appointment);
                log(currentUser, "Booked appointment " + appointment.getId() + " for patient " + patient.getId()
                        + " with " + professional.getFullName() + " on " + slot);
                database.commit();
            } catch (SQLException e) {
                throw saveFailed(e);
            }
        }
        return appointment;
    }

    public List<Appointment> findAppointmentsToConfirm(Patient patient) {
        requireLogin();
        if (patient == null || !patientCatalog.getAll().contains(patient)) {
            throw new IllegalArgumentException("Patient not found.");
        }
        List<Appointment> requested = findActiveAppointments(patient);
        requested.removeIf(appointment -> appointment.getStatus() != AppointmentStatus.REQUESTED);
        return requested;
    }

    public Appointment confirmAppointment(Appointment appointment) {
        requireLogin();
        if (appointment == null || !appointmentCatalog.getAll().contains(appointment)) {
            throw new IllegalArgumentException("Appointment not found.");
        }
        if (currentUser instanceof Patient && appointment.getPatient() != currentUser) {
            throw new IllegalStateException("Patients can only confirm their own appointments.");
        }
        if (appointment.getStatus() != AppointmentStatus.REQUESTED) {
            throw new IllegalStateException("Only requested appointments can be confirmed.");
        }

        // The request already reserved the slot and resources.
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        if (database == null) return appointment;

        boolean saved = false;
        try {
            database.begin();
            new AppointmentMapper(database).update(appointment);
            log(currentUser, "Confirmed appointment " + appointment.getId());
            database.commit();
            saved = true;
        } catch (SQLException e) {
            throw saveFailed(e);
        } finally {
            if (!saved) appointment.setStatus(AppointmentStatus.REQUESTED);
        }
        return appointment;
    }

    public Appointment rescheduleAppointment(Appointment appointment, TimeSlot newSlot) {
        requireLogin();
        if (appointment == null || !appointmentCatalog.getAll().contains(appointment)) {
            throw new IllegalArgumentException("Appointment not found.");
        }
        if (currentUser instanceof Patient && appointment.getPatient() != currentUser) {
            throw new IllegalStateException("Patients can only reschedule their own appointments.");
        }
        TimeSlot oldSlot = appointment.getTimeSlot();
        appointmentCatalog.rescheduleAppointment(appointment, newSlot);
        if (database == null) return appointment;

        boolean saved = false;
        try {
            database.begin();
            new AppointmentMapper(database).updateTimeSlot(appointment);
            TimeSlotMapper slots = new TimeSlotMapper(database);
            slots.update(newSlot);
            slots.update(oldSlot);
            log(currentUser, "Rescheduled appointment " + appointment.getId() + " from " + oldSlot + " to " + newSlot);
            database.commit();
            saved = true;
        } catch (SQLException e) {
            throw saveFailed(e);
        } finally {
            if (!saved) appointment.moveToSlot(oldSlot);
        }
        return appointment;
    }

    public int exportCalendar(HealthcareProfessional professional, LocalDate startDate, Path target) throws IOException {
        requireAdmin();
        if (professional == null || !staffCatalog.getAll().contains(professional)) {
            throw new IllegalArgumentException("Healthcare professional not found.");
        }
        return writeCalendar(appointment -> appointment.getProfessional() == professional, startDate, target);
    }

    public int exportCalendar(Patient patient, LocalDate startDate, Path target) throws IOException {
        requireAdmin();
        if (patient == null || !patientCatalog.getAll().contains(patient)) {
            throw new IllegalArgumentException("Patient not found.");
        }
        return writeCalendar(appointment -> appointment.getPatient() == patient, startDate, target);
    }

    public int exportCalendar(ReferralType referralType, LocalDate startDate, Path target) throws IOException {
        requireAdmin();
        if (referralType == null) {
            throw new IllegalArgumentException("Referral type is required.");
        }
        return writeCalendar(appointment -> appointment.getReferral() != null
                && appointment.getReferral().getType() == referralType, startDate, target);
    }

    private int writeCalendar(Predicate<Appointment> matches, LocalDate startDate, Path target) throws IOException {
        LocalDate from = startDate == null ? LocalDate.now(CalendarExportGateway.CLINIC_ZONE) : startDate;
        List<CalendarEvent> events = new ArrayList<>();
        for (Appointment appointment : appointmentCatalog.findCalendarAppointments(from)) {
            if (!matches.test(appointment)) continue;
            TimeSlot slot = appointment.getTimeSlot();
            String key = "soen342-appointment:" + appointment.getId();
            UUID uid = appointment.getId() > 0 ? UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8))
                    : UUID.randomUUID();
            events.add(new CalendarEvent(uid + "@soen342.local",
                    slot.getDate().atTime(slot.getStartTime()), slot.getDate().atTime(slot.getEndTime())));
        }
        if (!events.isEmpty()) new CalendarExportGateway().write(events, target);
        return events.size();
    }

    public Appointment findAppointment(Patient patient) {
        requireAdmin();
        if (patient == null || !patientCatalog.getAll().contains(patient)) {
            throw new IllegalArgumentException("Patient not found.");
        }
        return appointmentCatalog.findAppointment(patient, LocalDate.now());
    }

    public void registerPatientArrival(Appointment appointment, LocalTime arrivalTime) {
        requireAdmin();
        if (appointment == null || !appointmentCatalog.getAll().contains(appointment)) {
            throw new IllegalArgumentException("Appointment not found.");
        }
        if (!appointment.getTimeSlot().getDate().equals(LocalDate.now())) {
            throw new IllegalArgumentException("Arrival can only be recorded on the appointment day.");
        }
        AppointmentStatus previousStatus = appointment.getStatus();
        if (previousStatus != AppointmentStatus.REQUESTED && previousStatus != AppointmentStatus.CONFIRMED) {
            throw new IllegalStateException("Cannot record arrival for an appointment with status " + previousStatus + ".");
        }
        if (arrivalTime == null) {
            throw new IllegalArgumentException("Arrival time is required.");
        }
        LocalTime previousArrival = appointment.getArrivalTime();
        appointment.setArrivalTime(arrivalTime);
        appointment.setStatus(AppointmentStatus.ARRIVED);
        if (database == null) return;

        boolean saved = false;
        try {
            database.begin();
            new AppointmentMapper(database).update(appointment);
            log(currentUser, "Recorded arrival for appointment " + appointment.getId());
            database.commit();
            saved = true;
        } catch (SQLException e) {
            throw saveFailed(e);
        } finally {
            if (!saved) {
                appointment.setArrivalTime(previousArrival);
                appointment.setStatus(previousStatus);
            }
        }
    }

    // Record Clinical Information step 1: the logged in professional's appointments whose patient has arrived
    public List<Appointment> getArrivedAppointments() {
        HealthcareProfessional professional = requireProfessional();
        List<Appointment> arrived = new ArrayList<>();
        for (Appointment appointment : appointmentCatalog.getAll()) {
            if (appointment.getProfessional() == professional && appointment.getStatus() == AppointmentStatus.ARRIVED) {
                // Sort in time order
                int i = 0;
                while (i < arrived.size() && !startOf(arrived.get(i)).isAfter(startOf(appointment))) {
                    i++;
                }
                arrived.add(i, appointment);
            }
        }
        return arrived;
    }

    // The date and start time of the appointment
    private static LocalDateTime startOf(Appointment appointment) {
        TimeSlot slot = appointment.getTimeSlot();
        return slot.getDate().atTime(slot.getStartTime());
    }

    // Record Clinical Information step 2: records the consultation, then closes and finalizes the appointment
    public Consultation recordClinicalInformation(Appointment appointment, String observations, String diagnoses, String treatmentRecommendations, String followUpRequirements, String additionalNotes) {
        HealthcareProfessional professional = requireProfessional();
        if (appointment == null || !appointmentCatalog.getAll().contains(appointment)) {
            throw new IllegalArgumentException("Appointment not found.");
        }
        if (appointment.getProfessional() != professional) {
            throw new IllegalStateException("You can only record clinical information for your own appointments.");
        }
        if (appointment.getStatus() != AppointmentStatus.ARRIVED) {
            throw new IllegalArgumentException("The patient has not arrived for this appointment (status: "
                    + appointment.getStatus() + ").");
        }
        ClinicalRecord record = new ClinicalRecord(optionalText(observations), optionalText(diagnoses), optionalText(treatmentRecommendations), optionalText(followUpRequirements));
        Consultation consultation = new Consultation(LocalDate.now(), appointment, record);
        appointment.setAdditionalNotes(optionalText(additionalNotes));
        appointment.setStatus(AppointmentStatus.COMPLETED);
        if (database != null) {
            try {
                database.begin();
                new ConsultationMapper(database).insert(consultation);
                new AppointmentMapper(database).update(appointment);
                log(currentUser, "Recorded consultation " + consultation.getId() + " and closed appointment "
                        + appointment.getId() + " for patient " + appointment.getPatient().getId());
                database.commit();
            } catch (SQLException e) {
                throw saveFailed(e);
            }
        }
        return consultation;
    }

    // Blank text is stored as null
    private static String optionalText(String text) {
        if (text == null || text.isBlank()) return null;
        return text.trim();
    }

    // Shared by Request Appointment and Accept Offer: checks every booking rule, then creates the appointment
    private Appointment book(Patient patient, HealthcareProfessional professional, TimeSlot slot, MedicalService service) {
        if (patient == null || !patientCatalog.getAll().contains(patient)) {
            throw new IllegalArgumentException("Patient not found. Register the patient before booking.");
        }
        if (professional == null || !staffCatalog.getAll().contains(professional)) {
            throw new IllegalArgumentException("Healthcare professional not found.");
        }
        if (service == null || !serviceCatalog.getAll().contains(service)) {
            throw new IllegalArgumentException("Medical service not found.");
        }
        if (!professional.getSchedule().canBook(slot, service)) {
            if (slot != null && slot.getDuration().toMinutes() < service.getDuration()) {
                throw new IllegalArgumentException("The time slot " + slot + " is too short for " + service + ".");
            }
            throw new IllegalArgumentException("The selected time slot is no longer available.");
        }
        Referral referral = referralCatalog.findRequiredReferral(patient, professional, service);
        if (service.requiresReferral() && referral == null) {
            throw new IllegalArgumentException("No confirmed referral matches this patient and the selected professional.");
        }
        return appointmentCatalog.createAppointment(patient, professional, slot, service, referral);
    }

    // Request Placement on Waitlist
    // New entries get the default priority; administrative staff change it with changeWaitlistPriority
    public WaitlistEntry requestWaitlistPlacement(Patient patient, HealthcareProfessional professional,
                                                  MedicalSpecialty specialty, DateRange dateRange) {
        requireLogin();
        // A patient can only place themselves on the waitlist
        if (currentUser instanceof Patient && patient != currentUser) {
            throw new IllegalStateException("Patients can only place themselves on the waitlist.");
        }
        if (patient == null || !patientCatalog.getAll().contains(patient)) {
            throw new IllegalArgumentException("Patient not found.");
        }
        WaitlistEntry entry = waitlistCatalog.createEntry(patient, professional, specialty, dateRange,
                WaitlistEntry.DEFAULT_PRIORITY);
        if (database != null) {
            try {
                database.begin();
                new WaitlistEntryMapper(database).insert(entry);
                log(currentUser, "Waitlisted patient " + patient.getId() + " (entry " + entry.getId() + ")");
                database.commit();
            } catch (SQLException e) {
                throw saveFailed(e);
            }
        }
        return entry;
    }

    // Plain lookup; selectProfessional() would change Make Availability's state
    public HealthcareProfessional findProfessional(String licenseNumber) {
        requireLogin();
        HealthcareProfessional hcp = staffCatalog.findProfessionalByLicense(requiredText(licenseNumber, "License number"));
        if (hcp == null) throw new IllegalArgumentException("No healthcare professional with license number " + licenseNumber + ".");
        return hcp;
    }

    public List<WaitlistEntry> getWaitlist() {
        requireStaff();
        return waitlistCatalog.getWaiting();
    }

    public WaitlistEntry findWaitlistEntry(int id) {
        requireStaff();
        WaitlistEntry entry = waitlistCatalog.findEntry(id);
        if (entry == null) throw new IllegalArgumentException("No waitlist entry with id " + id + ".");
        return entry;
    }

    // Identify Eligible Waitlisted Patients, highest priority first
    public List<WaitlistEntry> identifyEligibleWaitlistedPatients(TimeSlot slot) {
        requireStaff();
        if (slot == null) throw new IllegalArgumentException("A time slot is required.");
        return waitlistCatalog.findEligible(slot);
    }

    // Offer Appointment: returns the entry so staff can phone the patient. Nothing changes yet
    public WaitlistEntry offerAppointment(WaitlistEntry entry, TimeSlot slot) {
        requireAdmin();
        requireEligible(entry, slot);
        log(currentUser, "Offered " + slot + " to waitlist entry " + entry.getId());
        return entry;
    }

    // The patient accepted the offer on the phone: book and confirm the appointment
    public Appointment acceptOffer(WaitlistEntry entry, TimeSlot slot, MedicalService service) {
        requireAdmin();
        requireEligible(entry, slot);
        Appointment appointment = book(entry.getPatient(), slot.getProfessional(), slot, service);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        entry.fulfil();
        if (database != null) {
            try {
                database.begin();
                new TimeSlotMapper(database).update(slot);
                new AppointmentMapper(database).insert(appointment);
                new WaitlistEntryMapper(database).update(entry);
                log(currentUser, "Waitlist entry " + entry.getId() + " accepted appointment " + appointment.getId());
                database.commit();
            } catch (SQLException e) {
                throw saveFailed(e);
            }
        }
        return appointment;
    }

    public void removeFromWaitlist(WaitlistEntry entry) {
        requireAdmin();
        requireEntry(entry);
        entry.remove();
        saveEntry(entry, "Removed waitlist entry " + entry.getId());
    }

    public WaitlistEntry changeWaitlistPriority(WaitlistEntry entry, int newPriority) {
        requireAdmin();
        requireEntry(entry);
        entry.changePriority(newPriority);
        saveEntry(entry, "Changed priority of waitlist entry " + entry.getId() + " to " + newPriority);
        return entry;
    }

    // ---------- Workstream B: cancel appointment ----------

    // Appointments the patient can still cancel, earliest first
    public List<Appointment> findActiveAppointments(Patient patient) {
        requireLogin();
        if (currentUser instanceof Patient && patient != currentUser) {
            throw new IllegalStateException("Patients can only see their own appointments.");
        }
        return appointmentCatalog.findActiveAppointments(patient);
    }

    // Cancel Appointment: frees the time slot, then includes Identify Eligible Waitlisted Patients.
    // A patient gets an empty list back, because patients do not see the waitlist
    public List<WaitlistEntry> cancelAppointment(Appointment appointment) {
        requireLogin();
        if (appointment == null || !appointmentCatalog.getAll().contains(appointment)) {
            throw new IllegalArgumentException("Appointment not found.");
        }
        if (currentUser instanceof Patient && appointment.getPatient() != currentUser) {
            throw new IllegalStateException("Patients can only cancel their own appointments.");
        }
        appointment.cancel();
        if (database != null) {
            try {
                database.begin();
                new AppointmentMapper(database).update(appointment);
                new TimeSlotMapper(database).update(appointment.getTimeSlot());
                log(currentUser, "Cancelled appointment " + appointment.getId());
                database.commit();
            } catch (SQLException e) {
                throw saveFailed(e);
            }
        }
        List<WaitlistEntry> eligible = waitlistCatalog.findEligible(appointment.getTimeSlot());
        return currentUser instanceof Patient ? new ArrayList<>() : eligible;
    }

    private void requireEntry(WaitlistEntry entry) {
        if (entry == null || !waitlistCatalog.getAll().contains(entry)) {
            throw new IllegalArgumentException("Waitlist entry not found.");
        }
    }

    private void requireEligible(WaitlistEntry entry, TimeSlot slot) {
        requireEntry(entry);
        if (!entry.isEligibleFor(slot)) {
            throw new IllegalArgumentException("This time slot does not match the waitlist entry or is not available.");
        }
    }

    private void saveEntry(WaitlistEntry entry, String action) {
        if (database == null) return;
        try {
            database.begin();
            new WaitlistEntryMapper(database).update(entry);
            log(currentUser, action);
            database.commit();
        } catch (SQLException e) {
            throw saveFailed(e);
        }
    }

    // Make availability step 1: Choose who's schedule to add to
    public HealthcareProfessional selectProfessional(String licenseNumber){
        requireAdmin();
        HealthcareProfessional hcp = staffCatalog.findProfessionalByLicense(requiredText(licenseNumber, "License number"));
        if (hcp == null) {
            throw new IllegalArgumentException("No healthcare professional with license number " + licenseNumber + ".");
        }
        currentProfessional = hcp;
        return hcp;
    }

    // Make availability step 2: return time slots created
    public List<TimeSlot> makeAvailability(DateRange dateRange, RecurrencePattern pattern, LocalTime startTime, LocalTime endTime, Duration slotLength) {
        requireAdmin();
        if (currentProfessional == null) {
            throw new IllegalStateException("Select a healthcare professional first");
        }
        List<TimeSlot> created = currentProfessional.getSchedule().makeAvailability(dateRange, pattern, startTime, endTime, slotLength);
        if (database != null) {
            try {
                database.begin();
                TimeSlotMapper slotMapper = new TimeSlotMapper(database);
                for (TimeSlot slot : created) {
                    slotMapper.insert(slot);
                }
                log(currentUser, "Made " + created.size() + " time slot(s) available for "+ currentProfessional.getFullName());
                database.commit();
            } catch (SQLException e) {
                throw saveFailed(e);
            }
        }
        return created;
    }

    // Use cases open to every role
    private void requireLogin() {
        if (currentUser == null) {
            throw new IllegalStateException("Log in first.");
        }
    }

    // Use cases of the Authorized Clinic Staff actor
    private void requireStaff() {
        if (!(currentUser instanceof AuthorizedClinicStaff)) {
            throw new IllegalStateException("Log in as clinic staff first.");
        }
    }

    // Use cases of the Administrative Staff actor
    private void requireAdmin() {
        if (!(currentUser instanceof AdministrativeStaff)) {
            throw new IllegalStateException("Log in as administrative staff first.");
        }
    }

    // Use cases of the Healthcare Professional actor
    private HealthcareProfessional requireProfessional() {
        if (!(currentUser instanceof HealthcareProfessional)) {
            throw new IllegalStateException("Log in as a healthcare professional first.");
        }
        return (HealthcareProfessional) currentUser;
    }

    // The staff member or patient with that id, or null
    private User findUser(int id) {
        User user = staffCatalog.findStaff(id);
        if (user == null) {
            user = patientCatalog.findPatient(id);
        }
        return user;
    }

    public boolean hasAdministrator() {
        for (AuthorizedClinicStaff member : staffCatalog.getAll()) {
            if (member instanceof AdministrativeStaff) {
                return true;
            }
        }
        return false;
    }

    public int importAvailabilities(Path source) throws IOException {
        requireAdmin();
        try {
            return availabilityCsv.importAvailabilities(source);
        } finally {
            saveImported(source);
        }
    }

    // The import creates specialties, professionals and slots. The ones not saved yet have no id
    private void saveImported(Path source) {
        if (database == null) {
            return;
        }
        try {
            database.begin();
            SpecialtyMapper specialtyMapper = new SpecialtyMapper(database);
            for (MedicalSpecialty specialty : specialtyCatalog.getAll()) {
                if (specialty.getId() == 0) {
                    specialtyMapper.insert(specialty);
                }
            }
            StaffMapper staffMapper = new StaffMapper(database);
            TimeSlotMapper slotMapper = new TimeSlotMapper(database);
            int saved = 0;
            for (HealthcareProfessional hcp : staffCatalog.getHealthcareProfessionals()) {
                // A schedule id is 0 until it is saved
                if (hcp.getSchedule().getId() == 0) {
                    staffMapper.insert(hcp);
                }
                for (TimeSlot slot : hcp.getSchedule().getTimeSlots()) {
                    if (slot.getId() == 0) {
                        slotMapper.insert(slot);
                        saved++;
                    }
                }
            }
            log(currentUser, "Imported " + saved + " time slot(s) from " + source.getFileName());
            database.commit();
        } catch (SQLException e) {
            throw saveFailed(e);
        }
    }

    // Records who did what for accountability
    private void log(User user, String action) {
        if (database == null) {
            return;
        }
        try {
            new ActivityLogMapper(database).insert(new ActivityLog(user, action, LocalDateTime.now()));
        } catch (SQLException e) {
            throw saveFailed(e);
        }
    }

    // Cancels the unfinished transaction and reports the problem to the user
    private IllegalStateException saveFailed(SQLException e) {
        try {
            database.rollback();
        } catch (SQLException ignored) {
            // Nothing to do
        }
        return new IllegalStateException("Could not save to the database: " + e.getMessage());
    }

    // Every healthcare professional, e.g. to show their ids and licences after an import
    public List<HealthcareProfessional> getProfessionals() {
        requireAdmin();
        return staffCatalog.getHealthcareProfessionals();
    }

    public int exportAvailabilities(Path target) throws IOException {
        requireAdmin();
        return availabilityCsv.exportAvailabilities(target);
    }
}
