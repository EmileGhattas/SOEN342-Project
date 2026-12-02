package ui;

import application.Console;
import domain.Appointment;
import domain.AdministrativeStaff;
import domain.Consultation;
import domain.DateRange;
import domain.ExternalPhysician;
import domain.Insurance;
import domain.MedicalService;
import domain.MedicalSpecialty;
import domain.Patient;
import domain.PrivateInsurance;
import domain.RAMQ;
import domain.Referral;
import domain.ReferralPriority;
import domain.ReferralType;
import domain.Resource;
import domain.TimeSlot;
import domain.HealthcareProfessional;
import domain.User;
import domain.RecurrencePattern;
import domain.WaitlistEntry;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Scanner;

public class CommandLine {
    private Console console;
    private Scanner in;
    private PrintStream out;

    public CommandLine(Console console) {
        this(console, new Scanner(System.in), System.out);
    }

    public CommandLine(Console console, Scanner in, PrintStream out) {
        this.console = console;
        this.in = in;
        this.out = out;
    }

    public void run() {
        while (true) {
            try {
                out.println();
                boolean keepGoing;
                User user = console.getCurrentUser();
                if (user == null) keepGoing = loginMenu();
                else if (user instanceof Patient) keepGoing = patientMenu();
                else if (user instanceof AdministrativeStaff) keepGoing = adminMenu();
                else keepGoing = professionalMenu();
                if (!keepGoing) return;
            } catch (NoSuchElementException e) {
                out.println("Input closed.");
                return;
            } catch (NumberFormatException e) {
                out.println("Enter a whole number.");
            } catch (DateTimeParseException e) {
                out.println("Enter dates as YYYY-MM-DD and times as HH:MM, using valid calendar dates and times.");
            } catch (NoSuchFileException e) {
                out.println("File not found: " + Path.of(e.getFile()).toAbsolutePath());
            } catch (FileAlreadyExistsException e) {
                out.println("That file already exists. Choose a different filename.");
            } catch (IOException e) {
                out.println("Could not access file: " + e.getMessage());
            } catch (RuntimeException e) {
                out.println("Error: " + e.getMessage());
            }
        }
    }

    // Each menu returns false when the user quits
    private boolean loginMenu() {
        out.println("Not logged in");
        out.println("1. Log in");
        // Only offered while the system is empty
        boolean noAdmin = !console.hasAdministrator();
        if (noAdmin) out.println("2. Create the first administrator");
        out.println("0. Quit");
        String choice = read("Choice: ");
        if (choice.equals("0")) return false;
        if (choice.equals("1")) {
            int id = readInt("User id: ");
            console.login(id, readPassword("Password: "));
            out.println("Logged in as " + console.getCurrentUser() + ".");
        } else if (choice.equals("2") && noAdmin) {
            int id = readInt("Administrator id: ");
            String first = read("First name: ");
            String last = read("Last name: ");
            String password = readPassword("Password: ");
            console.registerStaff(id, password, first, last);
            out.println("Administrator created. Log in with id " + id + ".");
        } else {
            out.println("Unknown choice.");
        }
        return true;
    }

    private boolean patientMenu() {
        out.println("Patient: " + console.getCurrentUser());
        out.println("1. Search availability");
        out.println("2. Request appointment");
        out.println("3. Confirm appointment");
        out.println("4. Reschedule appointment");
        out.println("5. Cancel appointment");
        out.println("6. Request placement on waitlist");
        out.println("L. Log out");
        out.println("0. Quit");
        String choice = read("Choice: ");
        if (choice.equals("0")) return false;
        if (choice.equals("1")) searchSlots();
        else if (choice.equals("2")) bookAppointment();
        else if (choice.equals("3")) confirmAppointment();
        else if (choice.equals("4")) rescheduleAppointment();
        else if (choice.equals("5")) cancelAppointment();
        else if (choice.equals("6")) placeOnWaitlist((Patient) console.getCurrentUser());
        else if (choice.equalsIgnoreCase("L")) logout();
        else out.println("Unknown choice.");
        return true;
    }

