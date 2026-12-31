
package com.techyuva.view.Admin;

import com.techyuva.Services.ApprovalService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.model.DoctorRequest;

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
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.util.Duration;

import java.util.Locale;
import java.util.Optional;

public class VeterinariansPage extends VBox {

    private final String green = "#075747";
    private final String background = "#F4FAF8";

    private final ObservableList<Veterinarian> doctors =
            FXCollections.observableArrayList();

    private final FilteredList<Veterinarian> filteredDoctors =
            new FilteredList<>(doctors, d -> true);

    private final TableView<Veterinarian> table = new TableView<>();

    private final Label totalValue = new Label("0");
    private final Label availableValue = new Label("0");
    private final Label unavailableValue = new Label("0");

    private TextField searchField;
    private ComboBox<String> statusFilter;

    // Pending Doctor Approval Management (Firestore doctor_requests)
    private final ApprovalService approvalService = new ApprovalService();
    private final ObservableList<DoctorRequest> pendingRequests =
            FXCollections.observableArrayList();
    private final TableView<DoctorRequest> pendingTable = new TableView<>();
    private final Label pendingCountLabel = new Label("0");
    private final Label pendingStatusLabel = new Label("");

    public VeterinariansPage(Runnable backAction) {

        setSpacing(16);
        setPadding(new Insets(22, 26, 26, 26));
        setFillWidth(true);
        setStyle("-fx-background-color: " + AdminUiStyle.LIGHT_BG + ";");

        doctors.addAll(
            new Veterinarian("VT001", "Dr. Anjali Deshmukh",
                "anjali.vet@gmail.com", "9876501001",
                "Small Animals", "Pune", "Available"),

            new Veterinarian("VT002", "Dr. Rahul Kulkarni",
                "rahul.vet@gmail.com", "9876501002",
                "Surgery", "Kothrud", "Available"),

            new Veterinarian("VT003", "Dr. Neha Shah",
                "neha.vet@gmail.com", "9876501003",
                "Birds", "Baner", "Unavailable"),

            new Veterinarian("VT004", "Dr. Amit Patil",
                "amit.vet@gmail.com", "9876501004",
                "Emergency Care", "Wakad", "Available"),

            new Veterinarian("VT005", "Dr. Sneha Joshi",
                "sneha.vet@gmail.com", "9876501005",
                "Dermatology", "Pimpri", "Available")
        );

        // Back button removed per redesign requirements (sidebar navigation unchanged)
        Label heading = new Label("Veterinarians");
        heading.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");
        Label subtitle = new Label("Manage veterinary doctors in JeevMitra.");
        subtitle.setStyle("-fx-font-size:13px;-fx-text-fill:" + AdminUiStyle.MUTED_TEXT + ";");
        VBox headerCard = new VBox(4, heading, subtitle);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        AdminUiStyle.styleWhiteCard(headerCard);

        GridPane stats = new GridPane();
        stats.setHgap(14);
        stats.setMaxWidth(Double.MAX_VALUE);
        for (int i = 0; i < 3; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(33.3333);
            cc.setHgrow(Priority.ALWAYS);
            stats.getColumnConstraints().add(cc);
        }
        VBox cTot = AdminUiStyle.statCard("Total Veterinarians", totalValue, "#0F766E", null);
        VBox cAvail = AdminUiStyle.statCard("Available Doctors", availableValue, "#16A34A", null);
        VBox cUnavail = AdminUiStyle.statCard("Unavailable Doctors", unavailableValue, "#64748B", null);
        stats.add(cTot, 0, 0);
        stats.add(cAvail, 1, 0);
        stats.add(cUnavail, 2, 0);
        GridPane.setHgrow(cTot, Priority.ALWAYS);
        GridPane.setHgrow(cAvail, Priority.ALWAYS);
        GridPane.setHgrow(cUnavail, Priority.ALWAYS);

        searchField = new TextField();
        searchField.setPromptText("Search by name, ID, email, specialty or location...");
        AdminUiStyle.styleInput(searchField);

        statusFilter = new ComboBox<>();
        statusFilter.getItems().addAll("All Doctors", "Available", "Unavailable");
        statusFilter.setValue("All Doctors");
        statusFilter.setPrefWidth(140);
        AdminUiStyle.styleInput(statusFilter);

        Button addButton = new Button("+ Add Veterinarian");
        AdminUiStyle.stylePrimaryButton(addButton, AdminUiStyle.PRIMARY_TEAL, AdminUiStyle.DEEP_TEAL);
        addButton.setOnAction(e -> addDoctor());

        Button exportButton = new Button("Export CSV");
        AdminUiStyle.stylePrimaryButton(exportButton, AdminUiStyle.SLATE_BLUE, AdminUiStyle.DEEP_TEAL);
        exportButton.setOnAction(e -> exportDoctors());

        HBox tools = new HBox(10, searchField, statusFilter, addButton, exportButton);
        tools.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(searchField, Priority.ALWAYS);

        VBox toolsCard = new VBox(tools);
        toolsCard.setPadding(new Insets(14, 18, 14, 18));
        AdminUiStyle.styleWhiteCard(toolsCard);

        configureTable();
        table.setItems(filteredDoctors);
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.setMinWidth(0);
        table.setMaxWidth(Double.MAX_VALUE);
        table.setPrefHeight(420);
        table.setMinHeight(300);
        table.setPlaceholder(new Label("No doctors found."));
        AdminUiStyle.installTableDesign(table, 48);

        Label tableTitle = new Label("Registered Veterinarians");
        tableTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");
        Label tableSubtitle = new Label("View details, edit profiles and manage availability.");
        tableSubtitle.setStyle("-fx-font-size:12.5px;-fx-text-fill:" + AdminUiStyle.MUTED_TEXT + ";");

        VBox tableCard = new VBox(12, new VBox(2, tableTitle, tableSubtitle), table);
        tableCard.setPadding(new Insets(18, 20, 18, 20));
        tableCard.setMinWidth(0);
        tableCard.setMaxWidth(Double.MAX_VALUE);
        AdminUiStyle.styleWhiteCard(tableCard);

        searchField.textProperty().addListener((obs, oldValue, newValue) -> applyFilters());
        statusFilter.setOnAction(e -> applyFilters());
        updateStatistics();

        VBox registeredTabContent = new VBox(16, stats, toolsCard, tableCard);
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        VBox approvalsTabContent = buildDoctorApprovalsTab();

        // Modern segmented pill-style tab buttons with FadeTransition
        Button regTabBtn = new Button("Registered Veterinarians");
        Button appTabBtn = new Button("Pending Doctor Approvals");
        regTabBtn.setPrefHeight(38);
        appTabBtn.setPrefHeight(38);
        regTabBtn.setFocusTraversable(false);
        appTabBtn.setFocusTraversable(false);
        AdminUiStyle.attachHoverScale(regTabBtn, 1.025);
        AdminUiStyle.attachHoverScale(appTabBtn, 1.025);

        HBox tabStrip = new HBox(8, regTabBtn, appTabBtn);
        tabStrip.setAlignment(Pos.CENTER_LEFT);
        tabStrip.setPadding(new Insets(5));
        tabStrip.setMaxWidth(Region.USE_PREF_SIZE);
        tabStrip.setStyle("-fx-background-color:#E6F0F2;-fx-border-color:#CBDCE0;-fx-border-width:1.1;"
                + "-fx-border-radius:12;-fx-background-radius:12;");
        tabStrip.setEffect(new DropShadow(8, 0, 2, Color.rgb(15, 76, 92, 0.08)));

        StackPane tabContentHost = new StackPane(registeredTabContent);
        tabContentHost.setAlignment(Pos.TOP_LEFT);
        tabContentHost.setMaxWidth(Double.MAX_VALUE);

        final int[] activeTab = {0};
        Runnable applyTabStyles = () -> {
            styleVetTabButton(regTabBtn, activeTab[0] == 0);
            styleVetTabButton(appTabBtn, activeTab[0] == 1);
        };
        applyTabStyles.run();

        java.util.function.IntConsumer switchTab = idx -> {
            if (activeTab[0] == idx) return;
            activeTab[0] = idx;
            applyTabStyles.run();
            Node next = idx == 0 ? registeredTabContent : approvalsTabContent;
            next.setOpacity(0.0);
            tabContentHost.getChildren().setAll(next);
            FadeTransition ft = new FadeTransition(Duration.millis(200), next);
            ft.setFromValue(0.0);
            ft.setToValue(1.0);
            ft.play();
            if (idx == 1) {
                loadPendingDoctorRequests();
            }
        };
        regTabBtn.setOnAction(e -> switchTab.accept(0));
        appTabBtn.setOnAction(e -> switchTab.accept(1));

        getChildren().addAll(headerCard, tabStrip, tabContentHost);
        VBox.setVgrow(tabContentHost, Priority.ALWAYS);

        loadPendingDoctorRequests();
    }

