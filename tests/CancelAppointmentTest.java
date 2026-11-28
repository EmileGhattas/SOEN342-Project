import application.Console;
import domain.*;
import domain.catalog.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

// Workstream B6: Cancel Appointment (includes Identify Eligible Waitlisted Patients)
public class CancelAppointmentTest {
    private static int checks;

    public static void main(String[] args) {
        PatientCatalog patients = new PatientCatalog();
        StaffCatalog staff = new StaffCatalog();
        SpecialtyCatalog specialties = new SpecialtyCatalog();
        ServiceCatalog services = new ServiceCatalog();
        AppointmentCatalog appointments = new AppointmentCatalog();
        WaitlistCatalog waitlist = new WaitlistCatalog();
        Console console = new Console(patients, staff, specialties, services, new ReferralCatalog(), appointments,
                new AvailabilityCsv(staff, patients, specialties, "pw"), waitlist, null);

        MedicalSpecialty cardio = new MedicalSpecialty("Cardiology");
        specialties.add(cardio);
        HealthcareProfessional alice = new HealthcareProfessional(1, "pw", "Alice", "Doc", "Dr.", "LIC1", cardio);
        staff.add(alice);
        staff.add(new AdministrativeStaff(3, "pw", "Desk", "Staff"));
        Patient ana = new Patient(10, "pw", "Ana", "A", LocalDate.of(1990, 1, 1), "111");
        Patient ben = new Patient(11, "pw", "Ben", "B", LocalDate.of(1990, 1, 1), "222");
        patients.add(ana);
        patients.add(ben);
        MedicalService visit = new MedicalService("Visit", 30, false);
        services.add(visit);

        LocalDate day = LocalDate.of(2026, 12, 7);
        TimeSlot nine = alice.getSchedule().addTimeSlot(day, LocalTime.of(9, 0), LocalTime.of(9, 30));
        TimeSlot ten = alice.getSchedule().addTimeSlot(day, LocalTime.of(10, 0), LocalTime.of(10, 30));
        TimeSlot later = alice.getSchedule().addTimeSlot(day.plusDays(1), LocalTime.of(9, 0), LocalTime.of(9, 30));

        console.login(3, "pw");
        Appointment anaTen = console.requestAppointment(ana, alice, ten, visit);
        Appointment anaNine = console.requestAppointment(ana, alice, nine, visit);
        Appointment benLater = console.requestAppointment(ben, alice, later, visit);
        WaitlistEntry benWaits = console.requestWaitlistPlacement(ben, alice, null, new DateRange(day, day));
        check(console.findActiveAppointments(ana).equals(List.of(anaNine, anaTen)), "Active appointments, earliest first");
        console.logout();

        // Must be logged in; a patient can only cancel their own appointment
        rejects(() -> console.cancelAppointment(anaNine));
        console.login(11, "pw");
        rejects(() -> console.cancelAppointment(anaNine));
        rejects(() -> console.findActiveAppointments(ana));
        console.logout();

        // The patient cancels: slot freed, waitlist hidden from the patient
        console.login(10, "pw");
        List<WaitlistEntry> seenByPatient = console.cancelAppointment(anaNine);
        check(anaNine.getStatus() == AppointmentStatus.CANCELLED, "Appointment is cancelled");
        check(nine.isAvailable(), "Cancelling frees the time slot");
        check(seenByPatient.isEmpty(), "Patients do not see the waitlist");
        check(console.findActiveAppointments(ana).equals(List.of(anaTen)), "Cancelled appointment is no longer active");
        rejects(() -> console.cancelAppointment(anaNine));                    // already cancelled
        console.logout();

        // Staff cancel: the eligible waitlisted patients come back, by priority
        console.login(3, "pw");
        List<WaitlistEntry> eligible = console.cancelAppointment(anaTen);
        check(eligible.equals(List.of(benWaits)), "Staff see the eligible waitlisted patients");
        anaTen.setStatus(AppointmentStatus.COMPLETED);
        rejects(() -> console.cancelAppointment(anaTen));                     // completed
        rejects(() -> console.cancelAppointment(null));

        // The freed slot can be booked again, and its resources are free again
        Appointment rebooked = console.acceptOffer(benWaits, nine, visit);
        check(rebooked.getStatus() == AppointmentStatus.CONFIRMED && !nine.isAvailable(),
                "Freed slot is offered and booked again");
        check(benLater.getStatus() == AppointmentStatus.REQUESTED, "Other appointments are untouched");

        System.out.println("CancelAppointmentTest: " + checks + " checks passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private static void rejects(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException | IllegalStateException e) {
            checks++;
            return;
        }
        throw new AssertionError("Expected the operation to be rejected");
    }
}