    private boolean professionalMenu() {
        out.println("Healthcare professional: " + console.getCurrentUser());
        out.println("1. Search availability");
        out.println("2. Request appointment");
        out.println("3. Confirm appointment");
        out.println("4. Reschedule appointment");
        out.println("5. Cancel appointment");
        out.println("6. Search patient (todo)");
        out.println("7. Issue referral");
        out.println("8. Record clinical information");
        out.println("L. Log out");
        out.println("0. Quit");
        String choice = read("Choice: ");
        if (choice.equals("0")) return false;
        if (choice.equals("1")) searchSlots();
        else if (choice.equals("2")) bookAppointment();
        else if (choice.equals("3")) confirmAppointment();
        else if (choice.equals("4")) rescheduleAppointment();
        else if (choice.equals("5")) cancelAppointment();
        else if (choice.equals("6")) out.println("Not implemented yet.");
        else if (choice.equals("7")) issueReferral();
        else if (choice.equals("8")) recordClinicalInformation();
        else if (choice.equalsIgnoreCase("L")) logout();
        else out.println("Unknown choice.");
        return true;
    }

    // Record Clinical Information: pick an appointment, record the consultation, close it, then maybe book a follow-up
    private void recordClinicalInformation() {
        List<Appointment> appointments = console.getArrivedAppointments();
        if (appointments.isEmpty()) {
            out.println("None of your patients have arrived.");
            return;
        }
        for (int i = 0; i < appointments.size(); i++) {
            out.println((i + 1) + ". " + appointments.get(i));
        }
        int choice = readChoice("Appointment (0 to cancel): ", appointments.size());
        if (choice == 0) return;
        Appointment appointment = appointments.get(choice - 1);
        out.println("Leave a field blank if it does not apply.");
        String observations = read("Observations: ");
        String diagnoses = read("Diagnoses: ");
        String treatment = read("Treatment recommendations: ");
        String followUp = read("Follow-up requirements: ");
        String notes = read("Additional notes: ");
        if (!yes("Close and finalize this appointment? (y/n): ")) {
            out.println("Nothing was recorded.");
            return;
        }
        Consultation consultation = console.recordClinicalInformation(appointment, observations, diagnoses,
                treatment, followUp, notes);
        out.println("Consultation recorded on " + consultation.getDate() + ". Appointment closed: " + appointment);
        if (yes("Request a follow-up appointment for " + appointment.getPatient().getFullName() + "? (y/n): ")) {
            bookAppointment(appointment.getPatient());
        }
    }

    private boolean adminMenu() throws IOException {
        out.println("Administrative staff: " + console.getCurrentUser());
        out.println("1. Search availability");
        out.println("2. Request appointment");
        out.println("3. Make availability");
        out.println("4. Import/export CSV");
        out.println("5. Register patient");
        out.println("6. Record external referral");
        out.println("7. Confirm appointment");
        out.println("8. Reschedule appointment");
        out.println("9. Cancel appointment");
        out.println("10. Search patient (todo)");
        out.println("11. Register patient arrival");
        out.println("12. Offer appointment");
        out.println("13. Remove patient from waitlist");
        out.println("14. Change waitlist patient priority");
        out.println("15. Export appointment calendar");
        out.println("16. Register medical service");
        out.println("L. Log out");
        out.println("0. Quit");
        String choice = read("Choice: ");
        if (choice.equals("0")) return false;
        if (choice.equals("1")) searchSlots();
        else if (choice.equals("2")) bookAppointment();
        else if (choice.equals("3")) makeAvailability();
        else if (choice.equals("4")) importExportCsv();
        else if (choice.equals("5")) registerPatient();
        else if (choice.equals("6")) recordReferral();
        else if (choice.equals("7")) confirmAppointment();
        else if (choice.equals("8")) rescheduleAppointment();
        else if (choice.equals("9")) cancelAppointment();
        else if (choice.equals("10")) out.println("Not implemented yet.");
        else if (choice.equals("11")) registerPatientArrival();
        else if (choice.equals("12")) offerAppointment();
        else if (choice.equals("13")) removeFromWaitlist();
        else if (choice.equals("14")) changeWaitlistPriority();
        else if (choice.equals("15")) exportAppointmentCalendar();
        else if (choice.equals("16")) registerService();
        else if (choice.equalsIgnoreCase("L")) logout();
        else out.println("Unknown choice.");
        return true;
    }

