
package com.techyuva.view.Admin;

import com.techyuva.Services.ApprovalService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.model.RescueRequest;

import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.Optional;

public class ReportsPage extends VBox {

    private final String green = "#075747";
    private final String darkGreen = "#034638";
    private final String background = "#F4FAF8";

    private final ObservableList<RescueReport> reports =
            FXCollections.observableArrayList();

    private FilteredList<RescueReport> filteredReports;
    private TableView<RescueReport> table;

    private Label totalLabel;
    private Label pendingLabel;
    private Label progressLabel;
    private Label resolvedLabel;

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

        setSpacing(18);
        setPadding(new Insets(25));
        setStyle("-fx-background-color: " + background + ";");

        addSampleReports();

        Label title = new Label("Rescue Reports");
        title.setStyle(
            "-fx-font-size: 28px;" +
            "-fx-font-weight: bold;" +
            "-fx-text-fill: " + darkGreen + ";"
        );

        Label subtitle = new Label(
            "Manage animal rescue requests and track their progress."
        );
        subtitle.setStyle(
            "-fx-font-size: 13px; -fx-text-fill: #64748B;"
        );

        Button backButton = new Button("← Back to Admin Dashboard");
        backButton.setStyle(buttonStyle());
        backButton.setOnAction(e -> backAction.run());

        VBox heading = new VBox(8, title, subtitle, backButton);

        totalLabel = new Label("0");
        pendingLabel = new Label("0");
        progressLabel = new Label("0");
        resolvedLabel = new Label("0");

        HBox stats = new HBox(
            15,
            createStatCard("Total Reports", totalLabel),
            createStatCard("Pending", pendingLabel),
            createStatCard("In Progress", progressLabel),
            createStatCard("Resolved", resolvedLabel)
        );

        searchField = new TextField();
        searchField.setPromptText("Search ID, animal, or location...");
        searchField.setPrefWidth(280);

        statusFilter = new ComboBox<>();
        statusFilter.getItems().addAll(
            "All Status", "Pending", "In Progress", "Resolved"
        );
        statusFilter.setValue("All Status");

        Button refreshButton = new Button("Refresh");
        refreshButton.setStyle(buttonStyle());
        refreshButton.setOnAction(e -> {
            applyFilters();
            table.refresh();
            updateStats();
        });

        HBox filters = new HBox(
            12, searchField, statusFilter, refreshButton
        );
        filters.setAlignment(Pos.CENTER_LEFT);

        table = new TableView<>();
        table.setColumnResizePolicy(
            TableView.CONSTRAINED_RESIZE_POLICY
        );
        table.setPlaceholder(new Label("No rescue reports found."));

        TableColumn<RescueReport, String> idColumn =
                new TableColumn<>("Report ID");
        idColumn.setCellValueFactory(data ->
                data.getValue().idProperty());

        TableColumn<RescueReport, String> animalColumn =
                new TableColumn<>("Animal");
        animalColumn.setCellValueFactory(data ->
                data.getValue().animalProperty());

        TableColumn<RescueReport, String> typeColumn =
                new TableColumn<>("Animal Type");
        typeColumn.setCellValueFactory(data ->
                data.getValue().typeProperty());

        TableColumn<RescueReport, String> locationColumn =
                new TableColumn<>("Location");
        locationColumn.setCellValueFactory(data ->
                data.getValue().locationProperty());

        TableColumn<RescueReport, String> dateColumn =
                new TableColumn<>("Date");
        dateColumn.setCellValueFactory(data ->
                data.getValue().dateProperty());

        TableColumn<RescueReport, String> statusColumn =
                new TableColumn<>("Status");
        statusColumn.setCellValueFactory(data ->
                data.getValue().statusProperty());

        TableColumn<RescueReport, String> teamColumn =
                new TableColumn<>("Rescue Team");
        teamColumn.setCellValueFactory(data ->
                data.getValue().teamProperty());

        TableColumn<RescueReport, Void> actionsColumn =
                new TableColumn<>("Actions");

