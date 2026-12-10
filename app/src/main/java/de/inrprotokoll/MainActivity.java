package de.inrprotokoll;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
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
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntConsumer;

public final class MainActivity extends Activity {
    private static final int IMPORT_CSV = 1;
    private static final int EXPORT_CSV = 2;
    private static final int EXPORT_PDF = 3;
    private static final int CONNECT_DRIVE = 9;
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
    private final SharedPreferences.OnSharedPreferenceChangeListener driveListener = (prefs, key) -> {
        if ("pulled".equals(key) && storeAvailable) reloadFromDrive();
    };
    private LinearLayout cards;
    private TextView count;
    private Button pdfButton;
    private CompletableFuture<PdfPrint> pendingPrint;
    private boolean resumed;
    private Editor editor;

    private SharedPreferences preferences;
    private Appearance appearance;
    private boolean compact;
    private boolean showingSettings;
    private Runnable unregisterSettingsBack;
    private ScrollView historyScroll;
    private LinearLayout historyScreen;
    private ScrollView settingsScreen;
    private int background, surface, ink, muted, accent, onPrimary, subtle, danger, dangerSurface;

    @Override public void onCreate(Bundle state) {
        preferences = getSharedPreferences("settings", MODE_PRIVATE);
        appearance = Appearance.valueOf(preferences.getString("appearance", Appearance.SYSTEM.name()));
        compact = preferences.getBoolean("compact", false);
        boolean dark = appearance.isDark(getResources().getConfiguration());
        setTheme(dark ? R.style.DarkAppTheme : R.style.AppTheme);
        configureColors(dark);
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
        Object retainedExport = getLastNonConfigurationInstance();
        if (retainedExport instanceof PdfExport export) watchPdfExport(export.result());
        if (state != null) {
            historyScroll.post(() -> historyScroll.scrollTo(0, state.getInt("historyScroll")));
            if (state.getBoolean("settings")) {
                showSettings(true);
                settingsScreen.post(() -> settingsScreen.scrollTo(0, state.getInt("settingsScroll")));
            }
        }
        if (state != null && state.containsKey("editor") && storeAvailable) {
            Bundle draft = state.getBundle("editor");
            int index = draft.getInt("index");
            if (index < 0 || (index < measurements.size() && Objects.equals(draft.getString("driveRevision"),
                    DriveBackup.settings(this).getString("pulled", null)))) showEditor(index, draft);
        }
    }

    private void configureColors(boolean dark) {
        background = dark ? 0xff10201e : 0xfff1f6f4;
        surface = dark ? 0xff1a302d : Color.WHITE;
        ink = dark ? 0xffe6f4f0 : 0xff142e2b;
        muted = dark ? 0xffafcbc5 : 0xff47605d;
        accent = dark ? 0xff91dcce : 0xff08655e;
        onPrimary = dark ? 0xff103a34 : Color.WHITE;
        subtle = dark ? 0xff27423d : 0xffe6f2ee;
        danger = dark ? 0xffffb3bc : 0xff962d39;
        dangerSurface = dark ? 0xff4a2930 : 0xffffeeee;
    }