    private void exportAppointmentCalendar() throws IOException {
        out.println("Export by: 1. Healthcare professional, 2. Patient, 3. Referral type, 0. Cancel");
        int filter = readChoice("Export by: ", 3);
        if (filter == 0) return;

        HealthcareProfessional professional = null;
        Patient patient = null;
        ReferralType referralType = null;
        if (filter == 1) {
            professional = console.findProfessional(read("Professional's licence: "));
        } else if (filter == 2) {
            patient = readPatient();
            if (patient == null) return;
        } else {
            referralType = readReferralType();
            if (referralType == null) return;
        }
        String start = read("Start date (YYYY-MM-DD, blank for today): ");
        LocalDate startDate = start.isEmpty() ? null : LocalDate.parse(start);
        String filename = read("Output .ics filename (blank to cancel): ");
        if (filename.isEmpty()) return;
        Path target = Path.of(filename);
        int exported;
        if (filter == 1) exported = console.exportCalendar(professional, startDate, target);
        else if (filter == 2) exported = console.exportCalendar(patient, startDate, target);
        else exported = console.exportCalendar(referralType, startDate, target);
        if (exported == 0) out.println("No matching booked appointments.");
        else out.println(exported + " appointment(s) exported to " + target + ".");
    }

    private void confirmAppointment() {
        User user = console.getCurrentUser();
        Patient patient = user instanceof Patient ? (Patient) user : readPatient();
        if (patient == null) return;
        List<Appointment> appointments = console.findAppointmentsToConfirm(patient);
        if (appointments.isEmpty()) {
            out.println("No appointments awaiting confirmation.");
            return;
        }
        for (int i = 0; i < appointments.size(); i++) {
            out.println((i + 1) + ". " + appointments.get(i));
        }
        int choice = readChoice("Appointment to confirm (0 to go back): ", appointments.size());
        if (choice == 0) return;
        Appointment appointment = appointments.get(choice - 1);
        if (!yes("Confirm " + appointment + "? (y/n): ")) return;
        out.println("Appointment confirmed: " + console.confirmAppointment(appointment));
    }

    private void rescheduleAppointment() {
        User user = console.getCurrentUser();
        Patient patient = user instanceof Patient ? (Patient) user : readPatient();
        if (patient == null) return;
        List<Appointment> appointments = console.findActiveAppointments(patient);
        if (appointments.isEmpty()) {
            out.println("No appointment to reschedule.");
            return;
        }
        for (int i = 0; i < appointments.size(); i++) {
            out.println((i + 1) + ". " + appointments.get(i));
        }
        int choice = readChoice("Appointment to reschedule (0 to go back): ", appointments.size());
        if (choice == 0) return;
        Appointment appointment = appointments.get(choice - 1);
        HealthcareProfessional professional = appointment.getProfessional();
        out.println("Find a new time with " + professional.getFullName() + ".");
        List<TimeSlot> slots = console.searchAvailability(professional.getLicenseNumber(), null, readDateRange());
        slots.removeIf(slot -> slot.getProfessional() != professional);
        printAvailableSlots(slots);
        if (slots.isEmpty()) return;
        int slotChoice = readChoice("New time slot (0 to go back): ", slots.size());
        if (slotChoice == 0) return;
        TimeSlot slot = slots.get(slotChoice - 1);
        if (!yes("Move the appointment to " + slot + "? (y/n): ")) return;
        out.println("Appointment rescheduled: " + console.rescheduleAppointment(appointment, slot));
    }

