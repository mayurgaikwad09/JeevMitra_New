package com.techyuva.view.Doctor;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.JitsiMeetService;
import com.techyuva.controller.AppointmentController;
import com.techyuva.model.Appointment;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.Instant;

/**
 * Dedicated Live Video Consultation window pairing:
 *   - Real WebRTC video room (Jitsi Meet: https://meet.jit.si/JeevMitra-<appointmentId>)
 *     providing real Mute/Unmute Mic, Camera On/Off, Screen Sharing, and two-way video/audio
 *     with the Pet Owner in the exact same room (no fake video canvas!).
 *   - Live call duration timer & Firestore documentation side panel:
 *       * Quick Consultation Notes (symptoms, observations, diagnosis, treatment)
 *       * Prescription Summary (medicine, dosage, frequency, duration, instructions)
 *   - Safe Save Notes & End Call persistence to Firestore appointments/{appointmentId}.
 */
public class LiveVideoCallWindow {

    private final Appointment appointment;
    private final AppointmentController controller;
    private final String roomUrl;
    private final String startedAtIso;
    private final Runnable onCallUpdated;

    private Timeline timer;
    private int elapsedSeconds = 0;

    public LiveVideoCallWindow(
            Appointment appointment,
            AppointmentController controller,
            String roomUrl,
            String startedAtIso,
            Runnable onCallUpdated
    ) {
        this.appointment = appointment;
        this.controller = controller;
        this.roomUrl = (roomUrl != null && !roomUrl.isBlank()) ? roomUrl : appointment.getEffectiveMeetingUrl();
        this.startedAtIso = (startedAtIso != null && !startedAtIso.isBlank()) ? startedAtIso : Instant.now().toString();
        this.onCallUpdated = onCallUpdated;
    }