    private void buildScreen() {
        LinearLayout root = column();
        root.setBackgroundColor(background);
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
        DriveBackup.settings(this).registerOnSharedPreferenceChangeListener(driveListener);
        setContentView(root);

        historyScreen = column();
        root.addView(historyScreen, new LinearLayout.LayoutParams(-1, -1));
        LinearLayout header = column();
        padding(header, 20, 14, 20, 12);
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.addView(label("INR-Protokoll", 27, ink, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        Button settings = button("Einstellungen", accent, subtle);
        settings.setOnClickListener(v -> showSettings(true));
        toolbar.addView(settings);
        header.addView(toolbar);
        Button add = button("Messung erfassen", onPrimary, accent);
        Drawable icon = getDrawable(R.mipmap.ic_launcher);
        icon.setBounds(0, 0, dp(36), dp(36));
        add.setCompoundDrawablesRelative(icon, null, null, null);
        add.setCompoundDrawablePadding(dp(12));
        add.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        add.setEnabled(storeAvailable);
        add.setOnClickListener(v -> showEditor(-1, null));
        addWithMargin(header, add, 14);
        historyScreen.addView(header);

        historyScroll = new ScrollView(this);
        historyScroll.setFillViewport(true);
        LinearLayout history = column();
        padding(history, 20, 8, 20, 16);
        count = label("", 17, muted, true);
        history.addView(count);
        pdfButton = button("PDF speichern und drucken", accent, subtle);
        pdfButton.setOnClickListener(v -> chooseFile(EXPORT_PDF));
        addWithMargin(history, pdfButton, 8);
        cards = column();
        history.addView(cards);
        historyScroll.addView(history);
        historyScreen.addView(historyScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        settingsScreen = new ScrollView(this);
        settingsScreen.setVisibility(View.GONE);
        root.addView(settingsScreen, new LinearLayout.LayoutParams(-1, -1));
        buildSettings();
        renderHistory();
    }

    private void buildSettings() {
        LinearLayout content = column();
        padding(content, 20, 14, 20, 20);
        Button back = button("‹  Protokoll", accent, subtle);
        back.setOnClickListener(v -> showSettings(false));
        content.addView(back, new LinearLayout.LayoutParams(-2, -2));
        addWithMargin(content, label("Einstellungen", 27, ink, true), 16);

        String[] themes = Arrays.stream(Appearance.values()).map(option -> option.label)
                .toArray(String[]::new);
        addChoices(content, "Farbschema", themes, appearance.ordinal(), selected -> {
            Appearance option = Appearance.values()[selected];
            if (option == appearance) return;
            preferences.edit().putString("appearance", option.name()).apply();
            recreate();
        });
        addChoices(content, "Darstellung", new String[]{"Kompakt", "Detailliert"},
                compact ? 0 : 1, selected -> {
                    compact = selected == 0;
                    preferences.edit().putBoolean("compact", compact).apply();
                    renderHistory();
                });

        addWithMargin(content, label("CSV-Sicherung", 19, ink, true), 22);
        Button importButton = button("CSV importieren", accent, subtle);
        Button exportButton = button("CSV exportieren", accent, subtle);
        importButton.setEnabled(storeAvailable);
        exportButton.setEnabled(storeAvailable);
        importButton.setOnClickListener(v -> chooseFile(IMPORT_CSV));
        exportButton.setOnClickListener(v -> chooseFile(EXPORT_CSV));
        addWithMargin(content, importButton, 8);
        addWithMargin(content, exportButton, 8);
        addDriveSettings(content);
        settingsScreen.addView(content);
    }

    private void reloadFromDrive() {
        try {
            measurements = store.load();
            measurements.sort(RECENT_FIRST);
            renderHistory();
        } catch (IOException error) {
            Toast.makeText(this, "Der lokale Stand konnte nicht geladen werden.", Toast.LENGTH_LONG).show();
        }
    }

    private void addDriveSettings(LinearLayout content) {
        TextView status = label("", 15, muted, false);
        Button connect = button("Vorhandene Drive-Datei verknüpfen", accent, subtle);
        Button create = button("Neue Drive-Datei anlegen", accent, subtle);
        Button disconnect = button("Drive-Verbindung trennen", accent, subtle);
        connect.setEnabled(storeAvailable);
        create.setEnabled(storeAvailable);
        connect.setOnClickListener(v -> chooseDrive(false));
        create.setOnClickListener(v -> chooseDrive(true));
        disconnect.setOnClickListener(v -> DriveBackup.disconnect(this));
        DriveSettingsView section = new DriveSettingsView(this, status, disconnect);
        section.addView(label("Google Drive", 19, ink, true));
        addWithMargin(section, label("Auf weiteren Geräten dieselbe Datei in Google Drive auswählen.",
                15, muted, false), 6);
        addWithMargin(section, status, 6);
        addWithMargin(section, connect, 8);
        addWithMargin(section, create, 8);
        addWithMargin(section, disconnect, 8);
        addWithMargin(content, section, 22);
    }

    private void chooseDrive(boolean create) {
        try {
            startActivityForResult(create ? DriveBackup.createDocument("INR-Protokoll") : DriveBackup.openDocument(),
                    CONNECT_DRIVE);
        } catch (android.content.ActivityNotFoundException error) {
            Toast.makeText(this, "Android-Dateiauswahl nicht verfügbar.", Toast.LENGTH_LONG).show();
        }
    }

    private void addChoices(LinearLayout content, String title, String[] options,
                            int selected, IntConsumer onSelection) {
        addWithMargin(content, label(title, 19, ink, true), 22);
        RadioGroup group = new RadioGroup(this);
        group.setOrientation(RadioGroup.VERTICAL);
        for (String option : options) {
            RadioButton radio = new RadioButton(this);
            radio.setId(View.generateViewId());
            radio.setText(option);
            radio.setTextColor(ink);
            radio.setTextSize(16);
            radio.setMinimumHeight(dp(48));
            group.addView(radio, new RadioGroup.LayoutParams(-1, -2));
        }
        group.check(group.getChildAt(selected).getId());
        group.setOnCheckedChangeListener((view, id) -> {
            int position = view.indexOfChild(view.findViewById(id));
            if (position >= 0) onSelection.accept(position);
        });
        addWithMargin(content, group, 4);
    }

    private void showSettings(boolean show) {
        showingSettings = show;
        historyScreen.setVisibility(show ? View.GONE : View.VISIBLE);
        settingsScreen.setVisibility(show ? View.VISIBLE : View.GONE);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            if (show && unregisterSettingsBack == null) {
                android.window.OnBackInvokedCallback callback = () -> showSettings(false);
                getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                        android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
                unregisterSettingsBack = () ->
                        getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(callback);
            } else if (!show && unregisterSettingsBack != null) {
                unregisterSettingsBack.run();
                unregisterSettingsBack = null;
            }
        }
        if (show) settingsScreen.announceForAccessibility("Einstellungen");
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (showingSettings) showSettings(false);
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (unregisterSettingsBack != null) unregisterSettingsBack.run();
        DriveBackup.settings(this).unregisterOnSharedPreferenceChangeListener(driveListener);
        super.onDestroy();
    }

    private void renderHistory() {
        cards.removeAllViews();
        int size = measurements.size();
        pdfButton.setEnabled(storeAvailable && size > 0 && pendingPrint == null);
        count.setText(size == 1 ? "1 Messung" : size + " Messungen");
        if (size == 0) {
            TextView empty = label(storeAvailable ? "Noch keine Messungen erfasst." :
                    "Messungen konnten nicht geladen werden.", 16, muted, false);
            padding(empty, 16, 20, 16, 20);
            empty.setBackground(shape(surface, 20));
            addWithMargin(cards, empty, 12);
        }
        for (int i = 0; i < size; i++) {
            int index = i;
            Measurement item = measurements.get(i);
            if (compact) {
                addWithMargin(cards, compactCard(index, item), 8);
            } else {
                LinearLayout card = column();
                card.setBackground(shape(surface, 20));
                padding(card, 14, 14, 14, 12);
                card.addView(label(timestamp(item), 17, ink, true));
                addWithMargin(card, results(item), 12);
                if (!item.note().isEmpty()) {
                    addWithMargin(card, label(item.note(), 15, ink, false), 12);
                }
                LinearLayout actions = new LinearLayout(this);
                Button edit = button("Korrigieren", accent, subtle);
                Button delete = button("Entfernen", danger, dangerSurface);
                edit.setOnClickListener(v -> showEditor(index, null));
                delete.setOnClickListener(v -> confirmDelete(index));
                addPair(actions, edit, delete);
                addWithMargin(card, actions, 12);
                addWithMargin(cards, card, 12);
            }
        }
    }

    private String timestamp(Measurement item) {
        return DATE.format(item.date()) + "  ·  " + TIME.format(item.time());
    }

    private LinearLayout results(Measurement item) {
        LinearLayout row = new LinearLayout(this);
        addResult(row, "Altgerät", item.oldMeter());
        addResult(row, "Neugerät", item.newMeter());
        addResult(row, "Arzt", item.doctor());
        return row;
    }

    private View compactCard(int index, Measurement item) {
        String values = "Alt " + displayValue(item.oldMeter()) + "  ·  Neu "
                + displayValue(item.newMeter()) + "  ·  Arzt " + displayValue(item.doctor());
        Button row = button(timestamp(item) + "\n" + values + "  ›", ink, surface);
        row.setSingleLine(false);
        row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        padding(row, 14, 8, 14, 8);
        row.setOnClickListener(view -> showMeasurement(index, item));
        return row;
    }

    private void showMeasurement(int index, Measurement item) {
        LinearLayout content = column();
        padding(content, 20, 8, 20, 12);
        content.addView(results(item));
        if (!item.note().isEmpty()) {
            addWithMargin(content, label(item.note(), 15, ink, false), 12);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        new AlertDialog.Builder(this).setTitle(timestamp(item)).setView(scroll)
                .setPositiveButton("Korrigieren", (dialog, button) -> {
                    if (currentMeasurement(index, item)) showEditor(index, null);
                })
                .setNeutralButton("Entfernen", (dialog, button) -> {
                    if (currentMeasurement(index, item)) confirmDelete(index);
                })
                .setNegativeButton("Schließen", null).show();
    }

    private boolean currentMeasurement(int index, Measurement item) {
        if (index < measurements.size() && measurements.get(index).equals(item)) return true;
        Toast.makeText(this, "Die Messung wurde inzwischen geändert.", Toast.LENGTH_SHORT).show();
        return false;
    }

    private String displayValue(String value) {
        return value.isEmpty() ? "—" : value;
    }

    private void addResult(LinearLayout row, String name, String value) {
        LinearLayout cell = column();
        padding(cell, 4, 5, 4, 5);
        cell.addView(label(name, 13, muted, false));
        cell.addView(label(displayValue(value), 20, ink, true));
        row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void showEditor(int index, Bundle draft) {
        editor = new Editor(index, draft);
        editor.show();
    }

    private final class Editor {
        private final int index;
        private final Measurement original;
        private final String driveRevision;
        private LocalDate date;
        private LocalTime time;
        private final EditText[] fields = new EditText[4];

        Editor(int index, Bundle draft) {
            this.index = index;
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
            Measurement item = index < 0 ? new Measurement(now.toLocalDate(),
                    now.toLocalTime(), "", "", "", "") :
                    measurements.get(index);
            original = item;
            driveRevision = DriveBackup.settings(MainActivity.this).getString("pulled", null);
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
            form.addView(label("Datum und Uhrzeit", 15, muted, true));
            LinearLayout when = new LinearLayout(MainActivity.this);
            Button dateButton = button(DATE.format(date), accent, subtle);
            Button timeButton = button(TIME.format(time), accent, subtle);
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
                TextView caption = label(i == 3 ? "Notiz" : RESULT_LABELS[i], 15, muted, true);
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
            bundle.putString("driveRevision", driveRevision);
            bundle.putString("date", date.toString());
            bundle.putString("time", time.toString());
            bundle.putStringArray("values", values());
            return bundle;
        }

        private void save(AlertDialog dialog) {
            if (index >= 0 && !currentMeasurement(index, original)) return;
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
        state.putBoolean("settings", showingSettings);
        state.putInt("historyScroll", historyScroll.getScrollY());
        state.putInt("settingsScroll", settingsScreen.getScrollY());
        if (editor != null) state.putBundle("editor", editor.draft());
    }

    private void confirmDelete(int index) {
        Measurement item = measurements.get(index);
        new AlertDialog.Builder(this).setTitle("Messung entfernen?")
                .setMessage("Messung vom " + DATE.format(item.date()) + " um " + TIME.format(item.time()) + " Uhr")
                .setNegativeButton("Abbrechen", null).setPositiveButton("Entfernen", (dialog, button) -> {
                    List<Measurement> updated = new ArrayList<>(measurements);
                    if (!currentMeasurement(index, item)) return;
                    updated.remove(index);
                    persist(updated);
                }).show();
    }

    private boolean persist(List<Measurement> updated) {
        updated.sort(RECENT_FIRST);
        try {
            store.save(updated);
            DriveBackup.request(this);
            measurements = updated;
            renderHistory();
            return true;
        } catch (IOException error) {
            message("Speicherfehler", "Die Änderung konnte nicht gespeichert werden.");
            return false;
        }
    }

    private void chooseFile(int request) {
        boolean export = request != IMPORT_CSV;
        boolean pdf = request == EXPORT_PDF;
        Intent intent = new Intent(export ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(pdf ? "application/pdf" : export ? "text/csv" : "*/*");
        if (export) {
            intent.putExtra(Intent.EXTRA_TITLE, "INR-Protokoll-" + LocalDate.now()
                    + (pdf ? ".pdf" : ".csv"));
        }
        try {
            startActivityForResult(intent, request);
        } catch (android.content.ActivityNotFoundException error) {
            message("Dateiauswahl fehlt", "Auf diesem Gerät ist keine Dateiauswahl verfügbar.");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent result) {
        super.onActivityResult(requestCode, resultCode, result);
        if (requestCode == CONNECT_DRIVE) {
            if (storeAvailable && resultCode == RESULT_OK && result != null) {
                String error = DriveBackup.connect(this, result);
                if (error != null) Toast.makeText(this, error, Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (!storeAvailable || resultCode != RESULT_OK || result == null || result.getData() == null) return;
        Uri uri = result.getData();
        if (requestCode == EXPORT_CSV) exportCsv(uri);
        if (requestCode == EXPORT_PDF) exportPdf(uri);
        if (requestCode == IMPORT_CSV) importCsv(uri);
    }

    private record PdfExport(CompletableFuture<PdfPrint> result) {}

    @Override public Object onRetainNonConfigurationInstance() {
        return pendingPrint == null ? null : new PdfExport(pendingPrint);
    }

    @Override protected void onResume() {
        super.onResume();
        if (storeAvailable) DriveBackup.request(this);
        resumed = true;
        finishPdfExport();
    }

    @Override protected void onPause() {
        resumed = false;
        super.onPause();
    }

    private void watchPdfExport(CompletableFuture<PdfPrint> result) {
        pendingPrint = result;
        pdfButton.setEnabled(false);
        result.whenComplete((pdf, error) -> runOnUiThread(this::finishPdfExport));
    }

    private void finishPdfExport() {
        if (!resumed || isFinishing() || isDestroyed() || pendingPrint == null || !pendingPrint.isDone()) {
            return;
        }
        PdfPrint pdf = pendingPrint.getNow(null);
        pendingPrint = null;
        pdfButton.setEnabled(storeAvailable && !measurements.isEmpty());
        if (pdf == null) {
            Toast.makeText(this, "Die PDF-Datei konnte nicht gespeichert werden.", Toast.LENGTH_LONG).show();
        } else if (!pdf.open(this, "INR-Protokoll")) {
            Toast.makeText(this, "PDF gespeichert. Der Druckdialog konnte nicht geöffnet werden.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void exportPdf(Uri uri) {
        List<Measurement> snapshot = measurements;
        boolean includeNotes = !compact;
        android.content.ContentResolver resolver = getContentResolver();
        CompletableFuture<PdfPrint> result = new CompletableFuture<>();
        watchPdfExport(result);
        new Thread(() -> {
            int pages;
            try (OutputStream output = resolver.openOutputStream(uri, "wt")) {
                if (output == null) throw new IOException("Kein Ausgabestream");
                List<String> rows = new ArrayList<>();
                for (Measurement item : snapshot) {
                    String row = timestamp(item) + "\nAltgerät: " + displayValue(item.oldMeter())
                            + "    Neugerät: " + displayValue(item.newMeter())
                            + "    Arzt: " + displayValue(item.doctor());
                    if (includeNotes && !item.note().isEmpty()) row += "\n" + item.note();
                    rows.add(row);
                }
                String summary = rows.size() == 1 ? "1 Messung" : rows.size() + " Messungen";
                pages = PdfList.write(output, "INR-Protokoll", summary, rows);
            } catch (IOException | SecurityException error) {
                result.complete(null);
                return;
            }
            result.complete(new PdfPrint(uri, pages));
        }, "pdf-export").start();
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
            imported = MeasurementCsv.read(DriveDocument.csvReader(reader));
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