    private void registerPatientArrival() {
        Patient patient = readPatient();
        if (patient == null) return;
        Appointment appointment = console.findAppointment(patient);
        if (appointment == null) {
            out.println("No appointment awaiting arrival today.");
            return;
        }
        out.println("Appointment: " + appointment);
        String time = read("Arrival time (HH:MM, blank for now): ");
        LocalTime arrivalTime = time.isEmpty() ? LocalTime.now().withSecond(0).withNano(0) : LocalTime.parse(time);
        if (!yes("Record arrival at " + arrivalTime + "? (y/n): ")) return;
        console.registerPatientArrival(appointment, arrivalTime);
        out.println("Arrival recorded at " + arrivalTime + ".");
    }

    private void importExportCsv() throws IOException {
        out.println("1. Import availabilities, 2. Export availabilities, 0. Cancel");
        int choice = readChoice("CSV choice: ", 2);
        if (choice == 1) {
            Path source = Path.of(read("CSV file to import: "));
            if (!Files.exists(source) && Files.exists(Path.of("data").resolve(source))) {
                source = Path.of("data").resolve(source);
            }
            out.println(console.importAvailabilities(source) + " time slot(s) imported.");
            // Imported professionals get an id, a licence if the file had none, and the temporary password
            for (HealthcareProfessional hcp : console.getProfessionals()) {
                out.println("  id " + hcp.getId() + ", licence " + hcp.getLicenseNumber() + ": "
                        + hcp.getFullName() + " (" + hcp.getSpecialty() + ")");
            }
        } else if (choice == 2) {
            Path target = Path.of(read("CSV file to write: "));
            out.println(console.exportAvailabilities(target) + " time slot(s) exported.");
        }
    }

    private void logout() {
        console.logout();
        out.println("Logged out.");
    }

    private void registerPatient() {
        int id = readInt("Patient id: ");
        String first = read("First name: ");
        String last = read("Last name: ");
        String password = readPassword("Patient password: ");
        LocalDate birth = LocalDate.parse(read("Date of birth (YYYY-MM-DD): "));
        String phone = read("Phone number: ");
        out.println("Coverage: 0. None, 1. RAMQ, 2. Private insurance");
        int coverage = readChoice("Coverage: ", 2);
        Insurance insurance = null;
        if (coverage == 1) insurance = new RAMQ(read("Insurance number: "));
        if (coverage == 2) insurance = new PrivateInsurance(read("Insurance number: "));
        console.registerPatient(id, password, first, last, birth, phone, insurance);
        out.println("Patient registered with id " + id + ".");
    }

    private void registerService() {
        String name = read("Service name: ");
        int duration = readInt("Duration in minutes: ");
        boolean referral = yes("Does it require a referral? (y/n): ");
        // Resources are picked from the predefined list
        List<Resource> available = console.getResources();
        for (int i = 0; i < available.size(); i++) {
            out.println((i + 1) + ". " + available.get(i));
        }
        List<Resource> chosen = new ArrayList<>();
        String numbers = read("Required resources, e.g. 1,9 (blank for none): ");
        if (!numbers.isEmpty()) {
            for (String number : numbers.split(",")) {
                int choice = Integer.parseInt(number.trim());
                if (choice < 1 || choice > available.size()) throw new IllegalArgumentException("Choose a listed number.");
                chosen.add(available.get(choice - 1));
            }
        }
        MedicalService service = console.registerService(name, duration, referral, chosen.toArray(new Resource[0]));
        out.println("Service registered: " + service + (referral ? " - referral required" : ""));
        for (Resource resource : service.getResources()) {
            out.println("  needs " + resource);
        }
    }

    private void recordReferral() {
        Patient patient = readPatient();
        if (patient == null) return;
        MedicalSpecialty specialty = console.findSpecialty(read("Requested specialty: "));
        String name = read("Referring physician name: ");
        String licence = read("Referring physician licence: ");
        String reason = read("Clinical reason: ");
        ReferralPriority priority = readReferralPriority();
        if (priority == null) return;
        ReferralType type = readReferralType();
        if (type == null) return;
        Referral referral = console.recordReferral(patient, specialty, new ExternalPhysician(licence, name),
                reason, priority, type,
                yes("Is the received referral confirmed? (y/n): "));
        out.println("Referral recorded: " + referral);
    }

