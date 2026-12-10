package de.inrprotokoll;

import android.content.Context;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;

final class SyncStore {
    record Snapshot(String csv, boolean empty) {}

    static Snapshot local(Context context) throws IOException {
        return serialize(new MeasurementStore(context).load());
    }

    static Snapshot parse(String csv) throws IOException {
        return serialize(csv.isEmpty() ? java.util.Collections.emptyList() : MeasurementCsv.read(new StringReader(csv)));
    }

    static boolean replace(Context context, String expected, String csv) throws IOException {
        if (!local(context).csv().equals(expected)) return false;
        new MeasurementStore(context).save(MeasurementCsv.read(new StringReader(csv)));
        return true;
    }

    private static Snapshot serialize(java.util.List<Measurement> data) throws IOException {
        StringWriter writer = new StringWriter();
        writer.write(0xfeff);
        MeasurementCsv.write(writer, data);
        return new Snapshot(writer.toString(), data.isEmpty());
    }
}
