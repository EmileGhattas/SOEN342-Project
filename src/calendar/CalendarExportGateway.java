package calendar;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import net.fortuna.ical4j.data.CalendarOutputter;
import net.fortuna.ical4j.model.Calendar;
import net.fortuna.ical4j.model.component.VEvent;
import net.fortuna.ical4j.model.property.Clazz;
import net.fortuna.ical4j.model.property.ProdId;
import net.fortuna.ical4j.model.property.Uid;
import net.fortuna.ical4j.model.property.Version;

public final class CalendarExportGateway {
    public static final ZoneId CLINIC_ZONE = ZoneId.of("America/Toronto");

    public void write(List<CalendarEvent> events, Path target) throws IOException {
        if (target == null || target.getFileName() == null
                || !target.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".ics")) {
            throw new IllegalArgumentException("Choose a filename ending in .ics.");
        }
        Calendar calendar = new Calendar();
        Version version = new Version();
        version.setValue(Version.VALUE_2_0);
        calendar.add(version);
        calendar.add(new ProdId("-//SOEN342//Appointment Tracking System//EN"));
        for (CalendarEvent event : events) {
            Instant start = toInstant(event.getStart());
            Instant end = toInstant(event.getEnd());
            if (!start.isBefore(end)) {
                throw new IllegalArgumentException("Appointment end must be after its start.");
            }
            VEvent entry = new VEvent(start, end, "Appointment");
            entry.add(new Uid(event.getUid()));
            entry.add(new Clazz(Clazz.VALUE_PRIVATE));
            calendar.add(entry);
        }

        // Publish only a complete file and leave any existing export at this path intact.
        Path output = target.toAbsolutePath();
        Path temporary = Files.createTempFile(output.getParent(), ".calendar-export-", ".tmp");
        try {
            try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                new CalendarOutputter().output(calendar, writer);
            }
            Files.move(temporary, output);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static Instant toInstant(LocalDateTime time) {
        List<ZoneOffset> offsets = CLINIC_ZONE.getRules().getValidOffsets(time);
        if (offsets.isEmpty()) {
            throw new IllegalArgumentException("Appointment time does not exist in the clinic's time zone: " + time);
        }
        return time.toInstant(offsets.get(0));
    }
}