    private void issueReferral() {
        Patient patient = readPatient();
        if (patient == null) return;
        out.println("Refer to: 1. Specialty, 2. Healthcare professional, 0. Cancel");
        int target = readChoice("Referral target: ", 2);
        if (target == 0) return;
        MedicalSpecialty specialty = target == 1 ? console.findSpecialty(read("Requested specialty: ")) : null;
        HealthcareProfessional professional = target == 2
                ? console.findProfessional(read("Requested professional's licence: ")) : null;
        String reason = read("Clinical reason: ");
        ReferralPriority priority = readReferralPriority();
        if (priority == null) return;
        ReferralType type = readReferralType();
        if (type == null || !yes("Issue this referral? (y/n): ")) return;
        out.println("Referral issued: " + console.issueReferral(patient, specialty, professional, reason, priority, type));
    }

    private ReferralPriority readReferralPriority() {
        out.println("Priority: 1. Routine, 2. Semi-urgent, 3. Urgent");
        int choice = readChoice("Priority (0 to cancel): ", 3);
        return choice == 0 ? null : ReferralPriority.values()[choice - 1];
    }

    private ReferralType readReferralType() {
        out.println("Type: 1. Specialist, 2. Follow up");
        int choice = readChoice("Type (0 to cancel): ", 2);
        return choice == 0 ? null : ReferralType.values()[choice - 1];
    }

    private Patient readPatient() {
        out.println("Find patient: 1. Patient id, 2. Insurance number, 0. Cancel");
        int choice = readChoice("Find by: ", 2);
        if (choice == 0) return null;
        Patient patient;
        if (choice == 1) patient = console.searchPatient(readInt("Patient id: "));
        else patient = console.searchPatient(read("Insurance number: "));
        if (patient == null) out.println("Patient not found. Register the patient first.");
        else out.println("Patient: " + patient);
        return patient;
    }

    private List<TimeSlot> searchSlots() {
        String professional = read("Professional name or licence (blank for any): ");
        String specialtyName = read("Specialty (blank for any): ");
        MedicalSpecialty specialty = specialtyName.isEmpty() ? null : console.findSpecialty(specialtyName);
        List<TimeSlot> slots = console.searchAvailability(professional, specialty, readDateRange());
        printAvailableSlots(slots);
        return slots;
    }

    private DateRange readDateRange() {
        LocalDate start = LocalDate.parse(read("Start date (YYYY-MM-DD): "));
        LocalDate end = LocalDate.parse(read("End date (YYYY-MM-DD): "));
        return new DateRange(start, end);
    }

    private void printAvailableSlots(List<TimeSlot> slots) {
        if (slots.isEmpty()) out.println("No available time slots match this search.");
        for (int i = 0; i < slots.size(); i++) {
            TimeSlot slot = slots.get(i);
            out.println((i + 1) + ". " + slot.getProfessional().getFullName() + " ("
                    + slot.getProfessional().getLicenseNumber() + ", "
                    + slot.getProfessional().getSpecialty() + ") - " + slot);
        }
    }

    private void bookAppointment() {
        // A patient books for themselves, staff choose the patient
        Patient patient;
        if (console.getCurrentUser() instanceof Patient) patient = (Patient) console.getCurrentUser();
        else patient = readPatient();
        if (patient == null) return;
        bookAppointment(patient);
    }

    // Also used to book a follow-up after a consultation
    private void bookAppointment(Patient patient) {
        List<MedicalService> services = console.getServices();
        if (services.isEmpty()) {
            out.println("No medical services available.");
            return;
        }
        for (int i = 0; i < services.size(); i++) {
            MedicalService service = services.get(i);
            out.println((i + 1) + ". " + service + (service.requiresReferral() ? " - referral required" : ""));
        }
        int serviceChoice = readChoice("Service (0 to cancel): ", services.size());
        if (serviceChoice == 0) return;
        List<TimeSlot> slots = searchSlots();
        if (slots.isEmpty()) {
            if (yes("Request placement on the waitlist instead? (y/n): ")) placeOnWaitlist(patient);
            return;
        }
        int slotChoice = readChoice("Time slot (0 to cancel): ", slots.size());
        if (slotChoice == 0) return;
        TimeSlot slot = slots.get(slotChoice - 1);
        MedicalService service = services.get(serviceChoice - 1);
        if (!yes("Request " + service.getName() + " on " + slot + "? (y/n): ")) {
            out.println("Booking cancelled. The slot remains available.");
            return;
        }
        Appointment appointment = console.requestAppointment(patient, slot.getProfessional(), slot, service);
        out.println("Appointment requested: " + appointment);
    }

