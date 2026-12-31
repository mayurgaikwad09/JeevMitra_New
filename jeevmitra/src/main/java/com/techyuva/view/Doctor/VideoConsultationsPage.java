package com.techyuva.view.Doctor;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.controller.AppointmentController;
import com.techyuva.controller.AppointmentController.VideoStats;
import com.techyuva.model.Appointment;

import javafx.animation.ScaleTransition;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Dedicated Veterinarian "Video Consultations" page accessed from the "Video Calls" sidebar tab.
 * Features:
 *   - 4 live Firestore statistics cards (Total, Upcoming Today, Completed, Missed/Cancelled)
 *   - Real-time Incoming Call Notification bar (REQUESTED calls on accepted appointments)
 *   - Upcoming / Active Video Calls cards (Join/Start Call, Reschedule, Cancel)
 *   - Search + Status + Date Range filters
 *   - Video Call History Table (View Notes, Download Summary, Follow-up / Call Again)
 */
public class VideoConsultationsPage extends VBox {

    private static final String GREEN = "#16815F";
    private static final String DARK_GREEN = "#10543F";
    private static final String BG = "#F3FAF5";

    private final AppointmentController controller;
    private final Runnable onDataChanged;
    private final AtomicBoolean callLaunchInFlight = new AtomicBoolean(false);

    private List<Appointment> latestAppointments = List.of();
    private final ObservableList<Appointment> historyItems = FXCollections.observableArrayList();

    private final Label totalVal = new Label("0");
    private final Label todayVal = new Label("0");
    private final Label completedVal = new Label("0");
    private final Label missedCancelVal = new Label("0");
    private final Label syncLabel = new Label("Live synced with Firebase");

    private final VBox incomingBannerHost = new VBox(8);
    private final VBox upcomingListBox = new VBox(10);
    private final TableView<Appointment> historyTable = new TableView<>(historyItems);

    private final TextField searchField = new TextField();
    private final ComboBox<String> statusFilter = new ComboBox<>();
    private final DatePicker fromDatePicker = new DatePicker();
    private final DatePicker toDatePicker = new DatePicker();

    public VideoConsultationsPage(
            AppointmentController controller,
            List<Appointment> initialAppointments,
            Runnable onBackToDashboard,
            Runnable onDataChanged
    ) {
        this.controller = controller;
        this.onDataChanged = onDataChanged;

        setSpacing(18);
        setPadding(new Insets(24, 26, 26, 26));
        setMinWidth(0);
        setMaxWidth(Double.MAX_VALUE);
        setFillWidth(true);
        setStyle("-fx-background-color:" + BG + ";");

        // 1. Header Card + Refresh button + Live Sync pill underneath title
        Label title = new Label("Video Consultations");
        title.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");
        Label subtitle = new Label("Manage upcoming video calls, conduct live consultations, and review call history.");
        subtitle.setWrapText(true);
        subtitle.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");
        syncLabel.setStyle(syncPillStyle(false));

        VBox titleBlock = new VBox(5, title, subtitle, syncLabel);
        titleBlock.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titleBlock, Priority.ALWAYS);

