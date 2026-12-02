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
                || !ref.matchesTarget(hcp))) {
            throw new IllegalArgumentException("The referral must be confirmed and match the patient and the selected professional.");
        }

        validateResourceAvailability(service, slot, null);
        Appointment appointment = new Appointment(patient, hcp, slot, service);
        if (ref != null) {
            appointment.setReferral(ref);
        }
        // Complete validation before changing the slot or the catalog.
        slot.setStatus(SlotStatus.BOOKED);
        add(appointment);
        return appointment;
    }

    public void rescheduleAppointment(Appointment appointment, TimeSlot newSlot) {
        if (!appointments.contains(appointment)) {
            throw new IllegalArgumentException("Appointment not found.");
        }
        MedicalService service = appointment.getMedicalService();
        if (!appointment.getProfessional().getSchedule().canBook(newSlot, service)) {
            if (newSlot != null && newSlot.getDuration().toMinutes() < service.getDuration()) {
                throw new IllegalArgumentException("The time slot " + newSlot + " is too short for " + service + ".");
            }
            throw new IllegalArgumentException("Choose an available slot with the same professional.");
        }
        validateResourceAvailability(service, newSlot, appointment);
        appointment.moveToSlot(newSlot);
    }

    // New bookings check every appointment; rescheduling skips the one being moved.
    private void validateResourceAvailability(MedicalService service, TimeSlot slot, Appointment excludedAppointment) {
        for (Appointment existing : appointments) {
            if (existing == excludedAppointment || existing.getStatus() == AppointmentStatus.CANCELLED
                    || !existing.getTimeSlot().overlaps(slot)) {
                continue;
            }
            for (Resource resource : service.getResources()) {
                if (existing.getMedicalService().getResources().contains(resource)) {
                    throw new IllegalArgumentException("Resource " + resource + " is already booked at " + slot + ".");
                }
            }
        }
    }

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

    public List<Appointment> findCalendarAppointments(LocalDate startDate) {
        List<Appointment> booked = new ArrayList<>();
        for (Appointment appointment : appointments) {
            TimeSlot slot = appointment.getTimeSlot();
            if (appointment.getStatus() != AppointmentStatus.CANCELLED
                    && slot.getStatus() == SlotStatus.BOOKED && !slot.getDate().isBefore(startDate)) {
                booked.add(appointment);
            }
        }
        booked.sort(Comparator.comparing((Appointment appointment) -> appointment.getTimeSlot().getDate())
                .thenComparing(appointment -> appointment.getTimeSlot().getStartTime())
                .thenComparingInt(Appointment::getId));
        return booked;
    }

    // Find the earliest appointment still awaiting arrival on the given day.
    public Appointment findAppointment(Patient patient, LocalDate date) {
        for (Appointment appointment : findActiveAppointments(patient)) {
            if (appointment.getTimeSlot().getDate().equals(date)) {
                return appointment;
            }
        }
        return null;
    }
}