    private void makeAvailability(){
        HealthcareProfessional hcp = console.selectProfessional(read("Professional's license number: "));
        out.println("Selected: " + hcp.getTitle() + " " + hcp.getFullName() + " (" + hcp.getSpecialty() + ")");
        LocalDate start = LocalDate.parse(read("Start date (YYYY-MM-DD): "));
        LocalDate end = LocalDate.parse(read("End date (YYYY-MM-DD): "));
        DateRange range = new DateRange(start, end);
        out.println("Repeat: 1. Weekly, 2. Monthly");
        int repeat = readChoice("Repeat (0 to cancel): ", 2);
        if (repeat == 0) return;
        RecurrencePattern pattern = repeat == 1
                ? RecurrencePattern.weekly(readDays("Day(s) of week, e.g. MON,WED: "))
                : RecurrencePattern.monthly(readInt("Day of month (1-31): "));
        LocalTime startTime = LocalTime.parse(read("Start time (HH:MM): "));
        LocalTime endTime = LocalTime.parse(read("End time (HH:MM): "));
        Duration slotLength = Duration.ofMinutes(readInt("Slot length in minutes: "));
        List<TimeSlot> created = console.makeAvailability(range, pattern, startTime, endTime, slotLength);
        out.println(created.size() + " time slot(s) created for " + hcp.getFullName() + ", from "
                + created.get(0) + " to " + created.get(created.size() - 1) + ".");
    }

    // Offer Appointment: pick an available slot, then phone the eligible patients in priority order
    private void offerAppointment() {
        List<TimeSlot> slots = searchSlots();
        if (slots.isEmpty()) return;
        int slotChoice = readChoice("Time slot to offer (0 to cancel): ", slots.size());
        if (slotChoice != 0) offerSlot(slots.get(slotChoice - 1));
    }

    private void removeFromWaitlist() {
        if (printWaitlist()) {
            console.removeFromWaitlist(console.findWaitlistEntry(readInt("Entry id: ")));
            out.println("Patient removed from the waitlist.");
        }
    }

    private void changeWaitlistPriority() {
        if (printWaitlist()) {
            WaitlistEntry entry = console.findWaitlistEntry(readInt("Entry id: "));
            out.println("Updated: " + console.changeWaitlistPriority(entry, readInt("New priority (1 = highest): ")));
        }
    }

    // Cancel Appointment: patients cancel their own; staff choose the patient. Administrative staff can then offer the slot
    private void cancelAppointment() {
        User user = console.getCurrentUser();
        Patient patient = user instanceof Patient ? (Patient) user : readPatient();
        if (patient == null) return;
        List<Appointment> appointments = console.findActiveAppointments(patient);
        if (appointments.isEmpty()) {
            out.println("No appointment to cancel.");
            return;
        }
        for (int i = 0; i < appointments.size(); i++) {
            out.println((i + 1) + ". " + appointments.get(i));
        }
        int choice = readChoice("Appointment to cancel (0 to go back): ", appointments.size());
        if (choice == 0) return;
        Appointment appointment = appointments.get(choice - 1);
        if (!yes("Cancel " + appointment + "? (y/n): ")) return;
        List<WaitlistEntry> eligible = console.cancelAppointment(appointment);
        out.println("Appointment cancelled.");
        if (user instanceof Patient) return;
        out.println(eligible.size() + " waitlisted patient(s) match the freed time slot.");
        if (user instanceof AdministrativeStaff && !eligible.isEmpty() && yes("Offer the freed time slot now? (y/n): ")) {
            offerSlot(appointment.getTimeSlot());
        }
    }