    private void styleVetTabButton(Button b, boolean active) {
        if (active) {
            b.setStyle("-fx-background-color:" + AdminUiStyle.DEEP_TEAL + ";-fx-text-fill:#FFFFFF;"
                    + "-fx-border-color:" + AdminUiStyle.DEEP_TEAL + ";-fx-border-width:1.1;"
                    + "-fx-font-size:13px;-fx-font-weight:bold;-fx-padding:0 18;"
                    + "-fx-background-radius:9;-fx-border-radius:9;-fx-cursor:hand;");
            b.setEffect(new DropShadow(8, 0, 2, Color.rgb(15, 76, 92, 0.22)));
        } else {
            b.setStyle("-fx-background-color:#FFFFFF;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";"
                    + "-fx-border-color:#CBDCE0;-fx-border-width:1.1;"
                    + "-fx-font-size:13px;-fx-font-weight:bold;-fx-padding:0 18;"
                    + "-fx-background-radius:9;-fx-border-radius:9;-fx-cursor:hand;");
            b.setEffect(null);
        }
    }

    private VBox buildDoctorApprovalsTab() {
        Label sectionTitle = makeLabel("Pending Doctor Registration Requests", 20, green, true);
        Label sectionSubtitle = makeLabel(
            "Review applications from doctor_requests, inspect credentials, and approve or reject.",
            13, "#607D79", false
        );

        Button refreshBtn = new Button("Refresh Requests");
        styleButton(refreshBtn, green);
        refreshBtn.setOnAction(e -> loadPendingDoctorRequests());

        Button viewBtn = new Button("View Details");
        styleButton(viewBtn, "#2876C7");
        viewBtn.setOnAction(e -> {
            DoctorRequest selected = pendingTable.getSelectionModel().getSelectedItem();
            if (selected == null) {
                showMessage("Please select a doctor request first.");
                return;
            }
            showDoctorRequestDetails(selected);
        });

        Button approveBtn = new Button("Approve");
        styleButton(approveBtn, "#16804A");
        approveBtn.setOnAction(e -> {
            DoctorRequest selected = pendingTable.getSelectionModel().getSelectedItem();
            if (selected == null) {
                showMessage("Please select a doctor request to approve.");
                return;
            }
            confirmAndApproveDoctor(selected);
        });

        Button rejectBtn = new Button("Reject");
        styleButton(rejectBtn, "#B93838");
        rejectBtn.setOnAction(e -> {
            DoctorRequest selected = pendingTable.getSelectionModel().getSelectedItem();
            if (selected == null) {
                showMessage("Please select a doctor request to reject.");
                return;
            }
            confirmAndRejectDoctor(selected);
        });

        HBox toolbar = new HBox(10, refreshBtn, viewBtn, approveBtn, rejectBtn);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        pendingStatusLabel.setFont(Font.font("Arial", FontWeight.SEMI_BOLD, 12.5));
        pendingStatusLabel.setTextFill(Color.web("#607D79"));
        pendingStatusLabel.setWrapText(true);

        VBox pendingStatCard = createCard("Pending Doctor Requests", pendingCountLabel);
        HBox.setHgrow(pendingStatCard, Priority.ALWAYS);
        HBox statsRow = new HBox(15, pendingStatCard);

        configurePendingDoctorTable();
        pendingTable.setItems(pendingRequests);
        pendingTable.setPrefHeight(400);
        pendingTable.setMinHeight(280);
        pendingTable.setPlaceholder(new Label("No pending doctor registration requests."));
        AdminUiStyle.installTableDesign(pendingTable, 48);

        VBox card = new VBox(12, sectionTitle, sectionSubtitle, toolbar, pendingStatusLabel, pendingTable);
        card.setPadding(new Insets(18, 20, 18, 20));
        AdminUiStyle.styleWhiteCard(card);
        VBox.setVgrow(pendingTable, Priority.ALWAYS);

        VBox wrapper = new VBox(16, statsRow, card);
        wrapper.setPadding(new Insets(16, 0, 0, 0));
        VBox.setVgrow(card, Priority.ALWAYS);
        return wrapper;
    }

