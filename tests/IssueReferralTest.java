import application.Console;
import domain.*;
import domain.catalog.*;
import java.time.LocalDate;
import java.time.LocalTime;

public class IssueReferralTest {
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

        MedicalSpecialty cardiology = new MedicalSpecialty("Cardiology");
        MedicalSpecialty dermatology = new MedicalSpecialty("Dermatology");
        specialties.add(cardiology);
        specialties.add(dermatology);
        HealthcareProfessional alice = new HealthcareProfessional(1, "pw", "Alice", "Doc", "Dr.", "LIC1", cardiology);
        HealthcareProfessional bob = new HealthcareProfessional(2, "pw", "Bob", "Doc", "Dr.", "LIC2", cardiology);
        staff.add(alice);
        staff.add(bob);
        staff.add(new AdministrativeStaff(3, "pw", "Sam", "Desk"));
        Patient ana = new Patient(10, "pw", "Ana", "A", LocalDate.of(1990, 1, 1), "111");
        Patient ben = new Patient(11, "pw", "Ben", "B", LocalDate.of(1990, 1, 1), "222");
        patients.add(ana);
        patients.add(ben);
        MedicalService visit = new MedicalService("Specialist visit", 30, true);
        services.add(visit);
        LocalDate day = LocalDate.of(2026, 12, 14);
        TimeSlot aliceSlot = alice.getSchedule().addTimeSlot(day, LocalTime.of(9, 0), LocalTime.of(9, 30));
        TimeSlot bobSlot = bob.getSchedule().addTimeSlot(day, LocalTime.of(9, 0), LocalTime.of(9, 30));

        rejects(() -> console.issueReferral(ana, cardiology, null, "Review", ReferralPriority.ROUTINE, ReferralType.SPECIALIST));
        console.login(3, "pw");
        rejects(() -> console.issueReferral(ana, cardiology, null, "Review", ReferralPriority.ROUTINE, ReferralType.SPECIALIST));
        console.login(10, "pw");
        rejects(() -> console.issueReferral(ana, cardiology, null, "Review", ReferralPriority.ROUTINE, ReferralType.SPECIALIST));

        console.login(1, "pw");
        rejects(() -> console.issueReferral(ana, null, null, "Review", ReferralPriority.ROUTINE, ReferralType.SPECIALIST));
        rejects(() -> console.issueReferral(ana, cardiology, null, " ", ReferralPriority.ROUTINE, ReferralType.SPECIALIST));
        rejects(() -> console.issueReferral(ana, dermatology, bob, "Review", ReferralPriority.ROUTINE, ReferralType.SPECIALIST));
        check(referrals.getAll().isEmpty(), "Rejected issues create no referral");
        Referral named = console.issueReferral(ana, null, bob, " Review ", ReferralPriority.URGENT, ReferralType.SPECIALIST);
        check(named.getRequestedByProfessional() == alice && named.getRequestedProfessional() == bob
                && named.getSpecialty() == null && named.getStatus() == ReferralStatus.CONFIRMED
                && named.getClinicalReason().equals("Review") && named.getPriority() == ReferralPriority.URGENT,
                "The named referral stores the authenticated issuer and chosen target");
        rejects(() -> console.requestAppointment(ana, alice, aliceSlot, visit));
        rejects(() -> console.requestAppointment(ben, bob, bobSlot, visit));
        check(aliceSlot.isAvailable() && bobSlot.isAvailable(), "Wrong professional or patient cannot reserve a slot");
        Appointment appointment = console.requestAppointment(ana, bob, bobSlot, visit);
        check(appointment.getReferral() == named, "The named professional can book with the issued referral");

        Referral specialty = console.issueReferral(ben, cardiology, null, "Review", ReferralPriority.SEMI_URGENT, ReferralType.FOLLOW_UP);
        check(specialty.matchesTarget(alice) && specialty.matchesTarget(bob),
                "A specialty referral can match either professional in the specialty");
        check(console.requestAppointment(ben, alice, aliceSlot, visit).getReferral() == specialty,
                "A specialty referral is used by the shared booking flow");
        System.out.println("IssueReferralTest: " + checks + " checks passed");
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
        throw new AssertionError("Expected the operation to be rejected");
    }
}