        actionsColumn.setCellFactory(column ->
            new TableCell<RescueReport, Void>() {

                private final Button viewButton = new Button("View");
                private final Button assignButton = new Button("Assign");
                private final Button updateButton = new Button("Update");
                private final Button deleteButton = new Button("Delete");

                {
                    viewButton.setStyle(buttonStyle());
                    assignButton.setStyle(buttonStyle());
                    updateButton.setStyle(buttonStyle());

                    deleteButton.setStyle(
                        "-fx-background-color: #FEE2E2;" +
                        "-fx-text-fill: #B91C1C;" +
                        "-fx-background-radius: 5;"
                    );

                    viewButton.setOnAction(e -> {
                        RescueReport report = getSelectedReport();
                        if (report != null) showDetails(report);
                    });

                    assignButton.setOnAction(e -> {
                        RescueReport report = getSelectedReport();
                        if (report != null) assignTeam(report);
                    });

                    updateButton.setOnAction(e -> {
                        RescueReport report = getSelectedReport();
                        if (report != null) updateStatus(report);
                    });

                    deleteButton.setOnAction(e -> {
                        RescueReport report = getSelectedReport();
                        if (report != null) deleteReport(report);
                    });
                }

                private RescueReport getSelectedReport() {
                    int index = getIndex();

                    if (index < 0 ||
                        index >= getTableView().getItems().size()) {
                        return null;
                    }

                    return getTableView().getItems().get(index);
                }

                @Override
                protected void updateItem(Void item, boolean empty) {
                    super.updateItem(item, empty);

                    if (empty || getSelectedReport() == null) {
                        setGraphic(null);
                    } else {
                        HBox buttons = new HBox(
                            5, viewButton, assignButton,
                            updateButton, deleteButton
                        );
                        buttons.setAlignment(Pos.CENTER);
                        setGraphic(buttons);
                    }
                }
            }
        );

        table.getColumns().addAll(
            idColumn, animalColumn, typeColumn, locationColumn,
            dateColumn, statusColumn, teamColumn, actionsColumn
        );

        filteredReports = new FilteredList<>(
            reports, report -> true
        );
        table.setItems(filteredReports);

        searchField.textProperty().addListener(
            (obs, oldValue, newValue) -> applyFilters()
        );

        statusFilter.valueProperty().addListener(
            (obs, oldValue, newValue) -> applyFilters()
        );

        VBox tableCard = new VBox(12, filters, table);
        tableCard.setPadding(new Insets(18));
        tableCard.setStyle(
            "-fx-background-color: white;" +
            "-fx-background-radius: 12;" +
            "-fx-border-color: #E2E8F0;" +
            "-fx-border-radius: 12;"
        );

        VBox.setVgrow(table, Priority.ALWAYS);
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        VBox rescueReportsTabContent = new VBox(16, stats, tableCard);
        rescueReportsTabContent.setPadding(new Insets(16, 0, 0, 0));
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        Tab reportsTab = new Tab("Rescue Reports", rescueReportsTabContent);
        reportsTab.setClosable(false);

        VBox requestsTabContent = buildRescueRequestsTab();
        Tab requestsTab = new Tab("Rescue Registration Requests", requestsTabContent);
        requestsTab.setClosable(false);

