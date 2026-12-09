package de.inrprotokoll;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class MainActivity extends Activity {
    private static final int IMPORT_CSV = 1;
    private static final int EXPORT_CSV = 2;
    private static final int BACKGROUND = 0xfff1f6f4;
    private static final int INK = 0xff142e2b;
    private static final int MUTED = 0xff47605d;
    private static final int TEAL = 0xff08655e;
    private static final int PALE = 0xffe6f2ee;
    private static final int RED = 0xff962d39;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.GERMANY);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMANY);
    private static final String[] RESULT_LABELS = {
        "Messergebnis Altgerät", "Messergebnis Neugerät", "Messergebnis Arzt"
    };
    private static final Comparator<Measurement> RECENT_FIRST =
            Comparator.comparing(Measurement::date).thenComparing(Measurement::time).reversed();

    private MeasurementStore store;
    private List<Measurement> measurements = new ArrayList<>();
    private boolean storeAvailable;
    private LinearLayout cards;
    private TextView count;
    private Editor editor;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = new MeasurementStore(this);
        try {
            measurements = store.load();
            measurements.sort(RECENT_FIRST);
            storeAvailable = true;
        } catch (IOException error) {
            message("Speicherfehler", "Die vorhandenen Messungen konnten nicht geladen werden.");
        }
        buildScreen();
        if (state != null && state.containsKey("editor") && storeAvailable) {
            Bundle draft = state.getBundle("editor");
            showEditor(draft.getInt("index"), draft);
        }
    }

    private void buildScreen() {
        LinearLayout root = column();
        root.setBackgroundColor(BACKGROUND);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        setContentView(root);

        LinearLayout header = column();
        padding(header, 20, 14, 20, 12);
        header.addView(label("INR-Protokoll", 30, INK, true));
        Button add = button("Messung erfassen", Color.WHITE, TEAL);
        Drawable icon = getDrawable(R.drawable.inr_icon);
        icon.setBounds(0, 0, dp(36), dp(36));
        add.setCompoundDrawablesRelative(icon, null, null, null);
        add.setCompoundDrawablePadding(dp(12));
        add.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        add.setEnabled(storeAvailable);
        add.setOnClickListener(v -> showEditor(-1, null));
        addWithMargin(header, add, 14);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout history = column();
        padding(history, 20, 8, 20, 16);
        count = label("", 17, MUTED, true);
        history.addView(count);
        cards = column();
        history.addView(cards);
        scroll.addView(history);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout files = new LinearLayout(this);
        padding(files, 20, 8, 20, 12);
        Button importButton = button("CSV importieren", TEAL, PALE);
        Button exportButton = button("CSV exportieren", TEAL, PALE);
        importButton.setEnabled(storeAvailable);
        exportButton.setEnabled(storeAvailable);
        importButton.setOnClickListener(v -> chooseFile(false));
        exportButton.setOnClickListener(v -> chooseFile(true));
        addPair(files, importButton, exportButton);
        root.addView(files);
        renderHistory();
    }

    private void renderHistory() {
        cards.removeAllViews();
        int size = measurements.size();
        count.setText(size == 1 ? "1 Messung" : size + " Messungen");
        if (size == 0) {
            TextView empty = label(storeAvailable ? "Noch keine Messungen erfasst." :
                    "Messungen konnten nicht geladen werden.", 16, MUTED, false);
            padding(empty, 16, 20, 16, 20);
            empty.setBackground(shape(Color.WHITE, 20));
            addWithMargin(cards, empty, 12);
        }
        for (int i = 0; i < size; i++) {
            int index = i;
            Measurement item = measurements.get(i);
            LinearLayout card = column();
            card.setBackground(shape(Color.WHITE, 20));
            padding(card, 14, 14, 14, 12);
            card.addView(label(DATE.format(item.date()) + "  ·  " + TIME.format(item.time()),
                    17, INK, true));
            LinearLayout results = new LinearLayout(this);
            addResult(results, "Altgerät", item.oldMeter());
            addResult(results, "Neugerät", item.newMeter());
            addResult(results, "Arzt", item.doctor());
            addWithMargin(card, results, 12);
            if (!item.note().isEmpty()) {
                addWithMargin(card, label(item.note(), 15, INK, false), 12);
            }
            LinearLayout actions = new LinearLayout(this);
            Button edit = button("Korrigieren", TEAL, PALE);
            Button delete = button("Entfernen", RED, 0xffffeeee);
            edit.setOnClickListener(v -> showEditor(index, null));
            delete.setOnClickListener(v -> confirmDelete(index));
            addPair(actions, edit, delete);
            addWithMargin(card, actions, 12);
            addWithMargin(cards, card, 12);
        }
    }

    private void addResult(LinearLayout row, String name, String value) {
        LinearLayout cell = column();
        padding(cell, 4, 5, 4, 5);
        cell.addView(label(name, 13, MUTED, false));
        cell.addView(label(value.isEmpty() ? "—" : value, 20, INK, true));
        row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void showEditor(int index, Bundle draft) {
        editor = new Editor(index, draft);
        editor.show();
    }

    private final class Editor {
        private final int index;
        private LocalDate date;
        private LocalTime time;
        private final EditText[] fields = new EditText[4];

        Editor(int index, Bundle draft) {
            this.index = index;
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
            Measurement item = index < 0 ? new Measurement(now.toLocalDate(),
                    now.toLocalTime(), "", "", "", "") :
                    measurements.get(index);
            date = draft == null ? item.date() : LocalDate.parse(draft.getString("date"));
            time = draft == null ? item.time() : LocalTime.parse(draft.getString("time"));
            String[] values = draft == null ?
                    new String[]{item.oldMeter(), item.newMeter(), item.doctor(), item.note()} :
                    draft.getStringArray("values");
            for (int i = 0; i < fields.length; i++) {
                fields[i] = new EditText(MainActivity.this);
                fields[i].setText(values[i]);
                fields[i].setTextSize(17);
                fields[i].setInputType(i == 3 ? InputType.TYPE_CLASS_TEXT |
                        InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES :
                        InputType.TYPE_CLASS_TEXT);
                if (i == 3) {
                    fields[i].setMinLines(2);
                    fields[i].setGravity(Gravity.TOP | Gravity.START);
                } else {
                    fields[i].setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789,."));
                    fields[i].setRawInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                    fields[i].setSingleLine(true);
                }
                fields[i].setId(View.generateViewId());
            }
        }

        void show() {
            LinearLayout form = column();
            form.setFocusableInTouchMode(true);
            padding(form, 20, 12, 20, 6);
            form.addView(label("Datum und Uhrzeit", 15, MUTED, true));
            LinearLayout when = new LinearLayout(MainActivity.this);
            Button dateButton = button(DATE.format(date), TEAL, PALE);
            Button timeButton = button(TIME.format(time), TEAL, PALE);
            dateButton.setContentDescription("Datum " + DATE.format(date));
            timeButton.setContentDescription("Uhrzeit " + TIME.format(time));
            dateButton.setOnClickListener(v -> new DatePickerDialog(MainActivity.this,
                    (picker, year, month, day) -> {
                        date = LocalDate.of(year, month + 1, day);
                        dateButton.setText(DATE.format(date));
                        dateButton.setContentDescription("Datum " + DATE.format(date));
                    }, date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth()).show());
            timeButton.setOnClickListener(v -> new TimePickerDialog(MainActivity.this,
                    (picker, hour, minute) -> {
                        time = LocalTime.of(hour, minute);
                        timeButton.setText(TIME.format(time));
                        timeButton.setContentDescription("Uhrzeit " + TIME.format(time));
                    }, time.getHour(), time.getMinute(), true).show());
            addPair(when, dateButton, timeButton);
            addWithMargin(form, when, 6);
            for (int i = 0; i < fields.length; i++) {
                TextView caption = label(i == 3 ? "Notiz" : RESULT_LABELS[i], 15, MUTED, true);
                caption.setLabelFor(fields[i].getId());
                addWithMargin(form, caption, 10);
                form.addView(fields[i], new LinearLayout.LayoutParams(-1, -2));
            }
            ScrollView scroll = new ScrollView(MainActivity.this);
            scroll.addView(form);
            AlertDialog dialog = new AlertDialog.Builder(MainActivity.this)
                    .setTitle(index < 0 ? "Messung erfassen" : "Messung korrigieren")
                    .setView(scroll).setNegativeButton("Abbrechen", null)
                    .setPositiveButton("Speichern", null).create();
            dialog.setOnDismissListener(ignored -> editor = null);
            dialog.show();
            form.requestFocus();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> save(dialog));
        }

        private String[] values() {
            String[] values = new String[fields.length];
            for (int i = 0; i < fields.length; i++) values[i] = fields[i].getText().toString();
            return values;
        }

        Bundle draft() {
            Bundle bundle = new Bundle();
            bundle.putInt("index", index);
            bundle.putString("date", date.toString());
            bundle.putString("time", time.toString());
            bundle.putStringArray("values", values());
            return bundle;
        }

        private void save(AlertDialog dialog) {
            String[] values = values();
            for (int i = 0; i < 3; i++) {
                values[i] = values[i].trim();
                if (!Measurement.validValue(values[i])) {
                    fields[i].setError("Bitte eine Zahl eingeben.");
                    fields[i].requestFocus();
                    return;
                }
            }
            Measurement item = new Measurement(date, time, values[0], values[1], values[2], values[3]);
            if (!item.isValid()) {
                fields[0].setError("Bitte mindestens einen INR-Wert eingeben.");
                fields[0].requestFocus();
                return;
            }
            List<Measurement> updated = new ArrayList<>(measurements);
            if (index < 0) updated.add(item);
            else updated.set(index, item);
            if (persist(updated)) dialog.dismiss();
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (editor != null) state.putBundle("editor", editor.draft());
    }

    private void confirmDelete(int index) {
        Measurement item = measurements.get(index);
        new AlertDialog.Builder(this).setTitle("Messung entfernen?")
                .setMessage("Messung vom " + DATE.format(item.date()) + " um " + TIME.format(item.time()) + " Uhr")
                .setNegativeButton("Abbrechen", null).setPositiveButton("Entfernen", (dialog, button) -> {
                    List<Measurement> updated = new ArrayList<>(measurements);
                    updated.remove(index);
                    persist(updated);
                }).show();
    }

    private boolean persist(List<Measurement> updated) {
        updated.sort(RECENT_FIRST);
        try {
            store.save(updated);
            measurements = updated;
            renderHistory();
            return true;
        } catch (IOException error) {
            message("Speicherfehler", "Die Änderung konnte nicht gespeichert werden.");
            return false;
        }
    }

    private void chooseFile(boolean export) {
        Intent intent = new Intent(export ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(export ? "text/csv" : "*/*");
        if (export) intent.putExtra(Intent.EXTRA_TITLE, "INR-Protokoll-" + LocalDate.now() + ".csv");
        try {
            startActivityForResult(intent, export ? EXPORT_CSV : IMPORT_CSV);
        } catch (android.content.ActivityNotFoundException error) {
            message("Dateiauswahl fehlt", "Auf diesem Gerät ist keine Dateiauswahl verfügbar.");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent result) {
        super.onActivityResult(requestCode, resultCode, result);
        if (!storeAvailable || resultCode != RESULT_OK || result == null || result.getData() == null) return;
        Uri uri = result.getData();
        if (requestCode == EXPORT_CSV) exportCsv(uri);
        if (requestCode == IMPORT_CSV) importCsv(uri);
    }

    private void exportCsv(Uri uri) {
        try (OutputStreamWriter writer = new OutputStreamWriter(Objects.requireNonNull(
                getContentResolver().openOutputStream(uri, "wt")), StandardCharsets.UTF_8)) {
            writer.write('\ufeff');
            MeasurementCsv.write(writer, measurements);
        } catch (IOException | SecurityException | NullPointerException error) {
            message("CSV-Export fehlgeschlagen", "Die Datei konnte nicht geschrieben werden.");
            return;
        }
        Toast.makeText(this, "CSV-Datei gespeichert", Toast.LENGTH_SHORT).show();
    }

    private void importCsv(Uri uri) {
        List<Measurement> imported;
        try (InputStreamReader reader = new InputStreamReader(Objects.requireNonNull(
                getContentResolver().openInputStream(uri)), StandardCharsets.UTF_8)) {
            imported = MeasurementCsv.read(reader);
        } catch (IOException | SecurityException | NullPointerException error) {
            message("CSV-Import fehlgeschlagen", error instanceof IOException && error.getMessage() != null
                    ? error.getMessage() : "Die Datei konnte nicht geöffnet werden.");
            return;
        }
        List<Measurement> updated = new ArrayList<>(measurements);
        Map<Measurement, Integer> known = new HashMap<>();
        for (Measurement item : measurements) known.merge(item, 1, Integer::sum);
        for (Measurement item : imported) {
            int remaining = known.getOrDefault(item, 0);
            if (remaining > 0) known.put(item, remaining - 1);
            else updated.add(item);
        }
        int added = updated.size() - measurements.size();
        if (added == 0 || persist(updated)) {
            String status = added == 1 ? "1 Messung importiert" : added + " Messungen importiert";
            Toast.makeText(this, status, Toast.LENGTH_SHORT).show();
        }
    }

    private void message(String title, String detail) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(detail).setPositiveButton("OK", null).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void padding(View view, int left, int top, int right, int bottom) {
        view.setPadding(dp(left), dp(top), dp(right), dp(bottom));
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
        return background;
    }

    private Button button(String text, int foreground, int background) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTextColor(foreground);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setStateListAnimator(null);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22487068),
                shape(background, 14), null));
        padding(button, 10, 4, 10, 4);
        return button;
    }

    private void addWithMargin(LinearLayout layout, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top);
        layout.addView(child, params);
    }

    private void addPair(LinearLayout row, View first, View second) {
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -2, 1);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -2, 1);
        left.setMarginEnd(dp(8));
        row.addView(first, left);
        row.addView(second, right);
    }
}
