package calendar;

import java.time.LocalDateTime;

// The export contains event times and an opaque ID, without patient or clinical data.
public final class CalendarEvent {
    private final String uid;
    private final LocalDateTime start;
    private final LocalDateTime end;

    public CalendarEvent(String uid, LocalDateTime start, LocalDateTime end) {
        this.uid = uid;
        this.start = start;
        this.end = end;
    }

    public String getUid() {
        return uid;
    }

    public LocalDateTime getStart() {
        return start;
    }

    public LocalDateTime getEnd() {
        return end;
    }
}
