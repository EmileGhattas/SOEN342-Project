import application.Console;
import domain.*;
import domain.catalog.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public class RescheduleAppointmentTest {
    private static int checks;

    public static void main(String[] args) {
        PatientCatalog patients = new PatientCatalog();
        StaffCatalog staff = new StaffCatalog();
        SpecialtyCatalog specialties = new SpecialtyCatalog();
        ServiceCatalog services = new ServiceCatalog();
        ReferralCatalog referrals = new ReferralCatalog();
        AppointmentCatalog appointments = new AppointmentCatalog();
        Console console = new Console(patients, staff, specialties, services, referrals, appointments,
                new AvailabilityCsv(staff, patients, specialties, "pw"));

        MedicalSpecialty specialty = new MedicalSpecialty("Cardiology");
        specialties.add(specialty);
        HealthcareProfessional alice = new HealthcareProfessional(1, "pw", "Alice", "Doc", "Dr.", "LIC1", specialty);
        HealthcareProfessional bob = new HealthcareProfessional(2, "pw", "Bob", "Doc", "Dr.", "LIC2", specialty);
        staff.add(alice);
        staff.add(bob);
        staff.add(new AdministrativeStaff(3, "pw", "Desk", "Staff"));
        Patient ana = new Patient(10, "pw", "Ana", "A", LocalDate.of(1990, 1, 1), "111");
        Patient ben = new Patient(11, "pw", "Ben", "B", LocalDate.of(1990, 1, 1), "222");
        patients.add(ana);
        patients.add(ben);

        Resource room = new Resource(ResourceType.ROOM, "Exam room");
        MedicalService specialistVisit = new MedicalService("Specialist visit", 30, true);
        specialistVisit.addResource(room);
        MedicalService visit = new MedicalService("Visit", 30, false);
        visit.addResource(room);
        services.add(specialistVisit);
        services.add(visit);

        LocalDate day = LocalDate.of(2026, 12, 7);
        TimeSlot original = slot(alice, day, "09:00", "09:30");
        TimeSlot shortSlot = slot(alice, day, "09:30", "09:45");
        TimeSlot conflicting = slot(alice, day, "10:00", "10:30");
        TimeSlot adjacent = slot(alice, day, "10:30", "11:00");
        TimeSlot later = slot(alice, day, "11:00", "11:30");
        TimeSlot spare = slot(alice, day, "11:30", "12:00");
        TimeSlot other = slot(bob, day, "10:00", "10:30");
        TimeSlot foreignAvailable = slot(bob, day, "11:00", "11:30");

        console.login(3, "pw");
        Referral referral = console.recordReferral(ana, specialty,
                new ExternalPhysician("EXT1", "Referring doctor"), "Consultation",
                ReferralPriority.ROUTINE, ReferralType.SPECIALIST, true);
        Appointment appointment = console.requestAppointment(ana, alice, original, specialistVisit);
        Appointment blocker = console.requestAppointment(ben, bob, other, visit);
        WaitlistEntry entry = console.requestWaitlistPlacement(ben, alice, null, new DateRange(day, day));
        console.logout();

        rejects(() -> console.rescheduleAppointment(appointment, adjacent));
        console.login(11, "pw");
        rejects(() -> console.rescheduleAppointment(appointment, adjacent));
        console.login(10, "pw");
        rejects(() -> console.rescheduleAppointment(appointment, original));
        rejects(() -> console.rescheduleAppointment(appointment, shortSlot));
        rejects(() -> console.rescheduleAppointment(appointment, foreignAvailable));
        rejects(() -> console.rescheduleAppointment(appointment, conflicting));
        check(appointment.getTimeSlot() == original && !original.isAvailable() && conflicting.isAvailable(),
                "Rejected moves preserve the original reservation and leave the target free");

        check(console.rescheduleAppointment(appointment, adjacent) == appointment,
                "A back-to-back slot works and the original appointment is retained");
        check(appointment.getStatus() == AppointmentStatus.REQUESTED && appointment.getReferral() == referral,
                "A requested move preserves its status and referral");
        check(original.isAvailable() && !adjacent.isAvailable() && appointments.getAll().size() == 2,
                "The old slot is freed, the new slot is booked, and no appointment is created");
        console.confirmAppointment(appointment);
        console.login(3, "pw");
        check(console.identifyEligibleWaitlistedPatients(original).equals(List.of(entry)),
                "The existing offer flow finds patients eligible for the released slot");
        Appointment replacement = console.acceptOffer(entry, original, visit);
        console.rescheduleAppointment(appointment, later);
        check(appointment.getStatus() == AppointmentStatus.CONFIRMED && appointment.getTimeSlot() == later,
                "A staff move retains confirmed status");
        console.cancelAppointment(appointment);
        rejects(() -> console.rescheduleAppointment(appointment, spare));
        check(later.isAvailable() && adjacent.isAvailable() && !original.isAvailable() && !other.isAvailable()
                && replacement.getStatus() == AppointmentStatus.CONFIRMED
                && blocker.getStatus() == AppointmentStatus.REQUESTED && spare.isAvailable(),
                "Cancelling after a move leaves the replacement and unrelated bookings intact");
        System.out.println("RescheduleAppointmentTest: " + checks + " checks passed");
    }

    private static TimeSlot slot(HealthcareProfessional professional, LocalDate day, String start, String end) {
        return professional.getSchedule().addTimeSlot(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private static void rejects(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException | IllegalStateException expected) {
            checks++;
            return;
        }
        throw new AssertionError("Expected the reschedule to be rejected");
    }
}