    private void placeOnWaitlist(Patient patient) {
        String professionalLicence = read("Professional's licence (blank for any): ");
        HealthcareProfessional professional = professionalLicence.isEmpty() ? null
                : console.findProfessional(professionalLicence);
        String specialtyName = read("Specialty (blank for any): ");
        MedicalSpecialty specialty = specialtyName.isEmpty() ? null : console.findSpecialty(specialtyName);
        DateRange range = null;
        String start = read("Earliest date YYYY-MM-DD (blank for any): ");
        if (!start.isEmpty()) {
            range = new DateRange(LocalDate.parse(start), LocalDate.parse(read("Latest date (YYYY-MM-DD): ")));
        }
        WaitlistEntry entry = console.requestWaitlistPlacement(patient, professional, specialty, range);
        out.println("Waitlisted: " + entry);
    }

    private boolean printWaitlist() {
        List<WaitlistEntry> entries = console.getWaitlist();
        if (entries.isEmpty()) out.println("Nobody is waiting.");
        for (WaitlistEntry entry : entries) {
            out.println(entry);
        }
        return !entries.isEmpty();
    }

    // Identify eligible patients for the slot, phone the chosen one, then accept or decline
    private void offerSlot(TimeSlot slot) {
        List<WaitlistEntry> eligible = console.identifyEligibleWaitlistedPatients(slot);
        if (eligible.isEmpty()) {
            out.println("No waitlisted patient matches " + slot + ".");
            return;
        }
        for (int i = 0; i < eligible.size(); i++) {
            out.println((i + 1) + ". " + eligible.get(i));
        }
        int choice = readChoice("Patient to offer it to (0 to cancel): ", eligible.size());
        if (choice == 0) return;
        WaitlistEntry entry = console.offerAppointment(eligible.get(choice - 1), slot);
        out.println("Phone " + entry.getPatient().getFullName() + " at " + entry.getPatient().getPhoneNum()
                + " to offer " + slot.getProfessional().getFullName() + " on " + slot + ".");
        if (yes("Did the patient accept? (y/n): ")) {
            List<MedicalService> services = console.getServices();
            for (int i = 0; i < services.size(); i++) {
                out.println((i + 1) + ". " + services.get(i));
            }
            int service = readChoice("Service (0 to cancel): ", services.size());
            if (service == 0) return;
            out.println("Appointment confirmed: " + console.acceptOffer(entry, slot, services.get(service - 1)));
        } else if (yes("Remove the patient from the waitlist? (y/n): ")) {
            console.removeFromWaitlist(entry);
            out.println("Patient removed from the waitlist.");
        }
    }

    // "MON, wednesday" -> MONDAY, WEDNESDAY
    private DayOfWeek[] readDays(String prompt) {
        String[] names = read(prompt).split(",");
        DayOfWeek[] days = new DayOfWeek[names.length];
        for (int i = 0; i < names.length; i++) {
            String name = names[i].trim().toUpperCase();
            for (DayOfWeek day : DayOfWeek.values()) {
                if (name.length() >= 3 && day.name().startsWith(name)) {
                    days[i] = day;
                }
            }
            if (days[i] == null) {
                throw new IllegalArgumentException("'" + names[i].trim() + "' is not a day of the week.");
            }
        }
        return days;
    }

    private String read(String prompt) {
        out.print(prompt);
        return in.nextLine().trim();
    }

    private int readInt(String prompt) {
        return Integer.parseInt(read(prompt));
    }

    private String readPassword(String prompt) {
        out.print(prompt);
        return in.nextLine();
    }

    private int readChoice(String prompt, int maximum) {
        int choice = readInt(prompt);
        if (choice < 0 || choice > maximum) throw new IllegalArgumentException("Choose a listed number.");
        return choice;
    }

    private boolean yes(String prompt) {
        String answer = read(prompt);
        if (answer.equalsIgnoreCase("y")) return true;
        if (answer.equalsIgnoreCase("n")) return false;
        throw new IllegalArgumentException("Enter y or n.");
    }
}
