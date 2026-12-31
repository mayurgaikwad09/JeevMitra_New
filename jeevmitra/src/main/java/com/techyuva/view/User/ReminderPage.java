package com.techyuva.view.User;

import com.techyuva.Services.FeedingAlarmService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.dao.FeedingReminderDao;
import com.techyuva.model.FeedingReminder;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class ReminderPage {

    private static final String GREEN = "#12684f";
    private static final String DARK = "#0b3f31";
    private static final String BG = "#f2faf6";
    private static final String BORDER = "#d7ebe1";
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy");
    private static final DateTimeFormatter TIME_PREVIEW_FORMAT = DateTimeFormatter.ofPattern("hh:mm a", Locale.US);

    private final FeedingReminderDao dao = new FeedingReminderDao();
    private final List<FeedingReminder> entries = new ArrayList<>();

    private VBox scheduleList;
    private VBox historyRows;
    private VBox upcomingRows;
    private Label totalValue, fedValue, pendingValue, rateValue, syncLabel;

    public Scene getReminderScene(Runnable backToHome) {
        BorderPane root = new BorderPane();
        setBackground(root, BG, 0);

        VBox sidebar = Sidebar.create("Feeding Reminders");
        root.setLeft(sidebar);

        VBox content = new VBox(14);
        content.setPadding(new Insets(18));
        content.setFillWidth(true);

        HBox header = createHeader(backToHome);
        HBox stats = createStats();
        HBox mainRow = new HBox(14);
        mainRow.setAlignment(Pos.TOP_LEFT);

        VBox scheduleCard = createScheduleCard();
        VBox formCard = createFormCard();
        scheduleCard.setMinWidth(0);
        formCard.setMinWidth(0);
        HBox.setHgrow(scheduleCard, Priority.ALWAYS);
        HBox.setHgrow(formCard, Priority.ALWAYS);
        scheduleCard.prefWidthProperty().bind(mainRow.widthProperty().multiply(0.52));
        formCard.prefWidthProperty().bind(mainRow.widthProperty().multiply(0.48));
        mainRow.getChildren().addAll(scheduleCard, formCard);

        HBox bottomRow = new HBox(14, createHistoryCard(), createUpcomingCard());
        bottomRow.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(bottomRow.getChildren().get(0), Priority.ALWAYS);
        HBox.setHgrow(bottomRow.getChildren().get(1), Priority.ALWAYS);

        content.getChildren().addAll(header, stats, mainRow, bottomRow);
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setBackground(Background.EMPTY);
        root.setCenter(scroll);

        FeedingAlarmService.getInstance().setOnDataChanged(this::loadFromFirestore);
        loadFromFirestore();
        return com.techyuva.view.Login.NavigationManager.createSizedScene(root);
    }

    private void loadFromFirestore() {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated()) {
            syncLabel.setText("Please sign in to load your feeding reminders.");
            return;
        }
        syncLabel.setText("Loading reminders from Firebase...");
        dao.fetchRemindersForUser(s.getCurrentUser(), s.getIdToken())
                .whenComplete((list, err) -> Platform.runLater(() -> {
                    if (err != null) {
                        syncLabel.setText("Error: " + FirebaseAuthService.extractUserMessage(err));
                        return;
                    }
                    entries.clear();
                    entries.addAll(list);
                    FeedingAlarmService.getInstance().syncAndScheduleAll(list);
                    syncLabel.setText("Live synced • " + list.size() + " reminder(s) • Alarms active");
                    refreshAll();
                }));
    }

    private HBox createHeader(Runnable backToHome) {
        syncLabel = label("Alarms active while JeevMitra is open", 12, true, "#10543F");
        syncLabel.setStyle("-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-font-size:11.5px;"
                + "-fx-font-weight:bold;-fx-padding:4 11;-fx-background-radius:999;");

        VBox titleBox = new VBox(5,
                label("Feeding Reminders", 26, true, "#10543F"),
                label("Keep your furry friends healthy with exact custom meal alarms.", 13, false, "#718078"),
                syncLabel);
        titleBox.setAlignment(Pos.CENTER_LEFT);

        Button refresh = new Button("↻ Refresh");
        refresh.setPrefHeight(38);
        refresh.setMinWidth(114);
        styleButton(refresh, false);
        refresh.setOnAction(e -> loadFromFirestore());

        HBox actions = new HBox(10, refresh);
        actions.setAlignment(Pos.CENTER_RIGHT);

        HBox header = new HBox(16, titleBox, spacer(), actions);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(18, 22, 18, 22));
        setBackground(header, "#FFFFFF", 16);
        setBorder(header, "#D4E9DC", 16);
        header.setEffect(new javafx.scene.effect.DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08)));
        return header;
    }

    private HBox createStats() {
        totalValue = label("0", 27, true, DARK);
        fedValue = label("0", 27, true, GREEN);
        pendingValue = label("0", 27, true, "#bd4b40");
        rateValue = label("0%", 27, true, "#23628a");
        return new HBox(12,
                statCard("👥", "Total Pets", totalValue, "#e3f8eb"),
                statCard("🍚", "Fed Today", fedValue, "#e4f8eb"),
                statCard("◷", "Pending", pendingValue, "#fff0ee"),
                statCard("▥", "Completion Rate", rateValue, "#edf5ff"));
    }

    private VBox statCard(String icon, String title, Label value, String tint) {
        Label iconLabel = label(icon, 25, true, GREEN);
        Circle circle = new Circle(28, Color.web(tint));
        StackPane iconNode = new StackPane(circle, iconLabel);
        value.setTextFill(Color.web(GREEN));
        VBox texts = new VBox(2, label(title, 13, true, "#315b4d"), value);
        HBox inner = new HBox(14, iconNode, texts);
        inner.setAlignment(Pos.CENTER_LEFT);
        VBox card = new VBox(inner);
        card.setPadding(new Insets(12));
        setCard(card);
        HBox.setHgrow(card, Priority.ALWAYS);
        card.setMaxWidth(Double.MAX_VALUE);
        return card;
    }

    private VBox createScheduleCard() {
        Label title = label("▦  Today's Feeding Schedule", 19, true, DARK);
        Label date = label("▦  " + LocalDate.now().format(DATE_FORMAT), 13, false, "#547568");
        HBox heading = new HBox(title, spacer(), date);
        heading.setAlignment(Pos.CENTER_LEFT);
        scheduleList = new VBox(8);
        VBox card = new VBox(12, heading, separator(), scheduleList);
        card.setMinHeight(400);
        card.setPadding(new Insets(14));
        setCard(card);
        return card;
    }

    private VBox createFormCard() {
        Label title = label("⊕  Add Feeding Reminder", 18, true, DARK);

        TextField petName = new TextField();
        petName.setPromptText("Enter pet name (multiple reminders supported)");
        ComboBox<String> animal = new ComboBox<>();
        animal.getItems().addAll("Dog", "Cat", "Bird", "Rabbit", "Other");
        animal.setPromptText("Select type");
        animal.setMaxWidth(Double.MAX_VALUE);
        DatePicker date = new DatePicker(LocalDate.now());
        date.setMaxWidth(Double.MAX_VALUE);

        // CUSTOM TIME PICKER — ANY HOUR (01-12), ANY MINUTE (00-59), AM/PM
        LocalTime defaultTime = LocalTime.now().plusMinutes(5);
        int initHour24 = defaultTime.getHour();
        int initHour12 = initHour24 % 12 == 0 ? 12 : initHour24 % 12;
        String initAmPm = initHour24 >= 12 ? "PM" : "AM";

        Spinner<Integer> hourSpinner = new Spinner<>(1, 12, initHour12);
        hourSpinner.setEditable(true);
        hourSpinner.setPrefWidth(68);

        Spinner<Integer> minuteSpinner = new Spinner<>(0, 59, defaultTime.getMinute());
        minuteSpinner.setEditable(true);
        minuteSpinner.setPrefWidth(68);

        ComboBox<String> amPmBox = new ComboBox<>();
        amPmBox.getItems().addAll("AM", "PM");
        amPmBox.setValue(initAmPm);
        amPmBox.setPrefWidth(72);

        Label selectedTimePreview = label("", 12, true, GREEN);
        Runnable updatePreview = () -> {
            try {
                int h = hourSpinner.getValue();
                int m = minuteSpinner.getValue();
                LocalTime lt = FeedingReminder.toLocalTime(h, m, amPmBox.getValue());
                selectedTimePreview.setText("Selected Alarm: " + lt.format(TIME_PREVIEW_FORMAT));
            } catch (Exception ex) {
                selectedTimePreview.setText("Invalid time");
            }
        };
        hourSpinner.valueProperty().addListener((o, a, b) -> updatePreview.run());
        minuteSpinner.valueProperty().addListener((o, a, b) -> updatePreview.run());
        amPmBox.valueProperty().addListener((o, a, b) -> updatePreview.run());
        updatePreview.run();

        HBox customTimePicker = new HBox(6, hourSpinner, label(":", 16, true, DARK), minuteSpinner, amPmBox);
        customTimePicker.setAlignment(Pos.CENTER_LEFT);
        VBox timePickerBox = new VBox(4, customTimePicker, selectedTimePreview);

        TextField food = new TextField();
        food.setPromptText("e.g. Dog Food");
        TextField quantity = new TextField();
        quantity.setPromptText("e.g. 200g");
        TextArea notes = new TextArea();
        notes.setPromptText("e.g. Add supplements, warm water, specific diet...");
        notes.setPrefRowCount(3);
        notes.setWrapText(true);

        GridPane fields = new GridPane();
        fields.setHgap(10);
        fields.setVgap(9);
        addField(fields, "Pet Name *", petName, 0, 0);
        addField(fields, "Animal Type *", animal, 1, 0);
        addField(fields, "Feeding Date *", date, 0, 1);
        addField(fields, "Feeding Time (Custom) *", timePickerBox, 1, 1);
        addField(fields, "Food Type *", food, 0, 2);
        addField(fields, "Food Quantity *", quantity, 1, 2);
        fields.add(label("Special Instructions (Optional)", 12, true, "#315b4d"), 0, 3, 2, 1);
        fields.add(notes, 0, 4, 2, 1);
        petName.setMaxWidth(Double.MAX_VALUE);
        food.setMaxWidth(Double.MAX_VALUE);
        quantity.setMaxWidth(Double.MAX_VALUE);
        notes.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(petName, Priority.ALWAYS);
        GridPane.setHgrow(animal, Priority.ALWAYS);
        GridPane.setHgrow(date, Priority.ALWAYS);
        GridPane.setHgrow(timePickerBox, Priority.ALWAYS);
        GridPane.setHgrow(food, Priority.ALWAYS);
        GridPane.setHgrow(quantity, Priority.ALWAYS);

        Button save = new Button("▣  Save Reminder & Set Alarm");
        save.setMaxWidth(Double.MAX_VALUE);
        styleButton(save, true);
        Button reset = new Button("↻  Reset");
        styleButton(reset, false);

        reset.setOnAction(e -> {
            petName.clear();
            animal.getSelectionModel().clearSelection();
            date.setValue(LocalDate.now());
            LocalTime nt = LocalTime.now().plusMinutes(5);
            hourSpinner.getValueFactory().setValue(nt.getHour() % 12 == 0 ? 12 : nt.getHour() % 12);
            minuteSpinner.getValueFactory().setValue(nt.getMinute());
            amPmBox.setValue(nt.getHour() >= 12 ? "PM" : "AM");
            food.clear();
            quantity.clear();
            notes.clear();
            updatePreview.run();
        });

        save.setOnAction(e -> {
            SessionManager s = SessionManager.getInstance();
            if (!s.isAuthenticated()) {
                alert(Alert.AlertType.WARNING, "Sign In Required", "Please sign in before saving feeding reminders.");
                return;
            }
            if (petName.getText().trim().isEmpty() || animal.getValue() == null
                    || date.getValue() == null || food.getText().trim().isEmpty()
                    || quantity.getText().trim().isEmpty()) {
                alert(Alert.AlertType.WARNING, "Missing Details",
                        "Please fill in Pet Name, Animal Type, Date, Time, Food Type, and Quantity.");
                return;
            }

            // Commit any typed spinner text before reading values
            LocalTime selectedTime;
            try {
                hourSpinner.increment(0);
                minuteSpinner.increment(0);
                selectedTime = FeedingReminder.toLocalTime(
                        hourSpinner.getValue(), minuteSpinner.getValue(), amPmBox.getValue());
            } catch (Exception ex) {
                alert(Alert.AlertType.WARNING, "Invalid Time", "Please enter a valid hour (1–12) and minute (0–59).");
                return;
            }

            LocalDateTime scheduledDt = LocalDateTime.of(date.getValue(), selectedTime);
            if (!scheduledDt.isAfter(LocalDateTime.now())) {
                alert(Alert.AlertType.WARNING, "Past Time Selected",
                        "Please select a future date and time so the alarm can ring automatically.");
                return;
            }

            save.setDisable(true);
            save.setText("Saving...");
            FeedingReminder reminder = FeedingReminder.newPending(
                    s.getCurrentUser(), petName.getText().trim(), animal.getValue(),
                    date.getValue(), selectedTime, food.getText().trim(),
                    quantity.getText().trim(), notes.getText().trim());

            dao.createReminder(reminder, s.getIdToken()).whenComplete((saved, err) -> Platform.runLater(() -> {
                save.setDisable(false);
                save.setText("▣  Save Reminder & Set Alarm");
                if (err != null) {
                    alert(Alert.AlertType.ERROR, "Save Failed", FirebaseAuthService.extractUserMessage(err));
                    return;
                }
                entries.add(saved);
                FeedingAlarmService.getInstance().scheduleReminder(saved);
                refreshAll();
                alert(Alert.AlertType.INFORMATION, "Feeding Alarm Set!",
                        "Reminder saved to Firebase!\n\n"
                        + "ID: " + saved.getReminderId() + "\n"
                        + "Pet: " + saved.getPetName() + " (" + saved.getAnimalType() + ")\n"
                        + "Alarm Time: " + saved.getDisplayDate() + " at " + saved.getDisplayTime() + "\n\n"
                        + "Keep JeevMitra open (or minimized) for the alarm sound and popup to ring.");
                reset.fire();
            }));
        });

        HBox actions = new HBox(10, save, reset);
        HBox.setHgrow(save, Priority.ALWAYS);
        VBox form = new VBox(12, title, separator(), fields, actions);
        form.setMinHeight(400);
        form.setPadding(new Insets(14));
        setCard(form);
        return form;
    }

    private VBox createHistoryCard() {
        Label title = label("◷  Feeding History", 17, true, DARK);
        historyRows = new VBox(0);
        VBox card = new VBox(10, title, historyRows);
        card.setPadding(new Insets(14));
        setCard(card);
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private VBox createUpcomingCard() {
        Label title = label("♟  Upcoming Alarms", 17, true, DARK);
        upcomingRows = new VBox(6);
        VBox card = new VBox(10, title, upcomingRows);
        card.setPadding(new Insets(14));
        setCard(card);
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private void refreshAll() {
        if (scheduleList == null) return;
        scheduleList.getChildren().clear();
        historyRows.getChildren().clear();
        upcomingRows.getChildren().clear();

        historyRows.getChildren().add(tableHeader("Date", "Pet", "Time", "Food", "Status"));
        upcomingRows.getChildren().add(tableHeader("Date", "Time", "Pet", "Food", "Status"));

        Set<String> uniquePets = new HashSet<>();
        int fed = 0;
        int pending = 0;
        for (FeedingReminder r : entries) {
            uniquePets.add(r.getPetName().toLowerCase(Locale.ROOT));
            if (r.isCompleted()) fed++;
            else if (r.isPending()) pending++;

            scheduleList.getChildren().add(scheduleRow(r));
            historyRows.getChildren().add(tableRow(r.getDisplayDate(), r.getPetName(),
                    r.getDisplayTime(), r.getFoodType(), r.getStatus()));
            if (r.isPending()) {
                upcomingRows.getChildren().add(tableRow(r.getDisplayDate(), r.getDisplayTime(),
                        r.getPetName(), r.getFoodType(), r.getStatus()));
            }
        }
        if (entries.isEmpty()) {
            scheduleList.getChildren().add(label("No feeding reminders yet. Create one using the custom Time Picker →", 13, false, "#5c7b6e"));
        }

        totalValue.setText(String.valueOf(uniquePets.size()));
        fedValue.setText(String.valueOf(fed));
        pendingValue.setText(String.valueOf(pending));
        rateValue.setText(entries.isEmpty() ? "0%" : Math.round((fed * 100.0) / entries.size()) + "%");
    }

    private HBox scheduleRow(FeedingReminder entry) {
        ImageView petImage = image(entry.getPhotoPath(), 106, 68);
        VBox details = new VBox(4,
                label(entry.getPetName() + " (" + entry.getAnimalType() + ")", 15, true, DARK),
                label("◷  " + entry.getDisplayDate() + " at " + entry.getDisplayTime(), 12, true, GREEN),
                label("🍚  " + entry.getFoodType() + " (" + entry.getFoodQuantity() + ")", 12, false, "#59796c"));
        HBox.setHgrow(details, Priority.ALWAYS);

        Label status = label("●  " + entry.getStatus(), 11, true,
                entry.isCompleted() ? "#15834e" : "#bb7b00");
        status.setAlignment(Pos.CENTER);
        status.setMaxWidth(Double.MAX_VALUE);
        status.setPadding(new Insets(6, 9, 6, 9));
        setBackground(status, entry.isCompleted() ? "#e3f8eb" : "#fff3d9", 9);

        Button mark = new Button("✓  Mark as Fed");
        mark.setMaxWidth(Double.MAX_VALUE);
        styleButton(mark, true);
        mark.setDisable(entry.isCompleted());
        mark.setOnAction(e -> {
            FeedingAlarmService.getInstance().cancelAlarm(entry.getReminderId());
            FeedingAlarmService.getInstance().stopSound();
            SessionManager s = SessionManager.getInstance();
            if (!s.isAuthenticated()) return;
            mark.setDisable(true);
            dao.markAsFed(entry.getReminderId(), s.getIdToken())
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        if (err != null) {
                            mark.setDisable(false);
                            alert(Alert.AlertType.ERROR, "Update Failed", FirebaseAuthService.extractUserMessage(err));
                            return;
                        }
                        loadFromFirestore();
                    }));
        });

        VBox actions = new VBox(6, status, mark);
        actions.setPrefWidth(130);
        actions.setMinWidth(120);
        HBox row = new HBox(12, petImage, details, actions);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(8));
        setBackground(row, "#ffffff", 12);
        setBorder(row, BORDER, 12);
        return row;
    }

    private HBox tableHeader(String... values) {
        HBox row = new HBox(8);
        for (String v : values) {
            Label cell = label(v, 11, true, "#315b4d");
            cell.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(cell, Priority.ALWAYS);
            row.getChildren().add(cell);
        }
        row.setPadding(new Insets(7));
        setBackground(row, "#edf6f1", 7);
        return row;
    }

    private HBox tableRow(String... values) {
        HBox row = new HBox(8);
        for (String v : values) {
            Label cell = label(v, 11, false, "#56766a");
            cell.setMaxWidth(Double.MAX_VALUE);
            cell.setMinWidth(48);
            HBox.setHgrow(cell, Priority.ALWAYS);
            if ("COMPLETED".equalsIgnoreCase(v)) cell.setTextFill(Color.web("#16824d"));
            if ("PENDING".equalsIgnoreCase(v)) cell.setTextFill(Color.web("#bb7b00"));
            row.getChildren().add(cell);
        }
        row.setPadding(new Insets(6, 7, 6, 7));
        row.setBorder(new Border(new BorderStroke(Color.web(BORDER), Color.TRANSPARENT,
                Color.TRANSPARENT, Color.TRANSPARENT, BorderStrokeStyle.SOLID,
                BorderStrokeStyle.NONE, BorderStrokeStyle.NONE, BorderStrokeStyle.NONE,
                CornerRadii.EMPTY, new BorderWidths(0, 0, 1, 0), Insets.EMPTY)));
        return row;
    }

    private void addField(GridPane grid, String title, javafx.scene.Node field, int col, int row) {
        VBox box = new VBox(5, label(title, 12, true, "#315b4d"), field);
        box.setMinWidth(0);
        grid.add(box, col, row);
    }

    private ImageView image(String path, double width, double height) {
        Image img = null;
        try (var stream = getClass().getResourceAsStream(path)) {
            if (stream != null) img = new Image(stream);
        } catch (Exception ignored) { }
        ImageView view = img == null ? new ImageView() : new ImageView(img);
        view.setFitWidth(width);
        view.setFitHeight(height);
        view.setPreserveRatio(false);
        view.setSmooth(true);
        Rectangle clip = new Rectangle(width, height);
        clip.setArcWidth(14);
        clip.setArcHeight(14);
        view.setClip(clip);
        return view;
    }

    private Label label(String text, int size, boolean bold, String color) {
        Label l = new Label(text);
        l.setFont(Font.font("Arial", bold ? FontWeight.BOLD : FontWeight.NORMAL, size));
        l.setTextFill(Color.web(color == null || color.isBlank() ? DARK : color));
        l.setWrapText(true);
        return l;
    }

    private Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private Region separator() {
        Region line = new Region();
        line.setPrefHeight(1);
        line.setStyle("-fx-background-color:" + BORDER + ";");
        return line;
    }

    private void setCard(Region card) {
        setBackground(card, "#ffffff", 14);
        setBorder(card, BORDER, 14);
    }

    private void setBackground(Region r, String hex, double radius) {
        r.setBackground(new Background(new BackgroundFill(Color.web(hex), new CornerRadii(radius), Insets.EMPTY)));
    }

    private void setBorder(Region r, String hex, double radius) {
        r.setBorder(new Border(new BorderStroke(Color.web(hex), BorderStrokeStyle.SOLID,
                new CornerRadii(radius), new BorderWidths(1))));
    }

    private void styleButton(Button b, boolean primary) {
        b.setPrefHeight(Math.max(b.getPrefHeight(), 38));
        if (primary) {
            String normal = "-fx-background-color:#16815F;-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-font-size:13px;-fx-background-radius:10;-fx-padding:0 16;-fx-cursor:hand;";
            String hover = "-fx-background-color:#10543F;-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-font-size:13px;-fx-background-radius:10;-fx-padding:0 16;-fx-cursor:hand;";
            b.setStyle(normal);
            b.setOnMouseEntered(e -> b.setStyle(hover));
            b.setOnMouseExited(e -> b.setStyle(normal));
        } else {
            String normal = "-fx-background-color:#FFFFFF;-fx-text-fill:#10543F;-fx-font-weight:bold;"
                    + "-fx-font-size:13px;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                    + "-fx-border-radius:10;-fx-background-radius:10;-fx-padding:0 16;-fx-cursor:hand;";
            String hover = "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-font-weight:bold;"
                    + "-fx-font-size:13px;-fx-border-color:#16815F;-fx-border-width:1.2;"
                    + "-fx-border-radius:10;-fx-background-radius:10;-fx-padding:0 16;-fx-cursor:hand;";
            b.setStyle(normal);
            b.setOnMouseEntered(e -> b.setStyle(hover));
            b.setOnMouseExited(e -> b.setStyle(normal));
        }
    }

    private void alert(Alert.AlertType type, String header, String content) {
        Alert a = new Alert(type);
        a.setTitle("JeevMitra - Feeding Reminders");
        a.setHeaderText(header);
        a.setContentText(content);
        a.showAndWait();
    }
}