        Button refreshBtn = greenBtn("↻  Refresh");
        refreshBtn.setPrefHeight(40);
        refreshBtn.setMinWidth(122);
        refreshBtn.setEffect(new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.20)));
        attachHoverScale(refreshBtn, 1.035);
        refreshBtn.setOnAction(e -> { if (onDataChanged != null) onDataChanged.run(); });

        HBox headerRow = new HBox(18, titleBlock, refreshBtn);
        headerRow.setAlignment(Pos.CENTER_LEFT);
        headerRow.setPadding(new Insets(18, 22, 18, 22));
        headerRow.setMaxWidth(Double.MAX_VALUE);
        headerRow.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16;-fx-background-radius:16;");
        headerRow.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08)));

        // 2. Four Equal-Width Modern Stat Cards (GridPane prevents right-side clipping)
        GridPane stats = new GridPane();
        stats.setHgap(14);
        stats.setVgap(12);
        stats.setMaxWidth(Double.MAX_VALUE);
        for (int i = 0; i < 4; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(25);
            cc.setHgrow(Priority.ALWAYS);
            cc.setFillWidth(true);
            stats.getColumnConstraints().add(cc);
        }
        stats.add(statCard("Total Video Calls", totalVal, "#0284C7"), 0, 0);
        stats.add(statCard("Upcoming Today", todayVal, "#16815F"), 1, 0);
        stats.add(statCard("Completed Calls", completedVal, "#4F46E5"), 2, 0);
        stats.add(statCard("Missed / Cancelled", missedCancelVal, "#DC2626"), 3, 0);

        // 3. Upcoming / Active Video Calls Section
        Label upcomingTitle = new Label("Upcoming & Active Video Calls");
        upcomingTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");
        Label upcomingSub = new Label("Join active sessions, ring pet owners, reschedule, or manage upcoming calls.");
        upcomingSub.setStyle("-fx-font-size:12px;-fx-text-fill:#718078;");
        VBox upcomingHdr = new VBox(2, upcomingTitle, upcomingSub);
        VBox upcomingCard = whiteCard(upcomingHdr, upcomingListBox);

        // 4. Video Call History Filter Bar + Upgraded TableView
        Label historyTitle = new Label("Video Call History");
        historyTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");
        Label historySub = new Label("Search past consultations, filter by status or date range, view notes, and export summaries.");
        historySub.setStyle("-fx-font-size:12px;-fx-text-fill:#718078;");
        VBox historyHdr = new VBox(2, historyTitle, historySub);

        searchField.setPromptText("Search Pet Name, Owner Name, or Call ID...");
        searchField.setPrefWidth(250);
        searchField.setMinWidth(180);
        searchField.setPrefHeight(38);
        searchField.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-padding:0 12;-fx-font-size:13px;-fx-text-fill:#26352E;");
        searchField.textProperty().addListener((o, ov, nv) -> applyHistoryFilters());

        statusFilter.getItems().addAll("All Status", "COMPLETED", "MISSED", "CANCELLED");
        statusFilter.setValue("All Status");
        statusFilter.setPrefHeight(38);
        statusFilter.setPrefWidth(132);
        statusFilter.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-font-size:12.5px;");
        statusFilter.valueProperty().addListener((o, ov, nv) -> applyHistoryFilters());

        fromDatePicker.setPromptText("From date");
        fromDatePicker.setPrefWidth(136);
        fromDatePicker.setPrefHeight(38);
        fromDatePicker.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-font-size:12.5px;");
        fromDatePicker.valueProperty().addListener((o, ov, nv) -> applyHistoryFilters());

        toDatePicker.setPromptText("To date");
        toDatePicker.setPrefWidth(136);
        toDatePicker.setPrefHeight(38);
        toDatePicker.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-font-size:12.5px;");
        toDatePicker.valueProperty().addListener((o, ov, nv) -> applyHistoryFilters());

        Button resetBtn = new Button("Reset");
        resetBtn.setPrefHeight(38);
        resetBtn.setMinWidth(84);
        String resetNormal = "-fx-background-color:#FFFFFF;-fx-text-fill:#10543F;-fx-font-weight:bold;"
                + "-fx-font-size:12.5px;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:10;-fx-padding:0 16;-fx-background-radius:10;-fx-cursor:hand;";
        String resetHover = "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-font-weight:bold;"
                + "-fx-font-size:12.5px;-fx-border-color:#16815F;-fx-border-width:1.2;"
                + "-fx-border-radius:10;-fx-padding:0 16;-fx-background-radius:10;-fx-cursor:hand;";
        resetBtn.setStyle(resetNormal);
        resetBtn.setOnMouseEntered(e -> resetBtn.setStyle(resetHover));
        resetBtn.setOnMouseExited(e -> resetBtn.setStyle(resetNormal));
        attachHoverScale(resetBtn, 1.03);
        resetBtn.setOnAction(e -> {
            searchField.clear();
            statusFilter.setValue("All Status");
            fromDatePicker.setValue(null);
            toDatePicker.setValue(null);
            applyHistoryFilters();
        });

        FlowPane filterBar = new FlowPane(10, 10, searchField, statusFilter, fromDatePicker, toDatePicker, resetBtn);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.setPadding(new Insets(10, 12, 10, 12));
        filterBar.setStyle("-fx-background-color:#F8FCFA;-fx-border-color:#E0EFE5;-fx-border-radius:12;-fx-background-radius:12;");

        configureHistoryTable();
        VBox historyCard = whiteCard(historyHdr, filterBar, historyTable);

        getChildren().addAll(
                headerRow,
                incomingBannerHost,
                stats,
                upcomingCard,
                historyCard
        );

        refreshFromData(initialAppointments, "Live synced");
    }

    /** Updates stats, incoming call alert, upcoming cards, and history table in place without navigating away. */
    public void refreshFromData(List<Appointment> allAppointments, String syncMessage) {
        this.latestAppointments = allAppointments != null ? allAppointments : List.of();
        String msg = (syncMessage == null || syncMessage.isBlank()) ? "Live synced" : syncMessage.trim();
        boolean isErr = msg.toLowerCase().startsWith("error") || msg.toLowerCase().startsWith("sync note:");
        syncLabel.setStyle(syncPillStyle(isErr));
        syncLabel.setText("●  " + msg);

        VideoStats st = AppointmentController.computeVideoStats(latestAppointments);
        totalVal.setText(String.valueOf(st.total()));
        todayVal.setText(String.valueOf(st.upcomingToday()));
        completedVal.setText(String.valueOf(st.completed()));
        missedCancelVal.setText(String.valueOf(st.missedOrCancelled()));

        // Real-time Incoming Call Notification (User -> Doctor only; excludes Doctor's own outgoing rings)
        incomingBannerHost.getChildren().clear();
        latestAppointments.stream().filter(Appointment::isIncomingCallForDoctor).forEach(req -> {
            Label hdr = new Label("📞 Incoming Video Call Request — " + req.getAppointmentId());
            hdr.setStyle("-fx-font-size:15px;-fx-font-weight:bold;-fx-text-fill:#92400E;");
            Label meta = new Label("Pet: " + req.getPetName() + " (" + req.getAnimalType() + ")"
                    + "  •  Owner: " + req.getUserName() + "  •  Status: REQUESTED");
            meta.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#78350F;");
            Button acceptBtn = new Button("✓ Accept / Join Call");
            acceptBtn.setStyle("-fx-background-color:#15803D;-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-padding:8 14;-fx-background-radius:8;-fx-cursor:hand;");
            acceptBtn.setOnAction(e -> startOrJoinCall(req));
            Button declineBtn = new Button("✕ Decline");
            declineBtn.setStyle("-fx-background-color:#B91C1C;-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-padding:8 12;-fx-background-radius:8;-fx-cursor:hand;");
            declineBtn.setOnAction(e -> controller.declineVideoCall(req).whenComplete((v, err) ->
                    Platform.runLater(() -> {
                        if (err != null) alert(Alert.AlertType.ERROR, "Decline Failed", FirebaseAuthService.extractUserMessage(err));
                        else if (onDataChanged != null) onDataChanged.run();
                    })));
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            HBox banner = new HBox(12, new VBox(3, hdr, meta), sp, acceptBtn, declineBtn);
            banner.setAlignment(Pos.CENTER_LEFT);
            banner.setPadding(new Insets(12, 16, 12, 16));
            banner.setStyle("-fx-background-color:#FEF3C7;-fx-border-color:#F59E0B;-fx-border-width:2;"
                    + "-fx-border-radius:12;-fx-background-radius:12;");
            incomingBannerHost.getChildren().add(banner);
        });

        // Upcoming / Active cards
        upcomingListBox.getChildren().clear();
        List<Appointment> upcoming = latestAppointments.stream()
                .filter(Appointment::isUpcomingOrActiveCall)
                .toList();
        if (upcoming.isEmpty()) {
            upcomingListBox.getChildren().add(buildUpcomingEmptyState());
        } else {
            for (Appointment a : upcoming) {
                upcomingListBox.getChildren().add(buildUpcomingCard(a));
            }
        }

        applyHistoryFilters();
    }

    private VBox buildUpcomingEmptyState() {
        Label icon = new Label("📹");
        icon.setStyle("-fx-font-size:26px;");
        StackPane circle = new StackPane(icon);
        circle.setPrefSize(60, 60);
        circle.setMinSize(60, 60);
        circle.setMaxSize(60, 60);
        circle.setStyle("-fx-background-color:#E5F4E9;-fx-background-radius:999;");

        Label heading = new Label("No upcoming or active video calls.");
        heading.setStyle("-fx-font-size:15.5px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");
        Label hint = new Label("Scheduled video consultations and live incoming call requests will appear here automatically.");
        hint.setWrapText(true);
        hint.setStyle("-fx-font-size:12.5px;-fx-text-fill:#718078;");

        VBox box = new VBox(9, circle, heading, hint);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(30, 20, 30, 20));
        box.setMaxWidth(Double.MAX_VALUE);
        box.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-width:1.1;"
                + "-fx-border-style:dashed;-fx-border-radius:14;-fx-background-radius:14;");
        return box;
    }

    private VBox buildUpcomingCard(Appointment a) {
        String callLbl = a.getEffectiveCallStatusLabel();
        Label name = new Label(a.getPetName() + " (" + a.getAnimalType()
                + (a.getBreed().isBlank() ? "" : " • " + a.getBreed()) + ")");
        name.setStyle("-fx-font-size:15.5px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");

        Label idPill = new Label(a.getAppointmentId());
        idPill.setStyle("-fx-background-color:#FFFFFF;-fx-text-fill:#10543F;-fx-border-color:#D4E9DC;"
                + "-fx-border-radius:8;-fx-background-radius:8;-fx-font-size:11px;-fx-font-weight:bold;-fx-padding:3 8;");

        Label timeBadge = new Label("◷  " + a.getDate() + " • " + a.getTime());
        timeBadge.setStyle("-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;"
                + "-fx-font-size:11px;-fx-font-weight:bold;-fx-padding:4 10;-fx-background-radius:999;");

        Label badge = buildCallStatusBadge(callLbl);

        Region topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);
        HBox titleRow = new HBox(8, name, idPill, topSpacer, timeBadge, badge);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        Label ownerLbl = new Label("Owner: " + (a.getUserName().isBlank() ? "Pet Owner" : a.getUserName())
                + (a.getContactNumber().isBlank() ? "" : "  •  " + a.getContactNumber()));
        ownerLbl.setWrapText(true);
        ownerLbl.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#26352E;");

        Label reasonLbl = new Label("Reason: " + (a.getReason().isBlank() ? "General video consultation" : a.getReason()));
        reasonLbl.setWrapText(true);
        reasonLbl.setStyle("-fx-font-size:12px;-fx-text-fill:#718078;");

        Button callUserBtn = callActionBtn(
                a.isOutgoingCallByDoctor() ? "📞 Ring Again" : "📞 Call User",
                "#16815F", "#FFFFFF", "#16815F", 112);
        callUserBtn.setDisable(!a.isAcceptedOrApproved() || a.isCallActive());
        callUserBtn.setOnAction(e -> ringUser(a));

        Button joinBtn = callActionBtn(
                a.isCallActive() ? "📹 Rejoin Call" : "📹 Join / Start Call",
                "#1B5E42", "#FFFFFF", "#1B5E42", 136);
        joinBtn.setOnAction(e -> startOrJoinCall(a));

        Button copyLinkBtn = callActionBtn("Copy Meeting Link", "#FFFFFF", "#1B5E42", "#D4E9DC", 134);
        copyLinkBtn.setOnAction(e -> com.techyuva.Services.JitsiMeetService.copyMeetingLink(a.getEffectiveMeetingUrl()));

        Button reschedBtn = callActionBtn("Reschedule", "#FEF3C7", "#92400E", "#FDE68A", 100);
        reschedBtn.setOnAction(e -> openRescheduleDialog(a));

        Button cancelBtn = callActionBtn("Cancel", "#FEE2E2", "#991B1B", "#FECACA", 80);
        cancelBtn.setOnAction(e -> {
            TextInputDialog dlg = new TextInputDialog("Doctor unavailable — please reschedule.");
            dlg.setTitle("Cancel Video Consultation");
            dlg.setHeaderText("Cancel consultation " + a.getAppointmentId() + "?");
            dlg.setContentText("Reason (synced with pet owner):");
            dlg.showAndWait().ifPresent(reason -> controller.cancelVideoConsultation(a, reason)
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        if (err != null) alert(Alert.AlertType.ERROR, "Cancel Failed", FirebaseAuthService.extractUserMessage(err));
                        else if (onDataChanged != null) onDataChanged.run();
                    })));
        });

        FlowPane actionRow = new FlowPane(8, 8, callUserBtn, joinBtn, copyLinkBtn, reschedBtn, cancelBtn);
        actionRow.setAlignment(Pos.CENTER_RIGHT);

        Region divider = new Region();
        divider.setPrefHeight(1);
        divider.setMaxHeight(1);
        divider.setStyle("-fx-background-color:#E2EFE7;");

        VBox card = new VBox(8, titleRow, ownerLbl, reasonLbl, divider, actionRow);
        card.setPadding(new Insets(14, 16, 14, 16));
        card.setMaxWidth(Double.MAX_VALUE);
        String normalStyle = "-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:14;-fx-background-radius:14;";
        String hoverStyle = "-fx-background-color:#EAF6EE;-fx-border-color:#16815F;-fx-border-width:1.3;"
                + "-fx-border-radius:14;-fx-background-radius:14;";
        DropShadow normalShadow = new DropShadow(10, 0, 2, Color.rgb(16, 84, 63, 0.06));
        DropShadow hoverShadow = new DropShadow(16, 0, 4, Color.rgb(16, 84, 63, 0.13));
        card.setStyle(normalStyle);
        card.setEffect(normalShadow);
        card.setOnMouseEntered(e -> { card.setStyle(hoverStyle); card.setEffect(hoverShadow); });
        card.setOnMouseExited(e -> { card.setStyle(normalStyle); card.setEffect(normalShadow); });
        return card;
    }

    private Button callActionBtn(String text, String bgHex, String fgHex, String borderHex, double minWidth) {
        Button b = new Button(text);
        b.setPrefHeight(34);
        b.setMinWidth(minWidth);
        b.setStyle("-fx-background-color:" + bgHex + ";-fx-text-fill:" + fgHex
                + ";-fx-border-color:" + borderHex + ";-fx-border-width:1.1;"
                + "-fx-font-weight:bold;-fx-font-size:12px;-fx-padding:0 12;"
                + "-fx-background-radius:9;-fx-border-radius:9;-fx-cursor:hand;");
        attachHoverScale(b, 1.03);
        return b;
    }

    private void ringUser(Appointment a) {
        if (!a.isAcceptedOrApproved()) {
            alert(Alert.AlertType.WARNING, "Appointment Not Accepted",
                    "Please accept this appointment first before calling the pet owner.");
            return;
        }
        controller.requestVideoCallByDoctor(a).whenComplete((roomUrl, err) -> Platform.runLater(() -> {
            if (err != null) {
                alert(Alert.AlertType.ERROR, "Call User Failed", FirebaseAuthService.extractUserMessage(err));
                return;
            }
            if (onDataChanged != null) onDataChanged.run();
            alert(Alert.AlertType.INFORMATION, "Calling Pet Owner",
                    "Incoming video call notification sent to " + a.getUserName()
                            + " for " + a.getPetName() + " (" + a.getAppointmentId() + ").\n\n"
                            + "Once they accept, click 'Rejoin Live Call' or 'Join / Start Call' to enter the same room:\n"
                            + roomUrl);
        }));
    }

    private void startOrJoinCall(Appointment a) {
        if (!callLaunchInFlight.compareAndSet(false, true)) {
            alert(Alert.AlertType.INFORMATION, "Call In Progress",
                    "A consultation room is already being launched. Please wait a moment.");
            return;
        }
        String startedAt = a.getCallStartedAt().isBlank() ? Instant.now().toString() : a.getCallStartedAt();
        controller.startOrAcceptVideoCall(a).whenComplete((roomUrl, err) -> Platform.runLater(() -> {
            callLaunchInFlight.set(false);
            if (err != null) {
                alert(Alert.AlertType.ERROR, "Cannot Start Call", FirebaseAuthService.extractUserMessage(err));
                return;
            }
            if (onDataChanged != null) onDataChanged.run();
            new LiveVideoCallWindow(a, controller, roomUrl, startedAt, onDataChanged).show();
        }));
    }

    private void applyHistoryFilters() {
        List<Appointment> filtered = AppointmentController.filterVideoHistory(
                latestAppointments,
                searchField.getText(),
                statusFilter.getValue(),
                fromDatePicker.getValue(),
                toDatePicker.getValue()
        );
        historyItems.setAll(filtered);
        if (filtered.isEmpty()) {
            boolean hasQuery = (searchField.getText() != null && !searchField.getText().isBlank())
                    || !"All Status".equals(statusFilter.getValue())
                    || fromDatePicker.getValue() != null
                    || toDatePicker.getValue() != null;
            historyTable.setPlaceholder(new Label(hasQuery
                    ? "No video consultation history matches your search/filters."
                    : "No completed, missed, or cancelled video calls yet."));
        }
    }

    private void configureHistoryTable() {
        historyTable.setMinWidth(0);
        historyTable.setMaxWidth(Double.MAX_VALUE);
        historyTable.setFixedCellSize(48);
        historyTable.setPrefHeight(340);
        historyTable.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        historyTable.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:12;-fx-background-radius:12;-fx-table-cell-border-color:#EAF3EC;"
                + "-fx-font-size:12.5px;");

        // Subtle alternating rows + smooth hover highlight
        historyTable.setRowFactory(tv -> {
            TableRow<Appointment> row = new TableRow<>() {
                @Override
                protected void updateItem(Appointment item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setStyle("-fx-background-color:transparent;");
                    } else if (isSelected()) {
                        setStyle("-fx-background-color:#DDF2E5;");
                    } else {
                        String bg = getIndex() % 2 == 0 ? "#FFFFFF" : "#F8FCFA";
                        setStyle("-fx-background-color:" + bg + ";");
                    }
                }
            };
            row.setOnMouseEntered(e -> {
                if (!row.isEmpty() && !row.isSelected()) {
                    row.setStyle("-fx-background-color:#EBF7F0;");
                }
            });
            row.setOnMouseExited(e -> {
                if (!row.isEmpty() && !row.isSelected()) {
                    String bg = row.getIndex() % 2 == 0 ? "#FFFFFF" : "#F8FCFA";
                    row.setStyle("-fx-background-color:" + bg + ";");
                }
            });
            return row;
        });

        TableColumn<Appointment, String> statusCol = new TableColumn<>("Status");
        statusCol.setPrefWidth(112);
        statusCol.setMinWidth(100);
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getEffectiveCallStatusLabel()));
        statusCol.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null || status.isBlank()) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setText(null);
                    setGraphic(buildCallStatusBadge(status));
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<Appointment, Void> actCol = new TableColumn<>("Actions");
        actCol.setPrefWidth(322);
        actCol.setMinWidth(308);
        actCol.setCellFactory(c -> new TableCell<>() {
            private final Button notesBtn = miniBtn("View Notes", "#16815F");
            private final Button dlBtn = miniBtn("Download Summary", "#2563EB");
            private final Button followBtn = miniBtn("Follow-up", "#6D28D9");
            private final HBox box = new HBox(6, notesBtn, dlBtn, followBtn);
            {
                box.setAlignment(Pos.CENTER_LEFT);
                notesBtn.setOnAction(e -> { Appointment a = item(); if (a != null) showNotesModal(a); });
                dlBtn.setOnAction(e -> { Appointment a = item(); if (a != null) downloadSummary(a); });
                followBtn.setOnAction(e -> { Appointment a = item(); if (a != null) openFollowUpDialog(a); });
            }
            private Appointment item() {
                int i = getIndex();
                return (i >= 0 && i < getTableView().getItems().size()) ? getTableView().getItems().get(i) : null;
            }
            @Override
            protected void updateItem(Void v, boolean empty) {
                super.updateItem(v, empty);
                setGraphic(empty || item() == null ? null : box);
            }
        });

        historyTable.getColumns().addAll(
                col("Call ID", 102, Appointment::getAppointmentId),
                col("Pet Name & Breed", 140, a -> a.getPetName() + (a.getBreed().isBlank() ? " (" + a.getAnimalType() + ")" : " (" + a.getBreed() + ")")),
                col("Owner Name", 112, Appointment::getUserName),
                col("Date & Time", 142, a -> a.getDate() + " • " + a.getTime()),
                col("Duration", 76, Appointment::getFormattedCallDuration),
                statusCol,
                actCol
        );

        installHistoryHeaderStyling();
    }

    /** Applies #0F4C5C deep teal header bar & crisp white bold text strictly to historyTable only. */
    private void installHistoryHeaderStyling() {
        historyTable.skinProperty().addListener((o, ov, nv) -> Platform.runLater(this::applyHistoryHeaderStyles));
        historyTable.sceneProperty().addListener((o, ov, nv) -> {
            if (nv != null) Platform.runLater(this::applyHistoryHeaderStyles);
        });
        historyTable.widthProperty().addListener((o, ov, nv) -> Platform.runLater(this::applyHistoryHeaderStyles));
        Platform.runLater(this::applyHistoryHeaderStyles);
    }

    private void applyHistoryHeaderStyles() {
        Node headerBg = historyTable.lookup(".column-header-background");
        if (headerBg == null) return;

        headerBg.setStyle("-fx-background-color:#0F4C5C;-fx-background-insets:0;"
                + "-fx-background-radius:11 11 0 0;-fx-padding:0;");

        for (Node nested : headerBg.lookupAll(".nested-column-header")) {
            nested.setStyle("-fx-background-color:#0F4C5C;-fx-background-insets:0;"
                    + "-fx-background-radius:11 11 0 0;-fx-padding:0;");
        }

        Node filler = headerBg.lookup(".filler");
        if (filler != null) {
            filler.setStyle("-fx-background-color:#0F4C5C;-fx-background-insets:0;"
                    + "-fx-background-radius:0 11 0 0;-fx-border-color:transparent;");
        }

        Node menuBtn = headerBg.lookup(".show-hide-columns-button");
        if (menuBtn != null) {
            menuBtn.setStyle("-fx-background-color:#0F4C5C;-fx-background-insets:0;"
                    + "-fx-background-radius:0 11 0 0;");
        }

        var headers = headerBg.lookupAll(".column-header").stream()
                .filter(n -> !n.getStyleClass().contains("nested-column-header") && n.lookup(".label") != null)
                .toList();
        for (int i = 0; i < headers.size(); i++) {
            Node header = headers.get(i);
            String radius = (i == 0) ? "11 0 0 0" : "0";
            String divider = (i == headers.size() - 1)
                    ? "-fx-border-color:transparent;-fx-border-width:0;"
                    : "-fx-border-color:transparent rgba(255,255,255,0.22) transparent transparent;-fx-border-width:0 1 0 0;";
            header.setStyle("-fx-background-color:#0F4C5C;-fx-background-insets:0;"
                    + "-fx-background-radius:" + radius + ";"
                    + divider + "-fx-padding:10 10 10 10;");
            for (Node lbl : header.lookupAll(".label")) {
                lbl.setStyle("-fx-text-fill:#FFFFFF;-fx-font-weight:bold;"
                        + "-fx-font-size:12.5px;-fx-alignment:CENTER_LEFT;");
            }
        }
    }

    private void showNotesModal(Appointment a) {
        String content = "Call ID: " + a.getAppointmentId()
                + "\nPet: " + a.getAnimalSummary()
                + "\nOwner: " + a.getUserName()
                + "\nDate & Time: " + a.getDate() + " • " + a.getTime()
                + "\nDuration: " + a.getFormattedCallDuration()
                + "\nStatus: " + a.getEffectiveCallStatusLabel()
                + "\n\n--- Quick Consultation Notes ---\n"
                + (a.getCallNotes().isBlank() ? "No consultation notes saved." : a.getCallNotes())
                + "\n\n--- Prescription Summary ---\n"
                + (a.getPrescriptionSummary().isBlank() ? "No prescription saved." : a.getPrescriptionSummary());
        alert(Alert.AlertType.INFORMATION, "Consultation Notes — " + a.getAppointmentId(), content);
    }

    private void downloadSummary(Appointment a) {
        FileChooser fc = new FileChooser();
        fc.setTitle("Save Consultation Summary");
        fc.setInitialFileName("JeevMitra_Consultation_" + a.getAppointmentId() + ".txt");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text Summary", "*.txt"));
        File out = fc.showSaveDialog(getScene() != null ? getScene().getWindow() : null);
        if (out == null) return;
        String body = "========================================\n"
                + "  JEEVMITRA VETERINARY CONSULTATION SUMMARY\n"
                + "========================================\n"
                + "Call ID         : " + a.getAppointmentId() + "\n"
                + "Veterinarian    : " + a.getDoctorName() + "\n"
                + "Owner           : " + a.getUserName() + " (" + a.getContactNumber() + ")\n"
                + "Pet             : " + a.getAnimalSummary() + "\n"
                + "Scheduled       : " + a.getDate() + " | " + a.getTime() + "\n"
                + "Call Started    : " + a.getCallStartedAt() + "\n"
                + "Call Ended      : " + a.getCallEndedAt() + "\n"
                + "Duration        : " + a.getFormattedCallDuration() + "\n"
                + "Final Status    : " + a.getEffectiveCallStatusLabel() + "\n"
                + "Reason          : " + a.getReason() + "\n\n"
                + "--- Consultation Notes ---\n"
                + (a.getCallNotes().isBlank() ? "None recorded." : a.getCallNotes()) + "\n\n"
                + "--- Prescription Summary ---\n"
                + (a.getPrescriptionSummary().isBlank() ? "None recorded." : a.getPrescriptionSummary()) + "\n";
        try {
            Files.writeString(out.toPath(), body, StandardCharsets.UTF_8);
            alert(Alert.AlertType.INFORMATION, "Summary Downloaded", "Saved consultation summary to:\n" + out.getAbsolutePath());
        } catch (Exception ex) {
            alert(Alert.AlertType.ERROR, "Save Failed", "Could not write summary file: " + ex.getMessage());
        }
    }

    private void openRescheduleDialog(Appointment a) {
        Stage dlg = new Stage();
        dlg.initModality(Modality.APPLICATION_MODAL);
        dlg.setTitle("Reschedule Call — " + a.getAppointmentId());
        DatePicker dp = new DatePicker(LocalDate.now().plusDays(1));
        ComboBox<String> slot = new ComboBox<>();
        slot.getItems().addAll("09:00 AM - 10:00 AM", "10:00 AM - 11:00 AM", "11:00 AM - 12:00 PM",
                "12:00 PM - 01:00 PM", "02:00 PM - 03:00 PM", "03:00 PM - 04:00 PM", "04:00 PM - 05:00 PM");
        slot.setValue("10:00 AM - 11:00 AM");
        TextField note = new TextField();
        note.setPromptText("Message for owner (optional)");
        Button send = greenBtn("Send Reschedule Proposal");
        send.setOnAction(e -> {
            if (dp.getValue() == null || slot.getValue() == null) return;
            send.setDisable(true);
            controller.proposeReschedule(a, dp.getValue().toString(), slot.getValue(), note.getText())
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        send.setDisable(false);
                        if (err != null) alert(Alert.AlertType.ERROR, "Reschedule Failed", FirebaseAuthService.extractUserMessage(err));
                        else {
                            dlg.close();
                            if (onDataChanged != null) onDataChanged.run();
                        }
                    }));
        });
        VBox box = new VBox(10, new Label("New Date"), dp, new Label("Time Slot"), slot, new Label("Note"), note, send);
        box.setPadding(new Insets(18));
        dlg.setScene(new Scene(box, 360, 300));
        dlg.showAndWait();
    }

    private void openFollowUpDialog(Appointment source) {
        Stage dlg = new Stage();
        dlg.initModality(Modality.APPLICATION_MODAL);
        dlg.setTitle("Schedule Follow-up — " + source.getPetName());
        DatePicker dp = new DatePicker(LocalDate.now().plusDays(7));
        ComboBox<String> slot = new ComboBox<>();
        slot.getItems().addAll("09:00 AM - 10:00 AM", "10:00 AM - 11:00 AM", "11:00 AM - 12:00 PM",
                "12:00 PM - 01:00 PM", "02:00 PM - 03:00 PM", "03:00 PM - 04:00 PM", "04:00 PM - 05:00 PM");
        slot.setValue("10:00 AM - 11:00 AM");
        TextField reason = new TextField("Follow-up for " + source.getPetName() + " (" + source.getAppointmentId() + ")");
        Button createBtn = greenBtn("Schedule Follow-up Call");
        createBtn.setOnAction(e -> {
            createBtn.setDisable(true);
            controller.scheduleFollowUpConsultation(source, dp.getValue().toString(), slot.getValue(), reason.getText())
                    .whenComplete((created, err) -> Platform.runLater(() -> {
                        createBtn.setDisable(false);
                        if (err != null) alert(Alert.AlertType.ERROR, "Failed", FirebaseAuthService.extractUserMessage(err));
                        else {
                            dlg.close();
                            alert(Alert.AlertType.INFORMATION, "Follow-up Scheduled",
                                    "Created follow-up video consultation " + created.getAppointmentId() + " in Firebase.");
                            if (onDataChanged != null) onDataChanged.run();
                        }
                    }));
        });
        VBox box = new VBox(10, new Label("Follow-up Date"), dp, new Label("Time Slot"), slot,
                new Label("Reason"), reason, createBtn);
        box.setPadding(new Insets(18));
        dlg.setScene(new Scene(box, 390, 300));
        dlg.showAndWait();
    }

    private VBox statCard(String label, Label value, String accentHex) {
        Region accentBar = new Region();
        accentBar.setPrefHeight(4);
        accentBar.setMinHeight(4);
        accentBar.setMaxHeight(4);
        accentBar.setMaxWidth(Double.MAX_VALUE);
        accentBar.setStyle("-fx-background-color:" + accentHex + ";-fx-background-radius:16 16 0 0;");

        Label l = new Label(label);
        l.setWrapText(true);
        l.setStyle("-fx-font-size:12.5px;-fx-text-fill:#718078;-fx-font-weight:bold;");
        value.setStyle("-fx-font-size:28px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        VBox body = new VBox(6, l, value);
        body.setPadding(new Insets(14, 16, 16, 16));
        body.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(accentBar, body);
        card.setMinWidth(0);
        card.setPrefHeight(104);
        card.setMinHeight(104);
        card.setMaxWidth(Double.MAX_VALUE);
        card.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:15;-fx-background-radius:15;");
        DropShadow normalShadow = new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.07));
        DropShadow hoverShadow = new DropShadow(18, 0, 6, Color.rgb(16, 84, 63, 0.14));
        card.setEffect(normalShadow);
        card.setOnMouseEntered(e -> {
            card.setEffect(hoverShadow);
            ScaleTransition st = new ScaleTransition(Duration.millis(120), card);
            st.setToX(1.02);
            st.setToY(1.02);
            st.play();
        });
        card.setOnMouseExited(e -> {
            card.setEffect(normalShadow);
            ScaleTransition st = new ScaleTransition(Duration.millis(120), card);
            st.setToX(1.0);
            st.setToY(1.0);
            st.play();
        });
        GridPane.setHgrow(card, Priority.ALWAYS);
        GridPane.setFillWidth(card, true);
        return card;
    }

    private Label buildCallStatusBadge(String rawStatus) {
        String st = (rawStatus == null || rawStatus.isBlank()) ? "UPCOMING" : rawStatus.trim().toUpperCase();
        Label badge = new Label(st);
        badge.setAlignment(Pos.CENTER);
        String style = switch (st) {
            case "COMPLETED", "ACTIVE" -> "-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;-fx-border-color:#16815F;";
            case "PENDING", "SCHEDULED", "UPCOMING", "REQUESTED", "RINGING USER" ->
                    "-fx-background-color:#FEF3C7;-fx-text-fill:#92400E;-fx-border-color:#FCD34D;";
            case "MISSED", "CANCELLED", "DECLINED" ->
                    "-fx-background-color:#DC2626;-fx-text-fill:#FFFFFF;-fx-border-color:#DC2626;";
            default -> "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-border-color:#C5E4D0;";
        };
        badge.setStyle(style + "-fx-border-radius:999;-fx-background-radius:999;"
                + "-fx-font-size:10.5px;-fx-font-weight:bold;-fx-padding:4 11;");
        return badge;
    }

    private String syncPillStyle(boolean isError) {
        return isError
                ? "-fx-background-color:#FEE2E2;-fx-text-fill:#991B1B;-fx-border-color:#FECACA;"
                        + "-fx-border-radius:999;-fx-background-radius:999;-fx-font-size:11.5px;"
                        + "-fx-font-weight:bold;-fx-padding:5 12;"
                : "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-border-color:#C5E4D0;"
                        + "-fx-border-radius:999;-fx-background-radius:999;-fx-font-size:11.5px;"
                        + "-fx-font-weight:bold;-fx-padding:5 12;";
    }

    private void attachHoverScale(Node node, double scale) {
        node.addEventHandler(MouseEvent.MOUSE_ENTERED, e -> {
            if (node.isDisabled()) return;
            ScaleTransition st = new ScaleTransition(Duration.millis(110), node);
            st.setToX(scale);
            st.setToY(scale);
            st.play();
        });
        node.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            ScaleTransition st = new ScaleTransition(Duration.millis(110), node);
            st.setToX(1.0);
            st.setToY(1.0);
            st.play();
        });
    }

    private VBox whiteCard(Node... children) {
        VBox box = new VBox(14, children);
        box.setPadding(new Insets(20));
        box.setMinWidth(0);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setStyle("-fx-background-color:#FFFFFF;-fx-background-radius:16;-fx-border-color:#D4E9DC;-fx-border-width:1.2;-fx-border-radius:16;");
        box.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));
        return box;
    }

    private Button greenBtn(String text) {
        Button b = new Button(text);
        b.setPrefHeight(38);
        b.setMinWidth(114);
        String normal = "-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-font-size:12.5px;-fx-padding:0 18;-fx-background-radius:10;-fx-cursor:hand;";
        String hover = "-fx-background-color:" + DARK_GREEN + ";-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-font-size:12.5px;-fx-padding:0 18;-fx-background-radius:10;-fx-cursor:hand;";
        b.setStyle(normal);
        b.setOnMouseEntered(e -> b.setStyle(hover));
        b.setOnMouseExited(e -> b.setStyle(normal));
        return b;
    }

    private Button miniBtn(String text, String hex) {
        Button b = new Button(text);
        b.setPrefHeight(30);
        b.setStyle("-fx-background-color:" + hex + ";-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-font-size:11px;-fx-padding:0 10;-fx-background-radius:8;-fx-cursor:hand;");
        attachHoverScale(b, 1.03);
        return b;
    }

    private <T> TableColumn<T, String> col(String title, double w, java.util.function.Function<T, String> fn) {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setPrefWidth(w);
        c.setCellValueFactory(d -> new SimpleStringProperty(fn.apply(d.getValue()) == null ? "" : fn.apply(d.getValue())));
        return c;
    }

    private void alert(Alert.AlertType type, String title, String msg) {
        Alert a = new Alert(type);
        a.setTitle(title);
        a.setHeaderText(title);
        a.setContentText(msg);
        a.showAndWait();
    }
}
