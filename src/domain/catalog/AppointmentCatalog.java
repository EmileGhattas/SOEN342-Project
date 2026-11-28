package domain.catalog;

import domain.Appointment;
import domain.AppointmentStatus;
import domain.HealthcareProfessional;
import domain.MedicalService;
import domain.Patient;
import domain.Referral;
import domain.ReferralStatus;
import domain.Resource;
import domain.SlotStatus;
import domain.TimeSlot;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class AppointmentCatalog extends Catalog<Appointment> {
    private List<Appointment> appointments = new ArrayList<>();

    @Override
    protected List<Appointment> items() {
        return appointments;
    }

    public Appointment createAppointment(Patient patient, HealthcareProfessional hcp, TimeSlot slot, MedicalService service, Referral ref) {
        if (patient == null || hcp == null || service == null) {
            throw new IllegalArgumentException("Patient, professional and service are required.");
        }
        if (!hcp.getSchedule().canBook(slot, service)) {
            throw new IllegalArgumentException("The selected time slot is unavailable or cannot fit the service.");
        }
        if (service.requiresReferral() && ref == null) {
            throw new IllegalArgumentException("A confirmed referral is required for this service.");
        }
        if (ref != null && (ref.getPatient() != patient
                || ref.getStatus() != ReferralStatus.CONFIRMED
                || ref.getSpecialty() == null || hcp.getSpecialty() == null
                || !ref.getSpecialty().getName().equalsIgnoreCase(hcp.getSpecialty().getName()))) {
            throw new IllegalArgumentException("The referral must be confirmed and match the patient and specialty.");
        }

        // No resources may be double booked
        for (Appointment existing : appointments) {
            if (existing.getStatus() != AppointmentStatus.CANCELLED && existing.getTimeSlot().overlaps(slot)) {
                for (Resource resource : service.getResources()) {
                    if (existing.getMedicalService().getResources().contains(resource)) {
                        throw new IllegalArgumentException("Resource " + resource + " is already booked at " + slot + ".");
                    }
                }
            }
        }
        Appointment appointment = new Appointment(patient, hcp, slot, service);
        if (ref != null) {
            appointment.setReferral(ref);
        }
        // Complete validation before changing the slot or the catalog.
        slot.setStatus(SlotStatus.BOOKED);
        add(appointment);
        return appointment;
    }

    // The patient's earliest non-cancelled appointment on that date (or null)
    public Appointment findAppointment(int id) {
        for (Appointment appointment : appointments) {
            if (appointment.getId() == id) return appointment;
        }
        return null;
    }

    // The patient's requested or confirmed appointments, earliest first
    public List<Appointment> findActiveAppointments(Patient patient) {
        List<Appointment> active = new ArrayList<>();
        for (Appointment appointment : appointments) {
            if (appointment.getPatient() == patient
                    && (appointment.getStatus() == AppointmentStatus.REQUESTED
                    || appointment.getStatus() == AppointmentStatus.CONFIRMED)) {
                active.add(appointment);
            }
        }
        active.sort(Comparator.comparing((Appointment a) -> a.getTimeSlot().getDate())
                .thenComparing(a -> a.getTimeSlot().getStartTime()));
        return active;
    }

    public Appointment findAppointment(Patient patient, LocalDate date) {
        Appointment earliest = null;
        for (Appointment appointment : appointments) {
            TimeSlot slot = appointment.getTimeSlot();
            if (appointment.getPatient() == patient 
                    && slot.getDate().equals(date)
                    && appointment.getStatus() != AppointmentStatus.CANCELLED
                    && (earliest == null || slot.getStartTime().isBefore(earliest.getTimeSlot().getStartTime()))) {
                earliest = appointment;
            }
        }
        return earliest;
    }
}
