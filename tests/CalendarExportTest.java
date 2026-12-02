import application.Console;
import calendar.CalendarExportGateway;
import domain.*;
import domain.catalog.*;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.fortuna.ical4j.data.CalendarBuilder;

public class CalendarExportTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        PatientCatalog patients = new PatientCatalog();
        StaffCatalog staff = new StaffCatalog();
        SpecialtyCatalog specialties = new SpecialtyCatalog();
        ServiceCatalog services = new ServiceCatalog();
        ReferralCatalog referrals = new ReferralCatalog();
        AppointmentCatalog appointments = new AppointmentCatalog();
        Console console = new Console(patients, staff, specialties, services, referrals, appointments,
                new AvailabilityCsv(staff, patients, specialties, "pw"));

        MedicalSpecialty specialty = new MedicalSpecialty("Private Specialty");
        specialties.add(specialty);
        HealthcareProfessional alice = new HealthcareProfessional(2, "pw", "Private", "Professional",
                "Dr.", "PRIVATE-LICENSE", specialty);
        HealthcareProfessional bob = new HealthcareProfessional(3, "pw", "Other", "Professional",
                "Dr.", "LIC3", specialty);
        staff.add(alice);
        staff.add(bob);
        console.registerStaff(1, "pw", "Sam", "Desk");
        console.login(1, "pw");
        Patient ana = console.registerPatient(100, "pw", "Private", "Patient", LocalDate.of(1990, 1, 1),
                "555-0199", new RAMQ("PRIVATE-RAMQ"));
        Patient ben = console.registerPatient(101, "pw", "Other", "Patient", LocalDate.of(1991, 1, 1),
                "555-0111", null);
        MedicalService visit = console.registerService("Private Service", 30, false);
        MedicalService referredVisit = console.registerService("Private Referred Service", 30, true);
        console.recordReferral(ana, specialty, new ExternalPhysician("PRIV-EX", "External Doctor"),
                "Private Diagnosis", ReferralPriority.ROUTINE, ReferralType.SPECIALIST, true);

        LocalDate today = LocalDate.now(CalendarExportGateway.CLINIC_ZONE);
        book(console, ana, alice, visit, today.minusDays(1), 8).setId(10);
        Appointment cancelled = book(console, ana, alice, visit, today, 10);
        cancelled.setId(12);
        console.cancelAppointment(cancelled);
        Appointment replacement = console.requestAppointment(ben, alice, cancelled.getTimeSlot(), visit);
        replacement.setId(13);
        Appointment referred = book(console, ana, alice, referredVisit, today, 9);
        referred.setId(11);
        referred.setAdditionalNotes("Private Notes");
        book(console, ana, bob, visit, today.plusDays(1), 9).setId(14);

        Path folder = Files.createTempDirectory("soen342-calendar-test-");
        try {
            Path professional = folder.resolve("professional.ics");
            check(console.exportCalendar(alice, null, professional) == 2,
                    "Default starts today, keeps booked requests, and excludes cancellations");
            String ics = Files.readString(professional);
            check(eventCount(professional) == 2, "iCal4j reads the two exported VEVENTs");
            String starts = "DTSTART:" + today.toString().replace("-", "") + "T";
            String startHour = today.atTime(9, 0).atZone(CalendarExportGateway.CLINIC_ZONE)
                    .withZoneSameInstant(java.time.ZoneOffset.UTC).toLocalTime().toString().replace(":", "");
            check(ics.contains(starts + startHour + "00Z"), "Clinic local time is exported as the intended UTC instant");
            check(ics.contains("DTEND:") && ics.contains("DTSTAMP:") && ics.contains("SUMMARY:Appointment"),
                    "Timed events have end, stamp and generic summary");
            for (String secret : List.of("Private Patient", "PRIVATE-RAMQ", "555-0199", "Private Diagnosis",
                    "Private Notes", "Private Service", "Private Referred Service", "PRIVATE-LICENSE",
                    "Private Specialty", "Private Professional")) {
                check(!ics.contains(secret), "The export does not disclose " + secret);
            }

            Path patient = folder.resolve("patient.ics");
            check(console.exportCalendar(ana, today.minusDays(1), patient) == 3 && eventCount(patient) == 3,
                    "An explicit start date is inclusive and filters the selected patient across professionals");
            Path referral = folder.resolve("referral.ics");
            check(console.exportCalendar(ReferralType.SPECIALIST, today, referral) == 1 && eventCount(referral) == 1,
                    "Referral export includes only matching linked referrals");
            check(uid(Files.readString(referral)).equals(uid(ics)), "The same appointment has the same UID across filters");
            Path noMatches = folder.resolve("empty.ics");
            check(console.exportCalendar(ReferralType.FOLLOW_UP, today, noMatches) == 0 && !Files.exists(noMatches),
                    "No match leaves no file");
            try {
                console.exportCalendar(alice, today, professional);
                throw new AssertionError("Expected duplicate output path to be refused");
            } catch (FileAlreadyExistsException expected) {
                check(Files.readString(professional).equals(ics), "An existing file is preserved");
            }
            console.login(100, "pw");
            rejects(() -> console.exportCalendar(ana, today, noMatches));
            console.login(2, "pw");
            rejects(() -> console.exportCalendar(alice, today, noMatches));
            check(!Files.exists(noMatches), "Unauthorized requests do not write files");
        } finally {
            try (Stream<Path> paths = Files.walk(folder)) {
                for (Path path : (Iterable<Path>) paths.sorted(Comparator.reverseOrder())::iterator) {
                    Files.delete(path);
                }
            }
        }
        System.out.println("CalendarExportTest: " + checks + " checks passed");
    }

    private static Appointment book(Console console, Patient patient, HealthcareProfessional professional,
                                    MedicalService service, LocalDate day, int hour) {
        TimeSlot slot = professional.getSchedule().addTimeSlot(day, LocalTime.of(hour, 0), LocalTime.of(hour, 30));
        return console.requestAppointment(patient, professional, slot, service);
    }

    private static int eventCount(Path path) throws Exception {
        try (InputStream stream = Files.newInputStream(path)) {
            return new CalendarBuilder().build(stream).getComponents("VEVENT").size();
        }
    }

    private static String uid(String ics) {
        Matcher match = Pattern.compile("^UID:(.+)$", Pattern.MULTILINE).matcher(ics);
        if (!match.find()) throw new AssertionError("Missing event UID");
        return match.group(1);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private static void rejects(ExportAction action) throws Exception {
        try {
            action.run();
        } catch (IllegalStateException expected) {
            checks++;
            return;
        }
        throw new AssertionError("Expected the export to be rejected");
    }

    @FunctionalInterface
    private interface ExportAction {
        int run() throws Exception;
    }
}
