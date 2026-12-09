package de.inrprotokoll;

import java.time.LocalDate;
import java.time.LocalTime;

record Measurement(LocalDate date, LocalTime time, String oldMeter, String newMeter,
                   String doctor, String note) {
    static boolean validValue(String value) {
        return value.isEmpty() || value.matches("[0-9]+([.,][0-9]+)?");
    }

    boolean isValid() {
        return validValue(oldMeter) && validValue(newMeter) && validValue(doctor)
                && !(oldMeter.isEmpty() && newMeter.isEmpty() && doctor.isEmpty());
    }
}
