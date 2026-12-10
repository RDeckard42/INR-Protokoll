package de.inrprotokoll;

import android.content.Context;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class MeasurementStore {
    private final AtomicFile file;

    MeasurementStore(Context context) {
        file = new AtomicFile(new File(context.getFilesDir(), "messungen.csv"));
    }

    List<Measurement> load() throws IOException {
        synchronized (MeasurementStore.class) {
            try (InputStreamReader reader = new InputStreamReader(file.openRead(), StandardCharsets.UTF_8)) {
                return MeasurementCsv.read(reader);
            } catch (FileNotFoundException missing) {
                if (file.getBaseFile().exists()) throw missing;
                return new ArrayList<>();
            }
        }
    }

    void save(List<Measurement> measurements) throws IOException {
        synchronized (MeasurementStore.class) {
            FileOutputStream stream = file.startWrite();
            try {
                OutputStreamWriter writer = new OutputStreamWriter(stream, StandardCharsets.UTF_8);
                MeasurementCsv.write(writer, measurements);
                writer.flush();
                file.finishWrite(stream);
            } catch (IOException | RuntimeException error) {
                file.failWrite(stream);
                throw error;
            }
        }
    }
}
