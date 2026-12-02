package domain;

import domain.catalog.PatientCatalog;
import domain.catalog.SpecialtyCatalog;
import domain.catalog.StaffCatalog;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

// Imports/exports every professional's time slots as CSV, one slot per line
// Note: new professionals get a temporary password
public class AvailabilityCsv {
    public static final String HEADER = "First Name,Last Name,Title,Specialty,Date,Start,End,License Number,Status";
    private static final String[] REQUIRED_COLUMNS = {"First Name", "Last Name", "Title", "Specialty", "Date", "Start", "End"}; // from sample in specs

    private StaffCatalog staffCatalog;
    private PatientCatalog patientCatalog;
    private SpecialtyCatalog specialtyCatalog;
    private String temporaryPassword = "changeit";

    public AvailabilityCsv(StaffCatalog staffCatalog, PatientCatalog patientCatalog,
                           SpecialtyCatalog specialtyCatalog, String temporaryPassword) {
        this.staffCatalog = staffCatalog;
        this.patientCatalog = patientCatalog;
        this.specialtyCatalog = specialtyCatalog;
        this.temporaryPassword = temporaryPassword;
    }

    // Returns the number of slots imported
    public int importAvailabilities(Path source) throws IOException {
        List<String> lines = Files.readAllLines(source, StandardCharsets.UTF_8);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("The CSV file is empty.");
        }

        // Excel may start the file with an invisible byte order mark
        String headerLine = lines.get(0);
        if (headerLine.startsWith("\uFEFF")) {
            headerLine = headerLine.substring(1);
        }

        List<String> header = new ArrayList<>();
        for (String column : headerLine.split(",")) {
            header.add(column.trim());
        }
        for (String column : REQUIRED_COLUMNS) {
            if (!header.contains(column)) {
                throw new IllegalArgumentException("The CSV header is missing the '" + column + "' column. Expected: "
                        + String.join(",", REQUIRED_COLUMNS) + " (License Number and Status are optional).");
            }
        }

        int count = 0;
        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).isBlank()) {
                continue;
            }
            String[] fields = lines.get(i).split(",", -1);
            if (fields.length < header.size()) {
                throw new IllegalArgumentException("Line " + (i + 1) + " has missing values.");
            }
            for (int j = 0; j < fields.length; j++) {
                fields[j] = fields[j].trim();
            }
            try {
                if (importLine(header, fields)) {
                    count++;
                }
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Line " + (i + 1) + ": " + e.getMessage());
            }
        }
        return count;
    }

    // Returns the number of slots exported
    public int exportAvailabilities(Path target) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(HEADER);
        for (HealthcareProfessional hcp : staffCatalog.getHealthcareProfessionals()) {
            for (TimeSlot slot : hcp.getSchedule().getTimeSlots()) {
                lines.add(hcp.getFirstName() + "," + hcp.getLastName() + "," + hcp.getTitle() + ","
                        + hcp.getSpecialty() + "," + slot.getDate() + "," + slot.getStartTime() + ","
                        + slot.getEndTime() + "," + hcp.getLicenseNumber() + "," + slot.getStatus());
            }
        }
        Files.write(target, lines, StandardCharsets.UTF_8);
        return lines.size() - 1;
    }

    // Adds one slot, creating the specialty and professional if they are new
    // Returns false when the professional already has that slot
    private boolean importLine(List<String> header, String[] fields) {
        String firstName = fields[header.indexOf("First Name")];
        String lastName = fields[header.indexOf("Last Name")];
        String title = fields[header.indexOf("Title")];
        String specialtyName = fields[header.indexOf("Specialty")];
        LocalDate date = LocalDate.parse(fields[header.indexOf("Date")]);
        LocalTime start = LocalTime.parse(fields[header.indexOf("Start")]);
        LocalTime end = LocalTime.parse(fields[header.indexOf("End")]);
        // optional columns
        String licenseNumber = header.contains("License Number") ? fields[header.indexOf("License Number")] : "";
        SlotStatus status = header.contains("Status") ? SlotStatus.valueOf(fields[header.indexOf("Status")]) : SlotStatus.AVAILABLE;

        MedicalSpecialty specialty = specialtyCatalog.findSpecialty(specialtyName);
        if (specialty == null) {
            specialty = new MedicalSpecialty(specialtyName);
            specialtyCatalog.add(specialty);
        }

        HealthcareProfessional hcp = findProfessional(firstName, lastName, licenseNumber);
        if (hcp == null) {
            int id = nextUserId();

            if (licenseNumber.isEmpty()) {
                licenseNumber = "LIC" + id;
            }
            hcp = new HealthcareProfessional(id, temporaryPassword, firstName, lastName, title, licenseNumber, specialty);
            staffCatalog.add(hcp);
        }

        // Importing the same file twice does not add the slots twice
        for (TimeSlot existing : hcp.getSchedule().getTimeSlots()) {
            if (existing.getDate().equals(date) && existing.getStartTime().equals(start) && existing.getEndTime().equals(end)) {
                return false;
            }
        }
        TimeSlot slot = hcp.getSchedule().addTimeSlot(date, start, end);
        slot.setStatus(status);
        return true;
    }

    // By license number when the file has one, otherwise by name
    private HealthcareProfessional findProfessional(String firstName, String lastName, String licenseNumber) {
        if (!licenseNumber.isEmpty()) {
            return staffCatalog.findProfessionalByLicense(licenseNumber);
        }
        for (HealthcareProfessional hcp : staffCatalog.getHealthcareProfessionals()) {
            if (hcp.getFirstName().equalsIgnoreCase(firstName) && hcp.getLastName().equalsIgnoreCase(lastName)) {
                return hcp;
            }
        }
        return null;
    }

    // The next id after every staff member and patient, so ids stay unique across users
    private int nextUserId() {
        int id = 1;
        for (AuthorizedClinicStaff member : staffCatalog.getAll()) {
            id = Math.max(id, member.getId() + 1);
        }
        for (Patient patient : patientCatalog.getAll()) {
            id = Math.max(id, patient.getId() + 1);
        }
        return id;
    }
}