    private void configurePendingDoctorTable() {
        pendingTable.getColumns().clear();

        TableColumn<DoctorRequest, String> nameCol = makeDocReqCol("Doctor Name", DoctorRequest::getFullName, 140);
        TableColumn<DoctorRequest, String> emailCol = makeDocReqCol("Email", DoctorRequest::getEmail, 175);
        TableColumn<DoctorRequest, String> mobileCol = makeDocReqCol("Mobile Number", DoctorRequest::getMobileNumber, 120);
        TableColumn<DoctorRequest, String> specCol = makeDocReqCol("Specialization", DoctorRequest::getSpecialization, 130);
        TableColumn<DoctorRequest, String> qualCol = makeDocReqCol("Qualification", DoctorRequest::getQualification, 125);
        TableColumn<DoctorRequest, String> clinicCol = makeDocReqCol("Clinic Name", DoctorRequest::getClinicName, 145);
        TableColumn<DoctorRequest, String> expCol = makeDocReqCol("Experience", DoctorRequest::getExperience, 100);
        TableColumn<DoctorRequest, String> regCol = makeDocReqCol("Medical Registration Number", DoctorRequest::getRegistrationNumber, 175);
        TableColumn<DoctorRequest, String> dateCol = makeDocReqCol("Registration Date", r -> formatDate(r.getCreatedAt()), 140);

        TableColumn<DoctorRequest, String> statusCol = makeDocReqCol("Approval Status", DoctorRequest::getApprovalStatus, 115);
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

        TableColumn<DoctorRequest, Void> actionsCol = new TableColumn<>("Actions");
        actionsCol.setMinWidth(235);
        actionsCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = new Button("View Details");
            private final Button approveBtn = new Button("Approve");
            private final Button rejectBtn = new Button("Reject");
            private final HBox box = new HBox(6, viewBtn, approveBtn, rejectBtn);

            {
                styleButton(viewBtn, "#2876C7");
                styleButton(approveBtn, "#16804A");
                styleButton(rejectBtn, "#B93838");
                viewBtn.setPadding(new Insets(6, 8, 6, 8));
                approveBtn.setPadding(new Insets(6, 8, 6, 8));
                rejectBtn.setPadding(new Insets(6, 8, 6, 8));
                box.setAlignment(Pos.CENTER);

                viewBtn.setOnAction(e -> {
                    DoctorRequest r = getRowItem();
                    if (r != null) showDoctorRequestDetails(r);
                });
                approveBtn.setOnAction(e -> {
                    DoctorRequest r = getRowItem();
                    if (r != null) confirmAndApproveDoctor(r);
                });
                rejectBtn.setOnAction(e -> {
                    DoctorRequest r = getRowItem();
                    if (r != null) confirmAndRejectDoctor(r);
                });
            }

            private DoctorRequest getRowItem() {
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

        pendingTable.getColumns().addAll(
            nameCol, emailCol, mobileCol, specCol, qualCol,
            clinicCol, expCol, regCol, dateCol, statusCol, actionsCol
        );
    }

    private TableColumn<DoctorRequest, String> makeDocReqCol(
            String title, java.util.function.Function<DoctorRequest, String> getter, double minWidth) {
        TableColumn<DoctorRequest, String> col = new TableColumn<>(title);
        col.setCellValueFactory(d -> {
            String v = getter.apply(d.getValue());
            return new SimpleStringProperty(v != null ? v : "");
        });
        col.setMinWidth(minWidth);
        return col;
    }

    private void loadPendingDoctorRequests() {
        String adminToken = SessionManager.getInstance().getIdToken();
        if (adminToken == null || adminToken.isBlank()) {
            pendingStatusLabel.setTextFill(Color.web("#B93838"));
            pendingStatusLabel.setText("Admin authentication token is missing. Please sign in again.");
            return;
        }
        pendingStatusLabel.setTextFill(Color.web("#607D79"));
        pendingStatusLabel.setText("Loading pending doctor requests...");

        approvalService.fetchPendingDoctorRequests(adminToken)
                .whenComplete((list, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        pendingStatusLabel.setTextFill(Color.web("#B93838"));
                        pendingStatusLabel.setText(FirebaseAuthService.extractUserMessage(error));
                        return;
                    }
                    pendingRequests.setAll(list);
                    pendingCountLabel.setText(String.valueOf(list.size()));
                    pendingStatusLabel.setTextFill(Color.web("#16804A"));
                    pendingStatusLabel.setText("Loaded " + list.size() + " pending doctor request(s).");
                    pendingTable.refresh();
                }));
    }

    private void showDoctorRequestDetails(DoctorRequest req) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Doctor Registration Details");
        alert.setHeaderText(req.getFullName());
        alert.setContentText(
            "UID: " + req.getUid()
            + "\nDoctor Name: " + safeText(req.getFullName())
            + "\nEmail: " + safeText(req.getEmail())
            + "\nMobile Number: " + safeText(req.getMobileNumber())
            + "\nSpecialization: " + safeText(req.getSpecialization())
            + "\nQualification: " + safeText(req.getQualification())
            + "\nClinic Name: " + safeText(req.getClinicName())
            + "\nExperience: " + safeText(req.getExperience())
            + "\nMedical Registration Number: " + safeText(req.getRegistrationNumber())
            + "\nRegistration Date: " + formatDate(req.getCreatedAt())
            + "\nApproval Status: " + safeText(req.getApprovalStatus())
        );
        alert.showAndWait();
    }

    private void confirmAndApproveDoctor(DoctorRequest req) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Confirm Doctor Approval");
        confirm.setHeaderText("Approve " + req.getFullName() + "?");
        confirm.setContentText(
            "This will mark the doctor request as approved and activate users/"
            + req.getUid() + " with role = doctor."
        );
        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) {
            return;
        }

        SessionManager session = SessionManager.getInstance();
        String adminToken = session.getIdToken();
        String adminEmail = session.getEmail();
        pendingStatusLabel.setTextFill(Color.web(green));
        pendingStatusLabel.setText("Approving " + req.getFullName() + "...");

        approvalService.approveDoctorRequest(req, adminEmail, adminToken)
                .whenComplete((ignored, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        showErrorAlert("Approval Failed", FirebaseAuthService.extractUserMessage(error));
                        pendingStatusLabel.setTextFill(Color.web("#B93838"));
                        pendingStatusLabel.setText("Approval failed: " + FirebaseAuthService.extractUserMessage(error));
                        return;
                    }
                    showMessage("Doctor " + req.getFullName() + " approved successfully.");
                    loadPendingDoctorRequests();
                }));
    }

    private void confirmAndRejectDoctor(DoctorRequest req) {
        TextInputDialog reasonDialog = new TextInputDialog();
        reasonDialog.setTitle("Reject Doctor Request");
        reasonDialog.setHeaderText("Reject " + req.getFullName() + "?");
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

        String adminToken = SessionManager.getInstance().getIdToken();
        pendingStatusLabel.setTextFill(Color.web("#B93838"));
        pendingStatusLabel.setText("Rejecting " + req.getFullName() + "...");

        approvalService.rejectDoctorRequest(req, reason, adminToken)
                .whenComplete((ignored, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        showErrorAlert("Rejection Failed", FirebaseAuthService.extractUserMessage(error));
                        pendingStatusLabel.setTextFill(Color.web("#B93838"));
                        pendingStatusLabel.setText("Rejection failed: " + FirebaseAuthService.extractUserMessage(error));
                        return;
                    }
                    showMessage("Doctor request for " + req.getFullName() + " has been rejected.");
                    loadPendingDoctorRequests();
                }));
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

    private void configureTable() {

        TableColumn<Veterinarian, String> idCol =
                new TableColumn<>("Doctor ID");
        idCol.setCellValueFactory(
            d -> d.getValue().idProperty()
        );

        TableColumn<Veterinarian, String> nameCol =
                new TableColumn<>("Doctor Name");
        nameCol.setCellValueFactory(
            d -> d.getValue().nameProperty()
        );

        TableColumn<Veterinarian, String> emailCol =
                new TableColumn<>("Email");
        emailCol.setCellValueFactory(
            d -> d.getValue().emailProperty()
        );

        TableColumn<Veterinarian, String> phoneCol =
                new TableColumn<>("Phone");
        phoneCol.setCellValueFactory(
            d -> d.getValue().phoneProperty()
        );

        TableColumn<Veterinarian, String> specialtyCol =
                new TableColumn<>("Specialty");
        specialtyCol.setCellValueFactory(
            d -> d.getValue().specialtyProperty()
        );

        TableColumn<Veterinarian, String> locationCol =
                new TableColumn<>("Location");
        locationCol.setCellValueFactory(
            d -> d.getValue().locationProperty()
        );

        TableColumn<Veterinarian, String> statusCol =
                new TableColumn<>("Availability");
        statusCol.setCellValueFactory(
            d -> d.getValue().statusProperty()
        );

        statusCol.setCellFactory(column ->
            new TableCell<Veterinarian, String>() {
                @Override
                protected void updateItem(String status, boolean empty) {
                    super.updateItem(status, empty);
                    if (empty || status == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        boolean avail = "Available".equalsIgnoreCase(status);
                        setText(null);
                        setGraphic(AdminUiStyle.pillBadge(status,
                                avail ? "#DCFCE7" : "#FEE2E2",
                                avail ? "#166534" : "#991B1B"));
                        setAlignment(Pos.CENTER_LEFT);
                    }
                }
            }
        );

        TableColumn<Veterinarian, Void> actionsCol = new TableColumn<>("Actions");
        actionsCol.setCellFactory(column ->
            new TableCell<Veterinarian, Void>() {
                private final Button viewButton = new Button("View");
                private final Button editButton = new Button("Edit");
                private final Button statusButton = new Button();
                private final Button deleteButton = new Button("Delete");
                private final HBox buttons = new HBox(5, viewButton, editButton, statusButton, deleteButton);
                {
                    buttons.setAlignment(Pos.CENTER_LEFT);
                    AdminUiStyle.styleRowButton(viewButton, AdminUiStyle.ACCENT_BLUE);
                    AdminUiStyle.styleRowButton(editButton, AdminUiStyle.PRIMARY_TEAL);
                    AdminUiStyle.styleRowButton(statusButton, AdminUiStyle.WARNING_AMBER);
                    AdminUiStyle.styleRowButton(deleteButton, AdminUiStyle.ERROR_CORAL);

                    viewButton.setOnAction(e -> {
                        Veterinarian d = getDoctor();
                        if (d != null) showDetails(d);
                    });
                    editButton.setOnAction(e -> {
                        Veterinarian d = getDoctor();
                        if (d != null) editDoctor(d);
                    });
                    statusButton.setOnAction(e -> {
                        Veterinarian d = getDoctor();
                        if (d != null) changeAvailability(d);
                    });
                    deleteButton.setOnAction(e -> {
                        Veterinarian d = getDoctor();
                        if (d != null) deleteDoctor(d);
                    });
                }

                private Veterinarian getDoctor() {
                    if (getIndex() < 0 || getIndex() >= getTableView().getItems().size()) return null;
                    return getTableView().getItems().get(getIndex());
                }

                @Override
                protected void updateItem(Void item, boolean empty) {
                    super.updateItem(item, empty);
                    Veterinarian d = empty ? null : getDoctor();
                    if (d == null) {
                        setGraphic(null);
                    } else {
                        statusButton.setText(d.getStatus().equals("Available") ? "Set Busy" : "Set Available");
                        setGraphic(buttons);
                    }
                }
            }
        );

        idCol.setPrefWidth(78); idCol.setMinWidth(72);
        nameCol.setPrefWidth(135); nameCol.setMinWidth(120);
        emailCol.setPrefWidth(155); emailCol.setMinWidth(135);
        phoneCol.setPrefWidth(100); phoneCol.setMinWidth(95);
        specialtyCol.setPrefWidth(112); specialtyCol.setMinWidth(100);
        locationCol.setPrefWidth(82); locationCol.setMinWidth(74);
        statusCol.setPrefWidth(102); statusCol.setMinWidth(94);
        actionsCol.setPrefWidth(322); actionsCol.setMinWidth(308);

        table.getColumns().addAll(
            idCol, nameCol, emailCol, phoneCol,
            specialtyCol, locationCol, statusCol, actionsCol
        );
    }

    private void addDoctor() {

        Dialog<Veterinarian> dialog = new Dialog<>();
        dialog.setTitle("Add Veterinarian");
        dialog.setHeaderText("Enter doctor details");

        ButtonType saveButton = new ButtonType(
            "Add Doctor", ButtonBar.ButtonData.OK_DONE
        );

        dialog.getDialogPane().getButtonTypes().addAll(
            saveButton, ButtonType.CANCEL
        );

        TextField name = new TextField();
        name.setPromptText("Doctor name");

        TextField email = new TextField();
        email.setPromptText("Email address");

        TextField phone = new TextField();
        phone.setPromptText("10-digit phone number");

        TextField specialty = new TextField();
        specialty.setPromptText("Specialty");

        TextField location = new TextField();
        location.setPromptText("Clinic or location");

        VBox form = new VBox(10,
            new Label("Name"), name,
            new Label("Email"), email,
            new Label("Phone"), phone,
            new Label("Specialty"), specialty,
            new Label("Location"), location
        );

        form.setPadding(new Insets(15));
        dialog.getDialogPane().setContent(form);

        dialog.setResultConverter(button -> {
            if (button == saveButton) {

                String n = name.getText().trim();
                String em = email.getText().trim();
                String ph = phone.getText().trim();
                String sp = specialty.getText().trim();
                String loc = location.getText().trim();

                if (n.isEmpty() || em.isEmpty() || ph.isEmpty()
                    || sp.isEmpty() || loc.isEmpty()) {
                    showMessage("Please fill in all fields.");
                    return null;
                }

                if (!em.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
                    showMessage("Enter a valid email address.");
                    return null;
                }

                if (!ph.matches("\\d{10}")) {
                    showMessage("Phone must contain 10 digits.");
                    return null;
                }

                boolean duplicate = doctors.stream().anyMatch(d ->
                    d.getEmail().equalsIgnoreCase(em)
                    || d.getPhone().equals(ph)
                );

                if (duplicate) {
                    showMessage("Email or phone already exists.");
                    return null;
                }

                return new Veterinarian(
                    nextDoctorId(), n, em, ph, sp, loc, "Available"
                );
            }

            return null;
        });

        dialog.showAndWait().ifPresent(doctor -> {
            doctors.add(doctor);
            applyFilters();
            updateStatistics();
            table.refresh();
        });
    }

    private void editDoctor(Veterinarian doctor) {

        Dialog<Veterinarian> dialog = new Dialog<>();
        dialog.setTitle("Edit Veterinarian");
        dialog.setHeaderText("Update " + doctor.getName());

        ButtonType saveButton = new ButtonType(
            "Save Changes", ButtonBar.ButtonData.OK_DONE
        );

        dialog.getDialogPane().getButtonTypes().addAll(
            saveButton, ButtonType.CANCEL
        );

        TextField name = new TextField(doctor.getName());
        TextField email = new TextField(doctor.getEmail());
        TextField phone = new TextField(doctor.getPhone());
        TextField specialty = new TextField(doctor.getSpecialty());
        TextField location = new TextField(doctor.getLocation());

        VBox form = new VBox(10,
            new Label("Name"), name,
            new Label("Email"), email,
            new Label("Phone"), phone,
            new Label("Specialty"), specialty,
            new Label("Location"), location
        );

        form.setPadding(new Insets(15));
        dialog.getDialogPane().setContent(form);

        dialog.setResultConverter(button -> {
            if (button == saveButton) {

                String n = name.getText().trim();
                String em = email.getText().trim();
                String ph = phone.getText().trim();
                String sp = specialty.getText().trim();
                String loc = location.getText().trim();

                if (n.isEmpty() || em.isEmpty() || ph.isEmpty()
                    || sp.isEmpty() || loc.isEmpty()) {
                    showMessage("Please fill in all fields.");
                    return null;
                }

                if (!em.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
                    showMessage("Enter a valid email address.");
                    return null;
                }

                if (!ph.matches("\\d{10}")) {
                    showMessage("Phone must contain 10 digits.");
                    return null;
                }

                boolean duplicate = doctors.stream().anyMatch(d ->
                    d != doctor &&
                    (d.getEmail().equalsIgnoreCase(em)
                    || d.getPhone().equals(ph))
                );

                if (duplicate) {
                    showMessage("Another doctor has this email or phone.");
                    return null;
                }

                doctor.setName(n);
                doctor.setEmail(em);
                doctor.setPhone(ph);
                doctor.setSpecialty(sp);
                doctor.setLocation(loc);

                return doctor;
            }

            return null;
        });

        dialog.showAndWait().ifPresent(updated -> {
            applyFilters();
            updateStatistics();
            table.refresh();
        });
    }

    private void deleteDoctor(Veterinarian doctor) {

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Delete Veterinarian");
        alert.setHeaderText("Delete " + doctor.getName() + "?");
        alert.setContentText(
            "This will remove the doctor from the current list."
        );

        alert.showAndWait().ifPresent(result -> {
            if (result == ButtonType.OK) {
                doctors.remove(doctor);
                applyFilters();
                updateStatistics();
            }
        });
    }

    private void changeAvailability(Veterinarian doctor) {

        boolean setUnavailable =
            doctor.getStatus().equals("Available");

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Change Availability");
        alert.setHeaderText(
            "Update availability for " + doctor.getName() + "?"
        );

        alert.setContentText(
            setUnavailable
                ? "Set this doctor as unavailable?"
                : "Set this doctor as available?"
        );

        alert.showAndWait().ifPresent(result -> {
            if (result == ButtonType.OK) {
                doctor.setStatus(
                    setUnavailable ? "Unavailable" : "Available"
                );

                applyFilters();
                updateStatistics();
                table.refresh();
            }
        });
    }

    private void showDetails(Veterinarian doctor) {

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Veterinarian Details");
        alert.setHeaderText(doctor.getName());

        alert.setContentText(
            "Doctor ID: " + doctor.getId() +
            "\nName: " + doctor.getName() +
            "\nEmail: " + doctor.getEmail() +
            "\nPhone: " + doctor.getPhone() +
            "\nSpecialty: " + doctor.getSpecialty() +
            "\nLocation: " + doctor.getLocation() +
            "\nAvailability: " + doctor.getStatus()
        );

        alert.showAndWait();
    }

    private void applyFilters() {

        String query = searchField.getText() == null
            ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);

        String status = statusFilter.getValue();

        filteredDoctors.setPredicate(d -> {

            boolean matchesSearch =
                d.getId().toLowerCase(Locale.ROOT).contains(query) ||
                d.getName().toLowerCase(Locale.ROOT).contains(query) ||
                d.getEmail().toLowerCase(Locale.ROOT).contains(query) ||
                d.getPhone().contains(query) ||
                d.getSpecialty().toLowerCase(Locale.ROOT).contains(query) ||
                d.getLocation().toLowerCase(Locale.ROOT).contains(query);

            boolean matchesStatus =
                status == null || status.equals("All Doctors") ||
                d.getStatus().equals(status);

            return matchesSearch && matchesStatus;
        });
    }

    private void updateStatistics() {

        totalValue.setText(String.valueOf(doctors.size()));

        availableValue.setText(String.valueOf(
            doctors.stream()
                .filter(d -> d.getStatus().equals("Available"))
                .count()
        ));

        unavailableValue.setText(String.valueOf(
            doctors.stream()
                .filter(d -> d.getStatus().equals("Unavailable"))
                .count()
        ));
    }

    private String nextDoctorId() {

        int max = 0;

        for (Veterinarian doctor : doctors) {
            try {
                max = Math.max(max,
                    Integer.parseInt(doctor.getId().substring(2)));
            } catch (Exception ignored) {
                // Ignore IDs not following VT001 format.
            }
        }

        return String.format("VT%03d", max + 1);
    }

    private void exportDoctors() {

        javafx.stage.FileChooser chooser =
                new javafx.stage.FileChooser();

        chooser.setTitle("Export Veterinarians");
        chooser.setInitialFileName("JeevMitra_Veterinarians.csv");

        chooser.getExtensionFilters().add(
            new javafx.stage.FileChooser.ExtensionFilter(
                "CSV Files", "*.csv"
            )
        );

        java.io.File file = chooser.showSaveDialog(
            getScene() == null ? null : getScene().getWindow()
        );

        if (file == null) return;

        try (java.io.PrintWriter writer =
                 new java.io.PrintWriter(file, "UTF-8")) {

            writer.println(
                "Doctor ID,Name,Email,Phone,Specialty,Location,Availability"
            );

            for (Veterinarian d : doctors) {
                writer.println(
                    csv(d.getId()) + "," +
                    csv(d.getName()) + "," +
                    csv(d.getEmail()) + "," +
                    csv(d.getPhone()) + "," +
                    csv(d.getSpecialty()) + "," +
                    csv(d.getLocation()) + "," +
                    csv(d.getStatus())
                );
            }

            showMessage("Veterinarians exported successfully.");

        } catch (Exception ex) {
            showMessage("Could not export file: " + ex.getMessage());
        }
    }

    private String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private VBox createCard(String title, Label value) {

        Label titleLabel =
                makeLabel(title, 13, "#607D79", false);

        value.setFont(Font.font("Arial", FontWeight.BOLD, 27));
        value.setTextFill(Color.web(green));

        VBox card = new VBox(12, titleLabel, value);
        card.setPadding(new Insets(20));
        card.setMinHeight(105);
        card.setMaxWidth(Double.MAX_VALUE);

        card.setStyle(
            "-fx-background-color: white;" +
            "-fx-background-radius: 12;" +
            "-fx-border-color: #E1ECE7;" +
            "-fx-border-radius: 12;"
        );

        return card;
    }

    private void styleButton(Button button, String color) {

        button.setTextFill(Color.WHITE);
        button.setFont(Font.font("Arial", FontWeight.BOLD, 12));
        button.setPadding(new Insets(10, 13, 10, 13));

        button.setStyle(
            "-fx-background-color: " + color + ";" +
            "-fx-text-fill: white;" +
            "-fx-background-radius: 7;" +
            "-fx-cursor: hand;"
        );
    }

    private void showMessage(String message) {

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private Label makeLabel(
        String value, int size, String color, boolean bold
    ) {

        Label label = new Label(value);

        label.setFont(bold
            ? Font.font("Arial", FontWeight.BOLD, size)
            : Font.font("Arial", size));

        label.setTextFill(Color.web(color));
        label.setWrapText(true);

        return label;
    }

    public static class Veterinarian {

        private final SimpleStringProperty id;
        private final SimpleStringProperty name;
        private final SimpleStringProperty email;
        private final SimpleStringProperty phone;
        private final SimpleStringProperty specialty;
        private final SimpleStringProperty location;
        private final SimpleStringProperty status;

        public Veterinarian(
            String id, String name, String email, String phone,
            String specialty, String location, String status
        ) {
            this.id = new SimpleStringProperty(id);
            this.name = new SimpleStringProperty(name);
            this.email = new SimpleStringProperty(email);
            this.phone = new SimpleStringProperty(phone);
            this.specialty = new SimpleStringProperty(specialty);
            this.location = new SimpleStringProperty(location);
            this.status = new SimpleStringProperty(status);
        }

        public javafx.beans.property.StringProperty idProperty() {
            return id;
        }

        public javafx.beans.property.StringProperty nameProperty() {
            return name;
        }

        public javafx.beans.property.StringProperty emailProperty() {
            return email;
        }

        public javafx.beans.property.StringProperty phoneProperty() {
            return phone;
        }

        public javafx.beans.property.StringProperty specialtyProperty() {
            return specialty;
        }

        public javafx.beans.property.StringProperty locationProperty() {
            return location;
        }

        public javafx.beans.property.StringProperty statusProperty() {
            return status;
        }

        public String getId() { return id.get(); }
        public String getName() { return name.get(); }
        public String getEmail() { return email.get(); }
        public String getPhone() { return phone.get(); }
        public String getSpecialty() { return specialty.get(); }
        public String getLocation() { return location.get(); }
        public String getStatus() { return status.get(); }

        public void setName(String value) { name.set(value); }
        public void setEmail(String value) { email.set(value); }
        public void setPhone(String value) { phone.set(value); }
        public void setSpecialty(String value) { specialty.set(value); }
        public void setLocation(String value) { location.set(value); }
        public void setStatus(String value) { status.set(value); }
    }
}