        TabPane tabs = new TabPane(reportsTab, requestsTab);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.setStyle("-fx-background-color: transparent;");
        tabs.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (newTab == requestsTab) {
                loadPendingRescueRequests();
            }
        });

        getChildren().addAll(heading, tabs);
        VBox.setVgrow(tabs, Priority.ALWAYS);

        updateStats();
        loadPendingRescueRequests();
    }

    private VBox buildRescueRequestsTab() {
        Label sectionTitle = new Label("Rescue Registration Requests");
        sectionTitle.setStyle(
            "-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: " + green + ";"
        );

        Label sectionSubtitle = new Label(
            "Approve or reject new rescue team registrations from rescue_requests (kept separate from animal rescue reports)."
        );
        sectionSubtitle.setStyle("-fx-font-size: 13px; -fx-text-fill: #64748B;");
        sectionSubtitle.setWrapText(true);

        Button refreshBtn = new Button("Refresh Requests");
        refreshBtn.setStyle(buttonStyle());
        refreshBtn.setOnAction(e -> loadPendingRescueRequests());

        Button viewBtn = new Button("View Details");
        viewBtn.setStyle("-fx-background-color: #2876C7; -fx-text-fill: white; -fx-background-radius: 5; -fx-padding: 7 10;");
        viewBtn.setOnAction(e -> {
            RescueRequest selected = rescueRequestsTable.getSelectionModel().getSelectedItem();
            if (selected == null) {
                showInfoAlert("No Selection", "Please select a rescue registration request first.");
                return;
            }
            showRescueRequestDetails(selected);
        });

        Button approveBtn = new Button("Approve");
        approveBtn.setStyle("-fx-background-color: #16804A; -fx-text-fill: white; -fx-background-radius: 5; -fx-padding: 7 10;");
        approveBtn.setOnAction(e -> {
            RescueRequest selected = rescueRequestsTable.getSelectionModel().getSelectedItem();
            if (selected == null) {
                showInfoAlert("No Selection", "Please select a rescue registration request to approve.");
                return;
            }
            confirmAndApproveRescue(selected);
        });

        Button rejectBtn = new Button("Reject");
        rejectBtn.setStyle("-fx-background-color: #B93838; -fx-text-fill: white; -fx-background-radius: 5; -fx-padding: 7 10;");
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

        pendingRescueStatusLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #64748B;");
        pendingRescueStatusLabel.setWrapText(true);

        HBox statsRow = new HBox(15, createStatCard("Pending Rescue Requests", pendingRescueCountLabel));

        configureRescueRequestsTable();
        rescueRequestsTable.setItems(pendingRescueRequests);
        rescueRequestsTable.setPrefHeight(390);
        rescueRequestsTable.setMinHeight(260);
        rescueRequestsTable.setPlaceholder(new Label("No pending rescue registration requests."));

        VBox card = new VBox(
            12, sectionTitle, sectionSubtitle, toolbar, pendingRescueStatusLabel, rescueRequestsTable
        );
        card.setPadding(new Insets(18));
        card.setStyle(
            "-fx-background-color: white;" +
            "-fx-background-radius: 12;" +
            "-fx-border-color: #E2E8F0;" +
            "-fx-border-radius: 12;"
        );
        VBox.setVgrow(rescueRequestsTable, Priority.ALWAYS);

        VBox wrapper = new VBox(16, statsRow, card);
        wrapper.setPadding(new Insets(16, 0, 0, 0));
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

        TableColumn<RescueRequest, String> statusCol = makeRescueReqCol("Approval Status", RescueRequest::getApprovalStatus, 115);
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(status);
                    setStyle("-fx-text-fill: #B7791F; -fx-font-weight: bold;");
                }
            }
        });

        TableColumn<RescueRequest, Void> actionsCol = new TableColumn<>("Actions");
        actionsCol.setMinWidth(235);
        actionsCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = new Button("View Details");
            private final Button approveBtn = new Button("Approve");
            private final Button rejectBtn = new Button("Reject");
            private final HBox box = new HBox(6, viewBtn, approveBtn, rejectBtn);

            {
                viewBtn.setStyle("-fx-background-color: #2876C7; -fx-text-fill: white; -fx-background-radius: 5; -fx-padding: 5 8;");
                approveBtn.setStyle("-fx-background-color: #16804A; -fx-text-fill: white; -fx-background-radius: 5; -fx-padding: 5 8;");
                rejectBtn.setStyle("-fx-background-color: #B93838; -fx-text-fill: white; -fx-background-radius: 5; -fx-padding: 5 8;");
                box.setAlignment(Pos.CENTER);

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

    private VBox createStatCard(String heading, Label valueLabel) {
        Label cardTitle = new Label(heading);
        cardTitle.setStyle(
            "-fx-text-fill: #64748B; -fx-font-size: 13px;"
        );

        valueLabel.setStyle(
            "-fx-font-size: 25px;" +
            "-fx-font-weight: bold;" +
            "-fx-text-fill: " + green + ";"
        );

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

    private void addSampleReports() {
        reports.addAll(
            new RescueReport(
                "RR101", "Bruno", "Dog",
                "Kurduwadi Main Road", "23-Oct-2026",
                "Pending", "Not Assigned",
                "An injured dog was reported near the main road."
            ),
            new RescueReport(
                "RR102", "Kitty", "Cat",
                "Madha Bus Stand", "22-Oct-2026",
                "In Progress", "Team Alpha",
                "A cat was found trapped and needs assistance."
            ),
            new RescueReport(
                "RR103", "Rocky", "Dog",
                "Solapur Road", "21-Oct-2026",
                "Resolved", "Team Beta",
                "The injured dog was rescued and taken for treatment."
            ),
            new RescueReport(
                "RR104", "Unknown", "Cow",
                "Near Village Market", "20-Oct-2026",
                "Pending", "Not Assigned",
                "An injured cow was reported by a local resident."
            ),
            new RescueReport(
                "RR105", "Milo", "Cat",
                "Kurduwadi Station Road", "19-Oct-2026",
                "In Progress", "Team Alpha",
                "A stray cat needs rescue and medical attention."
            )
        );
    }

    private void applyFilters() {
        String search = searchField.getText() == null
                ? ""
                : searchField.getText().toLowerCase().trim();

        String selectedStatus = statusFilter.getValue();

        filteredReports.setPredicate(report -> {
            boolean matchesSearch =
                report.getId().toLowerCase().contains(search)
                || report.getAnimal().toLowerCase().contains(search)
                || report.getLocation().toLowerCase().contains(search);

            boolean matchesStatus =
                selectedStatus == null
                || selectedStatus.equals("All Status")
                || report.getStatus().equals(selectedStatus);

            return matchesSearch && matchesStatus;
        });
    }

    private void updateStats() {
        totalLabel.setText(String.valueOf(reports.size()));

        long pending = reports.stream()
            .filter(r -> r.getStatus().equals("Pending"))
            .count();

        long inProgress = reports.stream()
            .filter(r -> r.getStatus().equals("In Progress"))
            .count();

        long resolved = reports.stream()
            .filter(r -> r.getStatus().equals("Resolved"))
            .count();

        pendingLabel.setText(String.valueOf(pending));
        progressLabel.setText(String.valueOf(inProgress));
        resolvedLabel.setText(String.valueOf(resolved));
    }

    private void showDetails(RescueReport report) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Rescue Report Details");
        alert.setHeaderText("Report " + report.getId());

        alert.setContentText(
            "Animal: " + report.getAnimal()
            + "\nAnimal Type: " + report.getType()
            + "\nLocation: " + report.getLocation()
            + "\nDate: " + report.getDate()
            + "\nStatus: " + report.getStatus()
            + "\nRescue Team: " + report.getTeam()
            + "\n\nDescription:\n" + report.getDescription()
        );

        alert.showAndWait();
    }

    private void assignTeam(RescueReport report) {
        ChoiceDialog<String> dialog = new ChoiceDialog<>(
            report.getTeam(),
            "Not Assigned", "Team Alpha", "Team Beta", "Team Gamma"
        );

        dialog.setTitle("Assign Rescue Team");
        dialog.setHeaderText("Assign team to " + report.getId());
        dialog.setContentText("Select rescue team:");

        Optional<String> result = dialog.showAndWait();

        result.ifPresent(team -> {
            report.setTeam(team);

            if (team.equals("Not Assigned")) {
                report.setStatus("Pending");
            } else {
                report.setStatus("In Progress");
            }

            table.refresh();
            applyFilters();
            updateStats();
        });
    }

    private void updateStatus(RescueReport report) {
        ChoiceDialog<String> dialog = new ChoiceDialog<>(
            report.getStatus(),
            "Pending", "In Progress", "Resolved"
        );

        dialog.setTitle("Update Rescue Status");
        dialog.setHeaderText("Update status for " + report.getId());
        dialog.setContentText("Select status:");

        Optional<String> result = dialog.showAndWait();

        result.ifPresent(status -> {
            report.setStatus(status);
            table.refresh();
            applyFilters();
            updateStats();
        });
    }

    private void deleteReport(RescueReport report) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Delete Rescue Report");
        confirm.setHeaderText("Delete report " + report.getId() + "?");
        confirm.setContentText("This action cannot be undone.");

        Optional<ButtonType> result = confirm.showAndWait();

        if (result.isPresent() && result.get() == ButtonType.OK) {
            reports.remove(report);
            updateStats();
        }
    }

    public static class RescueReport {
        private final StringProperty id;
        private final StringProperty animal;
        private final StringProperty type;
        private final StringProperty location;
        private final StringProperty date;
        private final StringProperty status;
        private final StringProperty team;
        private final String description;

        public RescueReport(
            String id, String animal, String type,
            String location, String date, String status,
            String team, String description) {

            this.id = new SimpleStringProperty(id);
            this.animal = new SimpleStringProperty(animal);
            this.type = new SimpleStringProperty(type);
            this.location = new SimpleStringProperty(location);
            this.date = new SimpleStringProperty(date);
            this.status = new SimpleStringProperty(status);
            this.team = new SimpleStringProperty(team);
            this.description = description;
        }

        public String getId() { return id.get(); }
        public String getAnimal() { return animal.get(); }
        public String getType() { return type.get(); }
        public String getLocation() { return location.get(); }
        public String getDate() { return date.get(); }
        public String getStatus() { return status.get(); }
        public String getTeam() { return team.get(); }
        public String getDescription() { return description; }

        public void setStatus(String value) { status.set(value); }
        public void setTeam(String value) { team.set(value); }

        public StringProperty idProperty() { return id; }
        public StringProperty animalProperty() { return animal; }
        public StringProperty typeProperty() { return type; }
        public StringProperty locationProperty() { return location; }
        public StringProperty dateProperty() { return date; }
        public StringProperty statusProperty() { return status; }
        public StringProperty teamProperty() { return team; }
    }
}
