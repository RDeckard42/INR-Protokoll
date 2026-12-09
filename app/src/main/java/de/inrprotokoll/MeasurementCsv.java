package de.inrprotokoll;

import java.io.IOException;
import java.io.PushbackReader;
import java.io.Reader;
import java.io.Writer;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class MeasurementCsv {
    private static final List<String> HEADER = Arrays.asList("Datum", "Uhrzeit",
            "Messergebnis Altgerät", "Messergebnis Neugerät", "Messergebnis Arzt", "Notiz");

    static void write(Writer writer, List<Measurement> measurements) throws IOException {
        writeRow(writer, HEADER);
        for (Measurement item : measurements) {
            writeRow(writer, Arrays.asList(item.date().toString(), item.time().toString(),
                    item.oldMeter(), item.newMeter(), item.doctor(), item.note()));
        }
    }

    private static void writeRow(Writer writer, List<String> fields) throws IOException {
        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) writer.write(';');
            writer.write('"');
            writer.write(fields.get(i).replace("\"", "\"\""));
            writer.write('"');
        }
        writer.write("\r\n");
    }

    static List<Measurement> read(Reader source) throws IOException {
        PushbackReader reader = new PushbackReader(source);
        int first = reader.read();
        if (first != -1 && first != '\ufeff') reader.unread(first);
        if (!HEADER.equals(readRow(reader))) {
            throw new IOException("Die CSV-Kopfzeile stimmt nicht mit dem Exportformat überein.");
        }
        List<Measurement> measurements = new ArrayList<>();
        List<String> row;
        int line = 1;
        while ((row = readRow(reader)) != null) {
            line++;
            if (row.size() == 1 && row.get(0).isEmpty()) continue;
            try {
                if (row.size() == HEADER.size()) {
                    Measurement item = new Measurement(LocalDate.parse(row.get(0)),
                            LocalTime.parse(row.get(1)), row.get(2).trim(), row.get(3).trim(),
                            row.get(4).trim(), row.get(5));
                    if (item.isValid()) {
                        measurements.add(item);
                        continue;
                    }
                }
            } catch (DateTimeParseException ignored) {
                // Report the record number below for both invalid dates and times.
            }
            throw new IOException("Ungültiger CSV-Datensatz " + line + ".");
        }
        return measurements;
    }

    private static List<String> readRow(PushbackReader reader) throws IOException {
        int next = reader.read();
        if (next == -1) return null;
        List<String> fields = new ArrayList<>();
        while (true) {
            StringBuilder field = new StringBuilder();
            if (next == '"') {
                while (true) {
                    next = reader.read();
                    if (next == -1) throw new IOException("Nicht geschlossenes CSV-Anführungszeichen.");
                    if (next == '"') {
                        next = reader.read();
                        if (next != '"') break;
                    }
                    field.append((char) next);
                }
            } else {
                while (next != -1 && next != ';' && next != '\r' && next != '\n') {
                    if (next == '"') throw new IOException("Ungültiges CSV-Anführungszeichen.");
                    field.append((char) next);
                    next = reader.read();
                }
            }
            fields.add(field.toString());
            switch (next) {
                case ';':
                    next = reader.read();
                    break;
                case '\r':
                    int after = reader.read();
                    if (after != -1 && after != '\n') reader.unread(after);
                    return fields;
                case '\n':
                case -1:
                    return fields;
                default:
                    throw new IOException("Ungültiges Zeichen nach einem CSV-Feld.");
            }
        }
    }
}