    public void show() {
        Stage stage = new Stage();
        stage.initModality(Modality.NONE);
        stage.setTitle("Live Video Consultation — " + appointment.getAppointmentId());

        // Left: Real WebRTC Session Panel
        Label liveBadge = new Label("●  LIVE CALL • " + appointment.getAppointmentId());
        liveBadge.setStyle("-fx-background-color:#DCFCE7;-fx-text-fill:#166534;-fx-font-weight:bold;"
                + "-fx-font-size:12px;-fx-padding:6 12;-fx-background-radius:14;");

        Label timerLbl = new Label("Duration: 00:00");
        timerLbl.setStyle("-fx-font-size:22px;-fx-font-weight:bold;-fx-text-fill:white;");

        Label petHeader = new Label(appointment.getPetName() + " (" + appointment.getAnimalType()
                + (appointment.getBreed().isBlank() ? "" : " • " + appointment.getBreed()) + ")");
        petHeader.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:white;");

        Label ownerLbl = new Label("Owner: " + appointment.getUserName()
                + "  •  Reason: " + appointment.getReason());
        ownerLbl.setWrapText(true);
        ownerLbl.setStyle("-fx-font-size:13px;-fx-text-fill:#D8F3E8;");

        Label roomInfoLbl = new Label("Consultation Room URL (shared between Doctor & Pet Owner):");
        roomInfoLbl.setWrapText(true);
        roomInfoLbl.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#D8F3E8;");

        TextField roomUrlField = new TextField(roomUrl);
        roomUrlField.setEditable(false);
        roomUrlField.setFocusTraversable(true);
        roomUrlField.setStyle("-fx-background-color:#F3FAF5;-fx-text-fill:#1B5E42;-fx-border-color:#D4E9DC;"
                + "-fx-border-radius:8;-fx-background-radius:8;-fx-font-size:12px;-fx-padding:8 10;");

        VBox roomInfo = new VBox(6, roomInfoLbl, roomUrlField);
        roomInfo.setStyle("-fx-background-color:rgba(255,255,255,0.12);-fx-padding:12;-fx-background-radius:10;");

        Button openRoomBtn = new Button("📹  Open / Rejoin Live Video Room");
        openRoomBtn.setStyle("-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;-fx-font-weight:bold;"
                + "-fx-font-size:13.5px;-fx-padding:11 16;-fx-background-radius:8;-fx-cursor:hand;");
        openRoomBtn.setOnAction(e -> openBrowser(roomUrl));

        Button copyLinkBtn = new Button("Copy Meeting Link");
        copyLinkBtn.setStyle("-fx-background-color:#FFFFFF;-fx-text-fill:#1B5E42;-fx-border-color:#D4E9DC;"
                + "-fx-font-weight:bold;-fx-font-size:12.5px;-fx-padding:11 14;"
                + "-fx-background-radius:8;-fx-border-radius:8;-fx-cursor:hand;");
        copyLinkBtn.setOnAction(e -> JitsiMeetService.copyMeetingLink(roomUrl));

        Label mediaHint = new Label(
                "Consultation Room Details:\n"
                        + "• Allow camera & microphone permissions when prompted.\n"
                        + "• Both Doctor and Pet Owner join using Call ID: " + appointment.getAppointmentId());
        mediaHint.setWrapText(true);
        mediaHint.setStyle("-fx-font-size:12px;-fx-text-fill:#D8F3E8;");

        VBox callPanel = new VBox(16, liveBadge, petHeader, ownerLbl, timerLbl, roomInfo,
                new HBox(10, openRoomBtn, copyLinkBtn), mediaHint, new Region());
        VBox.setVgrow(callPanel.getChildren().get(callPanel.getChildren().size() - 1), Priority.ALWAYS);
        callPanel.setPadding(new Insets(22));
        callPanel.setPrefWidth(460);
        callPanel.setStyle("-fx-background-color:linear-gradient(to bottom,#064E3B,#0A3A2D);");

        // Right: Documentation Side Panel (Quick Consultation Notes + Prescription Summary)
        TextArea symptomsArea = area("Symptoms observed during consultation...", 2);
        TextArea obsArea = area("Doctor's physical/visual observations...", 2);
        TextArea diagArea = area("Clinical diagnosis / assessment...", 2);
        TextArea recArea = area("Treatment recommendations & follow-up advice...", 2);

        TextField medName = field("Medicine name");
        TextField dosage = field("Dosage (e.g. 5 ml)");
        TextField freq = field("Frequency (e.g. Twice daily)");
        TextField duration = field("Duration (e.g. 5 days)");
        TextArea instructions = area("Special administration instructions...", 2);

        // Pre-populate if previously saved notes exist
        if (!appointment.getCallNotes().isBlank()) {
            obsArea.setText(appointment.getCallNotes());
        }
        if (!appointment.getPrescriptionSummary().isBlank()) {
            instructions.setText(appointment.getPrescriptionSummary());
        }

        Label saveStatus = new Label("");
        saveStatus.setWrapText(true);
        saveStatus.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#15803D;");

        Button saveNotesBtn = new Button("💾  Save Notes / Prescription");
        saveNotesBtn.setStyle("-fx-background-color:#08765F;-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-font-size:13px;-fx-padding:10 14;-fx-background-radius:8;-fx-cursor:hand;");
        saveNotesBtn.setOnAction(e -> {
            String notesStr = buildNotesText(symptomsArea, obsArea, diagArea, recArea);
            String rxStr = buildPrescriptionText(medName, dosage, freq, duration, instructions);
            saveNotesBtn.setDisable(true);
            controller.saveCallNotesAndPrescription(appointment, notesStr, rxStr)
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        saveNotesBtn.setDisable(false);
                        if (err != null) {
                            saveStatus.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#B91C1C;");
                            saveStatus.setText("Save failed: " + FirebaseAuthService.extractUserMessage(err));
                        } else {
                            saveStatus.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#15803D;");
                            saveStatus.setText("✔ Notes & prescription saved to Firebase.");
                            if (onCallUpdated != null) onCallUpdated.run();
                        }
                    }));
        });

        Button endCallBtn = new Button("■  End Call & Save Summary");
        endCallBtn.setStyle("-fx-background-color:#B91C1C;-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-font-size:13px;-fx-padding:10 16;-fx-background-radius:8;-fx-cursor:hand;");
        endCallBtn.setOnAction(e -> {
            endCallBtn.setDisable(true);
            String notesStr = buildNotesText(symptomsArea, obsArea, diagArea, recArea);
            String rxStr = buildPrescriptionText(medName, dosage, freq, duration, instructions);
            controller.endVideoCallWithSummary(appointment, notesStr, rxStr, startedAtIso, Appointment.CONSULT_COMPLETED)
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        if (err != null) {
                            endCallBtn.setDisable(false);
                            showAlert(Alert.AlertType.ERROR, "End Call Error",
                                    FirebaseAuthService.extractUserMessage(err));
                            return;
                        }
                        stopTimer();
                        if (onCallUpdated != null) onCallUpdated.run();
                        stage.close();
                        showAlert(Alert.AlertType.INFORMATION, "Consultation Completed",
                                "Call " + appointment.getAppointmentId() + " moved to Video Call History.\n"
                                        + "Recorded duration: " + formatElapsed(elapsedSeconds));
                    }));
        });

        Button markMissedBtn = new Button("Mark Missed");
        markMissedBtn.setStyle("-fx-background-color:#E2E8F0;-fx-text-fill:#334155;-fx-font-weight:bold;"
                + "-fx-font-size:12px;-fx-padding:10 12;-fx-background-radius:8;-fx-cursor:hand;");
        markMissedBtn.setOnAction(e -> {
            controller.endVideoCallWithSummary(appointment, buildNotesText(symptomsArea, obsArea, diagArea, recArea),
                    buildPrescriptionText(medName, dosage, freq, duration, instructions),
                    startedAtIso, Appointment.CONSULT_MISSED)
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        stopTimer();
                        if (onCallUpdated != null) onCallUpdated.run();
                        stage.close();
                    }));
        });

        VBox notesBox = new VBox(8,
                heading("Quick Consultation Notes"),
                new Label("Symptoms Observed"), symptomsArea,
                new Label("Doctor's Observations"), obsArea,
                new Label("Diagnosis"), diagArea,
                new Label("Treatment Recommendations"), recArea,
                new Separator(),
                heading("Prescription Summary"),
                new HBox(8, medName, dosage),
                new HBox(8, freq, duration),
                new Label("Instructions"), instructions,
                saveStatus,
                new HBox(10, saveNotesBtn, endCallBtn, markMissedBtn)
        );
        HBox.setHgrow(medName, Priority.ALWAYS);
        HBox.setHgrow(dosage, Priority.ALWAYS);
        HBox.setHgrow(freq, Priority.ALWAYS);
        HBox.setHgrow(duration, Priority.ALWAYS);
        notesBox.setPadding(new Insets(18));
        notesBox.setStyle("-fx-background-color:#F5FBF8;");

        ScrollPane rightScroll = new ScrollPane(notesBox);
        rightScroll.setFitToWidth(true);
        HBox.setHgrow(rightScroll, Priority.ALWAYS);

        HBox root = new HBox(callPanel, rightScroll);
        stage.setScene(new Scene(root, 1080, 680));

        // Handle unexpected window close cleanly without falsely marking COMPLETED
        stage.setOnCloseRequest(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "End this consultation and save duration/notes to History?\n"
                            + "Choose Cancel to keep the call ACTIVE while you remain in the browser room.",
                    ButtonType.YES, ButtonType.NO, ButtonType.CANCEL);
            confirm.setHeaderText("Close Live Consultation Window?");
            var choice = confirm.showAndWait();
            if (choice.isEmpty() || choice.get() == ButtonType.CANCEL) {
                e.consume();
            } else if (choice.get() == ButtonType.YES) {
                e.consume();
                endCallBtn.fire();
            } else {
                stopTimer();
            }
        });

        // Start real duration ticker & launch shared browser room automatically
        timer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            elapsedSeconds++;
            timerLbl.setText("Duration: " + formatElapsed(elapsedSeconds));
        }));
        timer.setCycleCount(Timeline.INDEFINITE);
        timer.play();

        stage.show();
        openBrowser(roomUrl);
    }

    private void stopTimer() {
        if (timer != null) {
            timer.stop();
            timer = null;
        }
    }

    private void openBrowser(String url) {
        JitsiMeetService.openMeetingInBrowser(url);
    }

    private static String buildNotesText(TextArea sym, TextArea obs, TextArea diag, TextArea rec) {
        StringBuilder sb = new StringBuilder();
        appendIf(sb, "Symptoms Observed", sym.getText());
        appendIf(sb, "Observations", obs.getText());
        appendIf(sb, "Diagnosis", diag.getText());
        appendIf(sb, "Recommendations", rec.getText());
        return sb.toString().trim();
    }

    private static String buildPrescriptionText(TextField med, TextField dose, TextField freq, TextField dur, TextArea inst) {
        StringBuilder sb = new StringBuilder();
        appendIf(sb, "Medicine", med.getText());
        appendIf(sb, "Dosage", dose.getText());
        appendIf(sb, "Frequency", freq.getText());
        appendIf(sb, "Duration", dur.getText());
        appendIf(sb, "Instructions", inst.getText());
        return sb.toString().trim();
    }

    private static void appendIf(StringBuilder sb, String label, String val) {
        if (val != null && !val.isBlank()) {
            if (!sb.isEmpty()) sb.append("\n");
            sb.append(label).append(": ").append(val.trim());
        }
    }

    private static String formatElapsed(int totalSec) {
        int m = totalSec / 60;
        int s = totalSec % 60;
        return String.format("%02d:%02d", m, s);
    }

    private Label heading(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-size:15.5px;-fx-font-weight:bold;-fx-text-fill:#064E3B;");
        return l;
    }

    private TextField field(String prompt) {
        TextField tf = new TextField();
        tf.setPromptText(prompt);
        tf.setPrefHeight(34);
        return tf;
    }

    private TextArea area(String prompt, int rows) {
        TextArea ta = new TextArea();
        ta.setPromptText(prompt);
        ta.setPrefRowCount(rows);
        ta.setWrapText(true);
        return ta;
    }

    private void showAlert(Alert.AlertType type, String title, String msg) {
        Alert a = new Alert(type);
        a.setTitle(title);
        a.setHeaderText(title);
        a.setContentText(msg);
        a.showAndWait();
    }
}
