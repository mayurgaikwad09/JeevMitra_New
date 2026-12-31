package com.techyuva.view.Admin;

import com.techyuva.Services.ApprovalService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.controller.rescuecontroller.RescueReportController;
import com.techyuva.model.RescueRequest;
import com.techyuva.model.rescuemodel.RescueReport;

import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.util.Duration;

import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public class ReportsPage extends VBox {

    private final String green = "#145A43";
    private final String darkGreen = "#034638";
    private final String background = "#F4FAF8";

    // Live Animal Rescue Reports (shared Firestore rescue_reports collection)
    private final RescueReportController rescueReportController = new RescueReportController();
    private final ObservableList<RescueReport> reports = FXCollections.observableArrayList();
    private FilteredList<RescueReport> filteredReports;
    private TableView<RescueReport> table;

    private Label totalLabel;
    private Label pendingLabel;
    private Label dispatchedLabel;
    private Label rescuedLabel;
    private Label reportsStatusLabel;
    private Label newReportBanner;
    private final Set<String> knownReportIds = new HashSet<>();
    private boolean initialLoadComplete = false;

    private TextField searchField;
    private ComboBox<String> statusFilter;

    // Separate module for Rescue Registration Requests (Firestore rescue_requests)
    private final ApprovalService approvalService = new ApprovalService();
    private final ObservableList<RescueRequest> pendingRescueRequests =
            FXCollections.observableArrayList();
    private final TableView<RescueRequest> rescueRequestsTable = new TableView<>();
    private final Label pendingRescueCountLabel = new Label("0");
    private final Label pendingRescueStatusLabel = new Label("");

    public ReportsPage(Runnable backAction) {

        setSpacing(16);
        setPadding(new Insets(22, 26, 26, 26));
        setFillWidth(true);
        setStyle("-fx-background-color: " + AdminUiStyle.LIGHT_BG + ";");

        Label title = new Label("Rescue Reports");
        title.setStyle(
            "-fx-font-size: 27px;" +
            "-fx-font-weight: bold;" +
            "-fx-text-fill: " + AdminUiStyle.DEEP_TEAL + ";"
        );

        Label subtitle = new Label(
            "Manage submitted animal rescue reports (live Firestore sync) and rescue team registrations."
        );
        subtitle.setStyle("-fx-font-size: 13px; -fx-text-fill: " + AdminUiStyle.MUTED_TEXT + ";");

        // Back button removed per redesign requirements (sidebar navigation unchanged)
        VBox headerCard = new VBox(4, title, subtitle);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        AdminUiStyle.styleWhiteCard(headerCard);

        totalLabel = new Label("0");
        pendingLabel = new Label("0");
        dispatchedLabel = new Label("0");
        rescuedLabel = new Label("0");

        GridPane stats = new GridPane();
        stats.setHgap(14);
        stats.setMaxWidth(Double.MAX_VALUE);
        for (int i = 0; i < 4; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(25);
            cc.setHgrow(Priority.ALWAYS);
            stats.getColumnConstraints().add(cc);
        }
        VBox cTot = AdminUiStyle.statCard("Total Reports", totalLabel, AdminUiStyle.PRIMARY_TEAL, null);
        VBox cPend = AdminUiStyle.statCard("Pending", pendingLabel, AdminUiStyle.WARNING_AMBER, null);
        VBox cDisp = AdminUiStyle.statCard("Dispatched", dispatchedLabel, AdminUiStyle.ACCENT_BLUE, null);
        VBox cResc = AdminUiStyle.statCard("Rescued", rescuedLabel, AdminUiStyle.SUCCESS_GREEN, null);
        stats.add(cTot, 0, 0);
        stats.add(cPend, 1, 0);
        stats.add(cDisp, 2, 0);
        stats.add(cResc, 3, 0);
        GridPane.setHgrow(cTot, Priority.ALWAYS);
        GridPane.setHgrow(cPend, Priority.ALWAYS);
        GridPane.setHgrow(cDisp, Priority.ALWAYS);
        GridPane.setHgrow(cResc, Priority.ALWAYS);

        searchField = new TextField();
        searchField.setPromptText("Search Report ID, user, injury type, or location...");
        AdminUiStyle.styleInput(searchField);

        statusFilter = new ComboBox<>();
        statusFilter.getItems().addAll(
            "All Status",
            "Pending",
            "Approved",
            "Accepted",
            "Dispatched",
            "In Progress",
            "Rescued",
            "Completed",
            "Rejected"
        );
        statusFilter.setValue("All Status");
        statusFilter.setPrefWidth(145);
        AdminUiStyle.styleInput(statusFilter);

        Button refreshButton = new Button("↻ Refresh Reports");
        AdminUiStyle.stylePrimaryButton(refreshButton, AdminUiStyle.PRIMARY_TEAL, AdminUiStyle.DEEP_TEAL);
        refreshButton.setOnAction(e -> loadRescueReports());

        HBox filters = new HBox(10, searchField, statusFilter, refreshButton);
        filters.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(searchField, Priority.ALWAYS);

        VBox filterCard = new VBox(filters);
        filterCard.setPadding(new Insets(14, 18, 14, 18));
        AdminUiStyle.styleWhiteCard(filterCard);

        reportsStatusLabel = new Label("Loading rescue reports...");
        reportsStatusLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: " + AdminUiStyle.MUTED_TEXT + ";");
        reportsStatusLabel.setWrapText(true);

        newReportBanner = new Label("");
        newReportBanner.setStyle(
            "-fx-background-color: #FEF3C7; -fx-text-fill: #92400E; -fx-font-weight: bold;" +
            "-fx-font-size: 12.5px; -fx-padding: 8 12; -fx-background-radius: 8;"
        );
        newReportBanner.setVisible(false);
        newReportBanner.setManaged(false);
        newReportBanner.setMaxWidth(Double.MAX_VALUE);

        table = new TableView<>();
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.setMinWidth(0);
        table.setMaxWidth(Double.MAX_VALUE);
        table.setPlaceholder(new Label("No rescue reports available."));
        table.setPrefHeight(410);
        configureRescueReportsTable();
        AdminUiStyle.installTableDesign(table, 64);

        filteredReports = new FilteredList<>(reports, report -> true);
        table.setItems(filteredReports);

        searchField.textProperty().addListener((obs, oldValue, newValue) -> applyFilters());
        statusFilter.valueProperty().addListener((obs, oldValue, newValue) -> applyFilters());

        Label tableTitle = new Label("Submitted Rescue Reports");
        tableTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");
        HBox tableHdr = new HBox(12, tableTitle, new Region(), reportsStatusLabel);
        HBox.setHgrow(tableHdr.getChildren().get(1), Priority.ALWAYS);
        tableHdr.setAlignment(Pos.CENTER_LEFT);

        VBox tableCard = new VBox(12, tableHdr, newReportBanner, table);
        tableCard.setMinWidth(0);
        tableCard.setMaxWidth(Double.MAX_VALUE);
        tableCard.setPadding(new Insets(18, 20, 18, 20));
        AdminUiStyle.styleWhiteCard(tableCard);

        VBox.setVgrow(table, Priority.ALWAYS);
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        VBox rescueReportsTabContent = new VBox(16, stats, filterCard, tableCard);
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        VBox requestsTabContent = buildRescueRequestsTab();

        // Modern pill-style segmented toggle tabs replacing default TabPane
        Button reportsTabBtn = new Button("Animal Rescue Reports");
        Button requestsTabBtn = new Button("Rescue Registration Requests");
        reportsTabBtn.setFocusTraversable(false);
        requestsTabBtn.setFocusTraversable(false);
        AdminUiStyle.attachHoverScale(reportsTabBtn, 1.025);
        AdminUiStyle.attachHoverScale(requestsTabBtn, 1.025);

        HBox tabStrip = new HBox(8, reportsTabBtn, requestsTabBtn);
        AdminUiStyle.styleTabStrip(tabStrip);

        StackPane tabContentHost = new StackPane(rescueReportsTabContent);
        tabContentHost.setAlignment(Pos.TOP_LEFT);
        tabContentHost.setMaxWidth(Double.MAX_VALUE);

        final int[] activeTab = {0};
        Runnable applyTabStyles = () -> {
            AdminUiStyle.styleTabButton(reportsTabBtn, activeTab[0] == 0, false);
            AdminUiStyle.styleTabButton(requestsTabBtn, activeTab[0] == 1, false);
        };
        applyTabStyles.run();

        java.util.function.IntConsumer switchTab = idx -> {
            if (activeTab[0] == idx) return;
            activeTab[0] = idx;
            applyTabStyles.run();
            Node next = idx == 0 ? rescueReportsTabContent : requestsTabContent;
            next.setOpacity(0.0);
            tabContentHost.getChildren().setAll(next);
            FadeTransition ft = new FadeTransition(Duration.millis(200), next);
            ft.setFromValue(0.0);
            ft.setToValue(1.0);
            ft.play();
            if (idx == 1) {
                loadPendingRescueRequests();
            } else {
                loadRescueReports();
            }
        };
        reportsTabBtn.setOnAction(e -> switchTab.accept(0));
        requestsTabBtn.setOnAction(e -> switchTab.accept(1));

        getChildren().addAll(headerCard, tabStrip, tabContentHost);
        VBox.setVgrow(tabContentHost, Priority.ALWAYS);

        sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null) {
                stopAutoRefresh();
            }
        });

        loadRescueReports();
        loadPendingRescueRequests();
        rescueReportController.startAutoRefresh(45, this::loadRescueReports);
    }

    public void stopAutoRefresh() {
        rescueReportController.stopAutoRefresh();
    }

    private void configureRescueReportsTable() {
        table.getColumns().clear();

        TableColumn<RescueReport, String> idColumn = new TableColumn<>("Report ID");
        idColumn.setCellValueFactory(d -> new SimpleStringProperty(safeText(d.getValue().getReportId())));
        idColumn.setMinWidth(112);

        TableColumn<RescueReport, String> userColumn = new TableColumn<>("User");
        userColumn.setCellValueFactory(d -> new SimpleStringProperty(
                safeText(d.getValue().getUserName()) + "\n" + safeText(d.getValue().getUserId())));
        userColumn.setMinWidth(120);

        TableColumn<RescueReport, String> photoColumn = new TableColumn<>("Photo");
        photoColumn.setPrefWidth(84);
        photoColumn.setMinWidth(80);
        photoColumn.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getPhotoPath() == null ? "" : d.getValue().getPhotoPath()));
        photoColumn.setCellFactory(col -> new TableCell<>() {
            private final ImageView iv = new ImageView();
            private final StackPane frame = AdminUiStyle.roundedThumbnail(iv, 62, 46, 12);
            @Override
            protected void updateItem(String url, boolean empty) {
                super.updateItem(url, empty);
                if (empty || url == null || url.isBlank()) {
                    setGraphic(null);
                    setText(null);
                } else {
                    iv.setImage(new Image(url, 62, 46, true, true, true));
                    setGraphic(frame);
                    setText(null);
                    setAlignment(Pos.CENTER);
                }
            }
        });

        TableColumn<RescueReport, String> injuryColumn = new TableColumn<>("Injury Type");
        injuryColumn.setCellValueFactory(d -> new SimpleStringProperty(safeText(d.getValue().getInjuryType())));
        injuryColumn.setMinWidth(120);

        TableColumn<RescueReport, String> locationColumn = new TableColumn<>("Location / Coords");
        locationColumn.setCellValueFactory(d -> {
            RescueReport r = d.getValue();
            String text = safeText(r.getLocation());
            if (r.hasCoordinates()) {
                text += String.format("\n(%.4f, %.4f)", r.getLatitude(), r.getLongitude());
            }
            return new SimpleStringProperty(text);
        });
        locationColumn.setMinWidth(135);

        TableColumn<RescueReport, String> descColumn = new TableColumn<>("Description");
        descColumn.setCellValueFactory(d -> new SimpleStringProperty(safeText(d.getValue().getDescription())));
        descColumn.setMinWidth(155);

        TableColumn<RescueReport, String> dateColumn = new TableColumn<>("Submitted");
        dateColumn.setCellValueFactory(d -> new SimpleStringProperty(formatDateTime(d.getValue().getCreatedAt())));
        dateColumn.setMinWidth(118);

        TableColumn<RescueReport, String> statusColumn = new TableColumn<>("Status");
        statusColumn.setCellValueFactory(d -> new SimpleStringProperty(safeText(d.getValue().getStatus())));
        statusColumn.setPrefWidth(116);
        statusColumn.setMinWidth(108);
        statusColumn.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setGraphic(createStatusBadge(status));
                    setText(null);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<RescueReport, Void> actionsColumn = new TableColumn<>("Manage Status");
        actionsColumn.setPrefWidth(480);
        actionsColumn.setMinWidth(465);
        actionsColumn.setCellFactory(column -> new TableCell<>() {
            private final Button viewButton = new Button("View");
            private final Button acceptBtn = new Button("Approve");
            private final Button rejectBtn = new Button("Reject");
            private final Button assignBtn = new Button("Assign");
            private final ComboBox<String> statusPicker = new ComboBox<>();
            private final Button saveBtn = new Button("Update");
            private final HBox box = new HBox(5, viewButton, acceptBtn, rejectBtn, assignBtn, statusPicker, saveBtn);

            {
                AdminUiStyle.styleRowButton(viewButton, AdminUiStyle.ACCENT_BLUE);
                AdminUiStyle.styleRowButton(acceptBtn, AdminUiStyle.SUCCESS_GREEN);
                AdminUiStyle.styleRowButton(rejectBtn, AdminUiStyle.ERROR_CORAL);
                AdminUiStyle.styleRowButton(assignBtn, "#6366F1");
                AdminUiStyle.styleRowButton(saveBtn, AdminUiStyle.PRIMARY_TEAL);
                statusPicker.getItems().addAll("Pending", "Approved", "Accepted", "Dispatched", "In Progress", "Rescued", "Completed", "Rejected");
                statusPicker.setPrefWidth(112);
                statusPicker.setMinWidth(112);
                statusPicker.setPrefHeight(28);
                statusPicker.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:" + AdminUiStyle.BORDER
                        + ";-fx-border-radius:7;-fx-background-radius:7;-fx-font-size:11px;");
                box.setAlignment(Pos.CENTER_LEFT);

                viewButton.setOnAction(e -> {
                    RescueReport r = getSelectedReport();
                    if (r != null) showDetails(r);
                });
                acceptBtn.setOnAction(e -> {
                    RescueReport r = getSelectedReport();
                    if (r != null) updateAdminStatus(r, RescueReport.STATUS_APPROVED);
                });
                rejectBtn.setOnAction(e -> {
                    RescueReport r = getSelectedReport();
                    if (r != null) updateAdminStatus(r, RescueReport.STATUS_REJECTED);
                });
                assignBtn.setOnAction(e -> {
                    RescueReport r = getSelectedReport();
                    if (r != null) openAssignTeamDialog(r);
                });
                saveBtn.setOnAction(e -> {
                    RescueReport r = getSelectedReport();
                    String chosen = statusPicker.getValue();
                    if (r != null && chosen != null) {
                        updateAdminStatus(r, mapDisplayToStatusCode(chosen));
                    }
                });
            }

            private RescueReport getSelectedReport() {
                int index = getIndex();
                if (index < 0 || index >= getTableView().getItems().size()) return null;
                return getTableView().getItems().get(index);
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                RescueReport r = empty ? null : getSelectedReport();
                if (r == null) {
                    setGraphic(null);
                } else {
                    String currentDisplay = RescueReport.displayStatus(r.getStatus());
                    statusPicker.setValue(statusPicker.getItems().contains(currentDisplay) ? currentDisplay : "Pending");
                    acceptBtn.setDisable(RescueReport.STATUS_APPROVED.equals(r.getStatus())
                            || RescueReport.STATUS_RESCUED.equals(r.getStatus())
                            || RescueReport.STATUS_COMPLETED.equals(r.getStatus()));
                    rejectBtn.setDisable(RescueReport.STATUS_REJECTED.equals(r.getStatus())
                            || RescueReport.STATUS_COMPLETED.equals(r.getStatus()));
                    setGraphic(box);
                }
            }
        });

        table.getColumns().addAll(
            idColumn, userColumn, photoColumn, injuryColumn,
            locationColumn, descColumn, dateColumn, statusColumn, actionsColumn
        );
    }

    private void loadRescueReports() {
        String adminToken = SessionManager.getInstance().getIdToken();
        if (adminToken == null || adminToken.isBlank()) {
            Platform.runLater(() -> {
                reportsStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #B93838;");
                reportsStatusLabel.setText("Admin authentication token is missing. Please sign in again.");
            });
            return;
        }
        rescueReportController.loadAllReports()
                .whenComplete((list, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        reportsStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #B93838;");
                        reportsStatusLabel.setText(FirebaseAuthService.extractUserMessage(error));
                        return;
                    }

                    int newCount = 0;
                    String latestNewId = null;
                    for (RescueReport r : list) {
                        if (r.getReportId() != null && knownReportIds.add(r.getReportId()) && initialLoadComplete) {
                            newCount++;
                            if (latestNewId == null) latestNewId = r.getReportId();
                        }
                    }
                    initialLoadComplete = true;
                    if (newCount > 0) {
                        newReportBanner.setText("🔔 New rescue report received (" + newCount + "): " + latestNewId);
                        newReportBanner.setVisible(true);
                        newReportBanner.setManaged(true);
                    }

                    reports.setAll(list);
                    applyFilters();
                    updateStats();
                    table.refresh();
                    reportsStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #16804A;");
                    reportsStatusLabel.setText("Loaded " + list.size() + " animal rescue report(s) — auto-syncing every 6s.");
                }));
    }

    private void updateAdminStatus(RescueReport report, String newStatusCode) {
        reportsStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: " + green + ";");
        reportsStatusLabel.setText("Updating " + report.getReportId() + " to " + RescueReport.displayStatus(newStatusCode) + "...");

        rescueReportController.updateStatusByAdmin(report, newStatusCode)
                .whenComplete((updated, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        showErrorAlert("Status Update Failed", FirebaseAuthService.extractUserMessage(error));
                        reportsStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #B93838;");
                        reportsStatusLabel.setText("Status update failed: " + FirebaseAuthService.extractUserMessage(error));
                        return;
                    }
                    showInfoAlert("Rescue Status Updated",
                            "Rescue status updated successfully.\nReport " + report.getReportId()
                                    + " is now " + RescueReport.displayStatus(newStatusCode) + ".");
                    loadRescueReports();
                }));
    }

    private void showDetails(RescueReport report) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Animal Rescue Report Details");
        alert.setHeaderText("Report " + safeText(report.getReportId()) + "  (" + RescueReport.displayStatus(report.getStatus()) + ")");

        VBox content = new VBox(12);
        content.setPadding(new Insets(10, 0, 0, 0));

        if (report.getPhotoPath() != null && !report.getPhotoPath().isBlank()) {
            ImageView fullImg = new ImageView(new Image(report.getPhotoPath(), 380, 260, true, true, true));
            fullImg.setFitWidth(380);
            fullImg.setFitHeight(260);
            fullImg.setPreserveRatio(true);
            content.getChildren().add(fullImg);
        }

        String coordsText = report.hasCoordinates()
                ? String.format("%.6f, %.6f", report.getLatitude(), report.getLongitude())
                : "Not provided (manual address)";

        Label details = new Label(
                "Report ID: " + safeText(report.getReportId())
                + "\nUser Name: " + safeText(report.getUserName())
                + "\nUser UID: " + safeText(report.getUserId())
                + "\nInjury Type: " + safeText(report.getInjuryType())
                + "\nLocation: " + safeText(report.getLocation())
                + "\nCoordinates: " + coordsText
                + "\nSubmitted: " + formatDateTime(report.getCreatedAt())
                + "\nLast Updated: " + formatDateTime(report.getUpdatedAt())
                + "\nStatus: " + RescueReport.displayStatus(report.getStatus())
                + "\n\nDescription:\n" + safeText(report.getDescription())
        );
        details.setWrapText(true);
        details.setMaxWidth(440);
        content.getChildren().add(details);

        alert.getDialogPane().setContent(content);
        alert.showAndWait();
    }

    private void applyFilters() {
        String search = searchField.getText() == null
                ? ""
                : searchField.getText().toLowerCase(Locale.ROOT).trim();
        String selectedStatus = statusFilter.getValue();

        filteredReports.setPredicate(report -> {
            boolean matchesSearch =
                    safeText(report.getReportId()).toLowerCase(Locale.ROOT).contains(search)
                    || safeText(report.getUserName()).toLowerCase(Locale.ROOT).contains(search)
                    || safeText(report.getUserId()).toLowerCase(Locale.ROOT).contains(search)
                    || safeText(report.getInjuryType()).toLowerCase(Locale.ROOT).contains(search)
                    || safeText(report.getLocation()).toLowerCase(Locale.ROOT).contains(search)
                    || safeText(report.getDescription()).toLowerCase(Locale.ROOT).contains(search);

            boolean matchesStatus =
                    selectedStatus == null
                    || "All Status".equals(selectedStatus)
                    || selectedStatus.equalsIgnoreCase(RescueReport.displayStatus(report.getStatus()));

            return matchesSearch && matchesStatus;
        });
    }

    private void updateStats() {
        totalLabel.setText(String.valueOf(reports.size()));
        long pending = reports.stream().filter(r -> RescueReport.STATUS_PENDING.equals(r.getStatus())).count();
        long dispatched = reports.stream().filter(r ->
                RescueReport.STATUS_DISPATCHED.equals(r.getStatus())
                || RescueReport.STATUS_IN_PROGRESS.equals(r.getStatus())
                || RescueReport.STATUS_ACCEPTED.equals(r.getStatus())).count();
        long rescued = reports.stream().filter(r -> RescueReport.STATUS_RESCUED.equals(r.getStatus())).count();
        pendingLabel.setText(String.valueOf(pending));
        dispatchedLabel.setText(String.valueOf(dispatched));
        rescuedLabel.setText(String.valueOf(rescued));
    }

    private void openAssignTeamDialog(RescueReport report) {
        reportsStatusLabel.setText("Loading approved rescue team members...");
        rescueReportController.loadApprovedRescueMembers().whenComplete((members, err) -> Platform.runLater(() -> {
            if (err != null) {
                showError("Load Failed", FirebaseAuthService.extractUserMessage(err));
                return;
            }
            if (members.isEmpty()) {
                showError("No Rescue Members", "No approved Rescue Team accounts found in Firestore.");
                return;
            }
            ChoiceDialog<com.techyuva.model.UserProfile> dlg = new ChoiceDialog<>(members.get(0), members);
            dlg.setTitle("Assign Rescue Team");
            dlg.setHeaderText("Assign " + report.getReportId() + " (" + safeText(report.getInjuryType()) + ")");
            dlg.setContentText("Select approved rescue member:");
            dlg.showAndWait().ifPresent(chosen ->
                    rescueReportController.assignByAdmin(report, chosen.getUid(), RescueReport.STATUS_DISPATCHED)
                            .whenComplete((updated, aErr) -> Platform.runLater(() -> {
                                if (aErr != null) {
                                    showError("Assignment Failed", FirebaseAuthService.extractUserMessage(aErr));
                                    return;
                                }
                                reportsStatusLabel.setText("Assigned " + updated.getReportId()
                                        + " to " + chosen.getDisplayName() + " (DISPATCHED).");
                                loadRescueReports();
                            })));
        }));
    }

    private void showError(String header, String msg) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("JeevMitra Admin - Rescue Reports");
        alert.setHeaderText(header);
        alert.setContentText(msg);
        alert.showAndWait();
    }

    private static String mapDisplayToStatusCode(String display) {
        if (display == null) return RescueReport.STATUS_PENDING;
        return switch (display.trim().toLowerCase(Locale.ROOT)) {
            case "approved" -> RescueReport.STATUS_APPROVED;
            case "accepted" -> RescueReport.STATUS_ACCEPTED;
            case "dispatched" -> RescueReport.STATUS_DISPATCHED;
            case "in progress", "in_progress" -> RescueReport.STATUS_IN_PROGRESS;
            case "rescued" -> RescueReport.STATUS_RESCUED;
            case "completed" -> RescueReport.STATUS_COMPLETED;
            case "rejected" -> RescueReport.STATUS_REJECTED;
            default -> RescueReport.STATUS_PENDING;
        };
    }

    private static Label createStatusBadge(String rawStatus) {
        String status = RescueReport.normalizeStatus(rawStatus);
        String label = RescueReport.displayStatus(status);
        String bg;
        String fg;
        switch (status) {
            case RescueReport.STATUS_DISPATCHED, RescueReport.STATUS_IN_PROGRESS -> {
                bg = "#DBEAFE";
                fg = "#1D4ED8";
            }
            case RescueReport.STATUS_RESCUED -> {
                bg = "#DCFCE7";
                fg = "#15803D";
            }
            case RescueReport.STATUS_ACCEPTED -> {
                bg = "#CCFBF1";
                fg = "#0F766E";
            }
            case RescueReport.STATUS_REJECTED -> {
                bg = "#FEE2E2";
                fg = "#B91C1C";
            }
            default -> {
                bg = "#FEF3C7";
                fg = "#B45309";
            }
        }
        Label badge = AdminUiStyle.pillBadge(label, bg, fg);
        return badge;
    }

    // =========================================================================
    // RESCUE TEAM REGISTRATION REQUESTS TAB (kept separate from animal reports)
    // =========================================================================

    private VBox buildRescueRequestsTab() {
        Label sectionTitle = new Label("Rescue Registration Requests");
        sectionTitle.setStyle(
            "-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: " + AdminUiStyle.DEEP_TEAL + ";"
        );

        Label sectionSubtitle = new Label(
            "Approve or reject new rescue team registrations from rescue_requests (kept separate from animal rescue reports)."
        );
        sectionSubtitle.setStyle("-fx-font-size: 12.5px; -fx-text-fill: " + AdminUiStyle.MUTED_TEXT + ";");
        sectionSubtitle.setWrapText(true);

        Button refreshBtn = new Button("↻ Refresh Requests");
        AdminUiStyle.stylePrimaryButton(refreshBtn, AdminUiStyle.PRIMARY_TEAL, AdminUiStyle.DEEP_TEAL);
        refreshBtn.setOnAction(e -> loadPendingRescueRequests());

        Button viewBtn = new Button("View Details");
        AdminUiStyle.stylePrimaryButton(viewBtn, AdminUiStyle.ACCENT_BLUE, "#1D4ED8");
        viewBtn.setOnAction(e -> {
            RescueRequest selected = rescueRequestsTable.getSelectionModel().getSelectedItem();
            if (selected == null) {
                showInfoAlert("No Selection", "Please select a rescue registration request first.");
                return;
            }
            showRescueRequestDetails(selected);
        });

        Button approveBtn = new Button("Approve");
        AdminUiStyle.stylePrimaryButton(approveBtn, AdminUiStyle.SUCCESS_GREEN, "#15803D");
        approveBtn.setOnAction(e -> {
            RescueRequest selected = rescueRequestsTable.getSelectionModel().getSelectedItem();
            if (selected == null) {
                showInfoAlert("No Selection", "Please select a rescue registration request to approve.");
                return;
            }
            confirmAndApproveRescue(selected);
        });

        Button rejectBtn = new Button("Reject");
        AdminUiStyle.stylePrimaryButton(rejectBtn, AdminUiStyle.ERROR_CORAL, "#C85A3F");
        rejectBtn.setOnAction(e -> {
            RescueRequest selected = rescueRequestsTable.getSelectionModel().getSelectedItem();
            if (selected == null) {
                showInfoAlert("No Selection", "Please select a rescue registration request to reject.");
                return;
            }
            confirmAndRejectRescue(selected);
        });

        HBox toolbar = new HBox(10, refreshBtn, viewBtn, approveBtn, rejectBtn);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        pendingRescueStatusLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: " + AdminUiStyle.MUTED_TEXT + ";");
        pendingRescueStatusLabel.setWrapText(true);

        GridPane statsGrid = new GridPane();
        statsGrid.setHgap(14);
        ColumnConstraints c0 = new ColumnConstraints();
        c0.setPercentWidth(33.3333);
        c0.setHgrow(Priority.ALWAYS);
        statsGrid.getColumnConstraints().add(c0);
        VBox pendingCard = AdminUiStyle.statCard("Pending Rescue Requests", pendingRescueCountLabel, AdminUiStyle.WARNING_AMBER, null);
        statsGrid.add(pendingCard, 0, 0);
        GridPane.setHgrow(pendingCard, Priority.ALWAYS);

        configureRescueRequestsTable();
        rescueRequestsTable.setItems(pendingRescueRequests);
        rescueRequestsTable.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        rescueRequestsTable.setPrefHeight(390);
        rescueRequestsTable.setMinHeight(260);
        rescueRequestsTable.setPlaceholder(new Label("No pending rescue registration requests."));
        AdminUiStyle.installTableDesign(rescueRequestsTable, 48);

        VBox card = new VBox(
            12, sectionTitle, sectionSubtitle, toolbar, pendingRescueStatusLabel, rescueRequestsTable
        );
        card.setPadding(new Insets(18, 20, 18, 20));
        AdminUiStyle.styleWhiteCard(card);
        VBox.setVgrow(rescueRequestsTable, Priority.ALWAYS);

        VBox wrapper = new VBox(16, statsGrid, card);
        VBox.setVgrow(card, Priority.ALWAYS);
        return wrapper;
    }

    private void configureRescueRequestsTable() {
        rescueRequestsTable.getColumns().clear();

        TableColumn<RescueRequest, String> nameCol = makeRescueReqCol("Rescue Member Name", RescueRequest::getFullName, 145);
        TableColumn<RescueRequest, String> emailCol = makeRescueReqCol("Email", RescueRequest::getEmail, 175);
        TableColumn<RescueRequest, String> mobileCol = makeRescueReqCol("Mobile Number", RescueRequest::getMobileNumber, 120);
        TableColumn<RescueRequest, String> orgCol = makeRescueReqCol("Organization Name", RescueRequest::getOrganizationName, 155);
        TableColumn<RescueRequest, String> addrCol = makeRescueReqCol("Organization Address", RescueRequest::getOrganizationAddress, 180);
        TableColumn<RescueRequest, String> expCol = makeRescueReqCol("Rescue Experience", RescueRequest::getRescueExperience, 125);
        TableColumn<RescueRequest, String> dateCol = makeRescueReqCol("Registration Date", r -> formatDate(r.getCreatedAt()), 125);

        TableColumn<RescueRequest, String> statusCol = makeRescueReqCol("Approval Status", RescueRequest::getApprovalStatus, 120);
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText(null);
                    setGraphic(AdminUiStyle.pillBadge(status, "#FEF3C7", "#92400E"));
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<RescueRequest, Void> actionsCol = new TableColumn<>("Actions");
        actionsCol.setPrefWidth(262);
        actionsCol.setMinWidth(248);
        actionsCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = new Button("View Details");
            private final Button approveBtn = new Button("Approve");
            private final Button rejectBtn = new Button("Reject");
            private final HBox box = new HBox(5, viewBtn, approveBtn, rejectBtn);

            {
                AdminUiStyle.styleRowButton(viewBtn, AdminUiStyle.ACCENT_BLUE);
                AdminUiStyle.styleRowButton(approveBtn, AdminUiStyle.SUCCESS_GREEN);
                AdminUiStyle.styleRowButton(rejectBtn, AdminUiStyle.ERROR_CORAL);
                box.setAlignment(Pos.CENTER_LEFT);

                viewBtn.setOnAction(e -> {
                    RescueRequest r = getRowItem();
                    if (r != null) showRescueRequestDetails(r);
                });
                approveBtn.setOnAction(e -> {
                    RescueRequest r = getRowItem();
                    if (r != null) confirmAndApproveRescue(r);
                });
                rejectBtn.setOnAction(e -> {
                    RescueRequest r = getRowItem();
                    if (r != null) confirmAndRejectRescue(r);
                });
            }

            private RescueRequest getRowItem() {
                int idx = getIndex();
                if (idx < 0 || idx >= getTableView().getItems().size()) return null;
                return getTableView().getItems().get(idx);
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty || getRowItem() == null ? null : box);
            }
        });

        rescueRequestsTable.getColumns().addAll(
            nameCol, emailCol, mobileCol, orgCol,
            addrCol, expCol, dateCol, statusCol, actionsCol
        );
    }

    private TableColumn<RescueRequest, String> makeRescueReqCol(
            String title, java.util.function.Function<RescueRequest, String> getter, double minWidth) {
        TableColumn<RescueRequest, String> col = new TableColumn<>(title);
        col.setCellValueFactory(d -> {
            String v = getter.apply(d.getValue());
            return new SimpleStringProperty(v != null ? v : "");
        });
        col.setMinWidth(minWidth);
        return col;
    }

    private void loadPendingRescueRequests() {
        String adminToken = SessionManager.getInstance().getIdToken();
        if (adminToken == null || adminToken.isBlank()) {
            pendingRescueStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #B93838;");
            pendingRescueStatusLabel.setText("Admin authentication token is missing. Please sign in again.");
            return;
        }
        pendingRescueStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #64748B;");
        pendingRescueStatusLabel.setText("Loading pending rescue registration requests...");

        approvalService.fetchPendingRescueRequests(adminToken)
                .whenComplete((list, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        String msg = FirebaseAuthService.extractUserMessage(error);
                        pendingRescueStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #B93838;");
                        pendingRescueStatusLabel.setText(msg);
                        return;
                    }
                    pendingRescueRequests.setAll(list);
                    pendingRescueCountLabel.setText(String.valueOf(list.size()));
                    pendingRescueStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #16804A;");
                    pendingRescueStatusLabel.setText("Loaded " + list.size() + " pending rescue registration request(s).");
                    rescueRequestsTable.refresh();
                }));
    }

    private void showRescueRequestDetails(RescueRequest req) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Rescue Registration Request Details");
        alert.setHeaderText(req.getOrganizationName());
        alert.setContentText(
            "UID: " + req.getUid()
            + "\nRescue Member Name: " + safeText(req.getFullName())
            + "\nEmail: " + safeText(req.getEmail())
            + "\nMobile Number: " + safeText(req.getMobileNumber())
            + "\nOrganization Name: " + safeText(req.getOrganizationName())
            + "\nOrganization Address: " + safeText(req.getOrganizationAddress())
            + "\nRescue Experience: " + safeText(req.getRescueExperience())
            + "\nRegistration Date: " + formatDate(req.getCreatedAt())
            + "\nApproval Status: " + safeText(req.getApprovalStatus())
        );
        alert.showAndWait();
    }

    private void confirmAndApproveRescue(RescueRequest req) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Confirm Rescue Approval");
        confirm.setHeaderText("Approve " + req.getOrganizationName() + " (" + req.getFullName() + ")?");
        confirm.setContentText(
            "This will mark the rescue request as approved and activate users/"
            + req.getUid() + " with role = rescue."
        );
        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) {
            return;
        }

        SessionManager session = SessionManager.getInstance();
        pendingRescueStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: " + green + ";");
        pendingRescueStatusLabel.setText("Approving " + req.getOrganizationName() + "...");

        approvalService.approveRescueRequest(req, session.getEmail(), session.getIdToken())
                .whenComplete((ignored, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        String msg = FirebaseAuthService.extractUserMessage(error);
                        showErrorAlert("Approval Failed", msg);
                        pendingRescueStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #B93838;");
                        pendingRescueStatusLabel.setText("Approval failed: " + msg);
                        return;
                    }
                    showInfoAlert("Rescue Approved", req.getOrganizationName() + " approved successfully.");
                    loadPendingRescueRequests();
                }));
    }

    private void confirmAndRejectRescue(RescueRequest req) {
        TextInputDialog reasonDialog = new TextInputDialog();
        reasonDialog.setTitle("Reject Rescue Request");
        reasonDialog.setHeaderText("Reject " + req.getOrganizationName() + "?");
        reasonDialog.setContentText("Rejection reason (required):");
        Optional<String> reasonOpt = reasonDialog.showAndWait();
        if (reasonOpt.isEmpty()) {
            return;
        }
        String reason = reasonOpt.get().trim();
        if (reason.isEmpty()) {
            showErrorAlert("Rejection Cancelled", "Please enter a rejection reason.");
            return;
        }

        pendingRescueStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #B93838;");
        pendingRescueStatusLabel.setText("Rejecting " + req.getOrganizationName() + "...");

        approvalService.rejectRescueRequest(req, reason, SessionManager.getInstance().getIdToken())
                .whenComplete((ignored, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        String msg = FirebaseAuthService.extractUserMessage(error);
                        showErrorAlert("Rejection Failed", msg);
                        pendingRescueStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #B93838;");
                        pendingRescueStatusLabel.setText("Rejection failed: " + msg);
                        return;
                    }
                    showInfoAlert("Rescue Rejected", "Rescue request for " + req.getOrganizationName() + " has been rejected.");
                    loadPendingRescueRequests();
                }));
    }

    private void showInfoAlert(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showErrorAlert(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private static String safeText(String s) {
        return s == null || s.isBlank() ? "-" : s;
    }

    private static String formatDate(String iso) {
        if (iso == null || iso.isBlank()) return "-";
        return iso.length() >= 10 ? iso.substring(0, 10) : iso;
    }

    private static String formatDateTime(String iso) {
        if (iso == null || iso.isBlank()) return "-";
        String cleaned = iso.replace('T', ' ');
        return cleaned.length() >= 16 ? cleaned.substring(0, 16) : cleaned;
    }

    private VBox createStatCard(String heading, Label valueLabel) {
        Label cardTitle = new Label(heading);
        cardTitle.setStyle("-fx-text-fill: #64748B; -fx-font-size: 13px;");
        valueLabel.setStyle("-fx-font-size: 25px; -fx-font-weight: bold; -fx-text-fill: " + green + ";");

        VBox card = new VBox(10, cardTitle, valueLabel);
        card.setPadding(new Insets(18));
        card.setMinWidth(130);
        card.setMaxWidth(Double.MAX_VALUE);
        card.setStyle(
            "-fx-background-color: white;" +
            "-fx-background-radius: 12;" +
            "-fx-border-color: #E2E8F0;" +
            "-fx-border-radius: 12;"
        );
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private String buttonStyle() {
        return "-fx-background-color: " + green + ";" +
               "-fx-text-fill: white;" +
               "-fx-background-radius: 5;" +
               "-fx-padding: 7 10;";
    }
}
