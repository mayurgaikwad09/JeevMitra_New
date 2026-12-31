package com.techyuva.view.Admin;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.controller.AppointmentController;
import com.techyuva.model.Appointment;

import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.List;
import java.util.Locale;

/**
 * Admin Dashboard page for viewing, approving, rejecting, and completing
 * doctor appointment requests stored in Firestore: appointments.
 */
public class AppointmentsAdminPage extends VBox {

    private static final String GREEN = "#075747";
    private static final String DARK_GREEN = "#034638";
    private static final String BG = "#F4FAF8";

    private final AppointmentController controller = new AppointmentController();
    private final ObservableList<Appointment> allAppointments = FXCollections.observableArrayList();
    private final FilteredList<Appointment> filtered = new FilteredList<>(allAppointments, a -> true);

    private final Label totalLabel = new Label("0");
    private final Label pendingLabel = new Label("0");
    private final Label approvedLabel = new Label("0");
    private final Label completedLabel = new Label("0");
    private final Label statusLabel = new Label("Loading appointments from Firebase...");
    private final TextField searchField = new TextField();
    private final ComboBox<String> statusFilter = new ComboBox<>();
    private final TableView<Appointment> table = new TableView<>();

    public AppointmentsAdminPage(Runnable backAction) {
        setSpacing(16);
        setPadding(new Insets(22, 26, 26, 26));
        setFillWidth(true);
        setStyle("-fx-background-color: " + AdminUiStyle.LIGHT_BG + ";");

        // Back button removed per redesign requirements (sidebar navigation unchanged)
        Label title = new Label("Appointment Management");
        title.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");
        Label subtitle = new Label("Review, approve, reject, or complete doctor appointment requests stored in Firebase.");
        subtitle.setStyle("-fx-font-size:13px;-fx-text-fill:" + AdminUiStyle.MUTED_TEXT + ";");
        VBox headerCard = new VBox(4, title, subtitle);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        AdminUiStyle.styleWhiteCard(headerCard);

        GridPane stats = new GridPane();
        stats.setHgap(14);
        stats.setMaxWidth(Double.MAX_VALUE);
        for (int i = 0; i < 4; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(25);
            cc.setHgrow(Priority.ALWAYS);
            stats.getColumnConstraints().add(cc);
        }
        VBox cTot = AdminUiStyle.statCard("Total Appointments", totalLabel, "#0F766E", null);
        VBox cPend = AdminUiStyle.statCard("Pending", pendingLabel, "#F59E0B", null);
        VBox cApp = AdminUiStyle.statCard("Approved", approvedLabel, "#2563EB", null);
        VBox cComp = AdminUiStyle.statCard("Completed", completedLabel, "#16A34A", null);
        stats.add(cTot, 0, 0);
        stats.add(cPend, 1, 0);
        stats.add(cApp, 2, 0);
        stats.add(cComp, 3, 0);
        GridPane.setHgrow(cTot, Priority.ALWAYS);
        GridPane.setHgrow(cPend, Priority.ALWAYS);
        GridPane.setHgrow(cApp, Priority.ALWAYS);
        GridPane.setHgrow(cComp, Priority.ALWAYS);

        searchField.setPromptText("Search ID, owner, pet, doctor, reason, or date...");
        AdminUiStyle.styleInput(searchField);
        searchField.textProperty().addListener((obs, o, n) -> applyFilters());

        statusFilter.getItems().addAll("All Status", "PENDING", "APPROVED", "ACCEPTED", "COMPLETED", "REJECTED", "CANCELLED");
        statusFilter.setValue("All Status");
        statusFilter.setPrefWidth(145);
        AdminUiStyle.styleInput(statusFilter);
        statusFilter.setOnAction(e -> applyFilters());

        Button refreshBtn = new Button("↻ Refresh");
        AdminUiStyle.stylePrimaryButton(refreshBtn, AdminUiStyle.PRIMARY_TEAL, AdminUiStyle.DEEP_TEAL);
        refreshBtn.setOnAction(e -> loadAppointments());

        HBox filters = new HBox(10, searchField, statusFilter, refreshBtn);
        filters.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(searchField, Priority.ALWAYS);

        VBox filterCard = new VBox(filters);
        filterCard.setPadding(new Insets(14, 18, 14, 18));
        AdminUiStyle.styleWhiteCard(filterCard);

        statusLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.MUTED_TEXT + ";");

        configureTable();
        table.setItems(filtered);
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.setMinWidth(0);
        table.setMaxWidth(Double.MAX_VALUE);
        table.setPrefHeight(440);
        table.setPlaceholder(new Label("No appointment requests found in Firebase."));
        AdminUiStyle.installTableDesign(table, 54);

        Label tblTitle = new Label("All Appointment Requests");
        tblTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");
        HBox tblHdr = new HBox(12, tblTitle, new Region(), statusLabel);
        HBox.setHgrow(tblHdr.getChildren().get(1), Priority.ALWAYS);
        tblHdr.setAlignment(Pos.CENTER_LEFT);

        VBox tableCard = new VBox(12, tblHdr, table);
        tableCard.setMinWidth(0);
        tableCard.setMaxWidth(Double.MAX_VALUE);
        tableCard.setPadding(new Insets(18, 20, 18, 20));
        AdminUiStyle.styleWhiteCard(tableCard);
        VBox.setVgrow(table, Priority.ALWAYS);

        getChildren().addAll(headerCard, stats, filterCard, tableCard);
        loadAppointments();
    }

    private void loadAppointments() {
        statusLabel.setText("Loading appointments from Firebase...");
        controller.loadAllAppointments().whenComplete((list, err) -> Platform.runLater(() -> {
            if (err != null) {
                statusLabel.setText("Error: " + FirebaseAuthService.extractUserMessage(err));
                return;
            }
            allAppointments.setAll(list);
            updateStats(list);
            applyFilters();
            statusLabel.setText("Loaded " + list.size() + " appointment request(s) from Firebase.");
        }));
    }

    private void updateStats(List<Appointment> list) {
        totalLabel.setText(String.valueOf(list.size()));
        pendingLabel.setText(String.valueOf(list.stream().filter(a -> Appointment.STATUS_PENDING.equals(a.getStatus())).count()));
        approvedLabel.setText(String.valueOf(list.stream().filter(a -> Appointment.STATUS_APPROVED.equals(a.getStatus())).count()));
        completedLabel.setText(String.valueOf(list.stream().filter(a -> Appointment.STATUS_COMPLETED.equals(a.getStatus())).count()));
    }

    private void applyFilters() {
        String q = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String sf = statusFilter.getValue();
        filtered.setPredicate(a -> {
            if (sf != null && !"All Status".equals(sf) && !sf.equalsIgnoreCase(a.getStatus())) {
                return false;
            }
            if (q.isEmpty()) return true;
            return contains(a.getAppointmentId(), q)
                    || contains(a.getUserName(), q)
                    || contains(a.getDoctorName(), q)
                    || contains(a.getPetName(), q)
                    || contains(a.getAnimalType(), q)
                    || contains(a.getReason(), q)
                    || contains(a.getDate(), q);
        });
    }

    private void configureTable() {
        TableColumn<Appointment, String> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getAppointmentId()));
        idCol.setPrefWidth(98);
        idCol.setMinWidth(90);

        TableColumn<Appointment, String> ownerCol = new TableColumn<>("Owner");
        ownerCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getUserName() + "\n" + d.getValue().getContactNumber()));
        ownerCol.setPrefWidth(122);
        ownerCol.setMinWidth(108);

        TableColumn<Appointment, String> petCol = new TableColumn<>("Pet / Animal");
        petCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getAnimalSummary()));
        petCol.setPrefWidth(124);
        petCol.setMinWidth(108);

        TableColumn<Appointment, String> docCol = new TableColumn<>("Doctor");
        docCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDoctorName()));
        docCol.setPrefWidth(112);
        docCol.setMinWidth(100);

        TableColumn<Appointment, String> reasonCol = new TableColumn<>("Reason / Type");
        reasonCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getReason() + "\n" + d.getValue().getConsultationType()));
        reasonCol.setPrefWidth(120);
        reasonCol.setMinWidth(108);

        TableColumn<Appointment, String> whenCol = new TableColumn<>("Date & Time");
        whenCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getDate() + "\n" + d.getValue().getTime()));
        whenCol.setPrefWidth(116);
        whenCol.setMinWidth(106);

        TableColumn<Appointment, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getStatus()));
        statusCol.setPrefWidth(122);
        statusCol.setMinWidth(116);
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null || status.isBlank()) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String up = status.trim().toUpperCase(Locale.ROOT);
                    String[] c = switch (up) {
                        case "ACCEPTED" -> new String[]{"#DBEAFE", "#1D4ED8"};
                        case "APPROVED" -> new String[]{"#DCFCE7", "#166534"};
                        case "COMPLETED" -> new String[]{"#DCFCE7", "#065F46"};
                        case "REJECTED", "CANCELLED" -> new String[]{"#FEE2E2", "#991B1B"};
                        default -> new String[]{"#FEF3C7", "#92400E"};
                    };
                    setText(null);
                    setGraphic(AdminUiStyle.pillBadge(status, c[0], c[1]));
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<Appointment, Void> actCol = new TableColumn<>("Actions");
        actCol.setPrefWidth(272);
        actCol.setMinWidth(264);
        actCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = new Button("View");
            private final Button approveBtn = new Button("Approve");
            private final Button rejectBtn = new Button("Reject");
            private final Button completeBtn = new Button("Complete");
            private final HBox box = new HBox(5, viewBtn, approveBtn, rejectBtn, completeBtn);
            {
                box.setAlignment(Pos.CENTER_LEFT);
                AdminUiStyle.styleRowButton(viewBtn, AdminUiStyle.ACCENT_BLUE);
                AdminUiStyle.styleRowButton(approveBtn, AdminUiStyle.SUCCESS_GREEN);
                AdminUiStyle.styleRowButton(rejectBtn, AdminUiStyle.ERROR_CORAL);
                AdminUiStyle.styleRowButton(completeBtn, AdminUiStyle.PRIMARY_TEAL);
                viewBtn.setOnAction(e -> { Appointment a = item(); if (a != null) showDetails(a); });
                approveBtn.setOnAction(e -> { Appointment a = item(); if (a != null) changeStatus(a, Appointment.STATUS_APPROVED); });
                rejectBtn.setOnAction(e -> { Appointment a = item(); if (a != null) changeStatus(a, Appointment.STATUS_REJECTED); });
                completeBtn.setOnAction(e -> { Appointment a = item(); if (a != null) changeStatus(a, Appointment.STATUS_COMPLETED); });
            }
            private Appointment item() {
                int i = getIndex();
                return (i >= 0 && i < getTableView().getItems().size()) ? getTableView().getItems().get(i) : null;
            }
            @Override
            protected void updateItem(Void unused, boolean empty) {
                super.updateItem(unused, empty);
                Appointment a = empty ? null : item();
                if (a == null) { setGraphic(null); return; }
                approveBtn.setDisable(Appointment.STATUS_APPROVED.equals(a.getStatus())
                        || Appointment.STATUS_COMPLETED.equals(a.getStatus()));
                rejectBtn.setDisable(Appointment.STATUS_REJECTED.equals(a.getStatus())
                        || Appointment.STATUS_COMPLETED.equals(a.getStatus()));
                completeBtn.setDisable(Appointment.STATUS_COMPLETED.equals(a.getStatus())
                        || Appointment.STATUS_REJECTED.equals(a.getStatus()));
                setGraphic(box);
            }
        });

        table.getColumns().setAll(idCol, ownerCol, petCol, docCol, reasonCol, whenCol, statusCol, actCol);
    }

    private void changeStatus(Appointment a, String target) {
        statusLabel.setText("Updating " + a.getAppointmentId() + " to " + target + "...");
        controller.updateStatus(a, target).whenComplete((v, err) -> Platform.runLater(() -> {
            if (err != null) {
                Alert alert = new Alert(Alert.AlertType.ERROR, FirebaseAuthService.extractUserMessage(err));
                alert.setHeaderText("Could not update appointment");
                alert.showAndWait();
                loadAppointments();
                return;
            }
            statusLabel.setText("Updated " + a.getAppointmentId() + " → " + target + ".");
            loadAppointments();
        }));
    }

    private void showDetails(Appointment a) {
        Alert d = new Alert(Alert.AlertType.INFORMATION);
        d.setTitle("Appointment Details");
        d.setHeaderText(a.getAppointmentId() + " (" + a.getStatus() + ")");
        d.setContentText(
                "Owner: " + a.getUserName() + " (UID: " + a.getUserId() + ")\n"
                + "Contact: " + a.getContactNumber() + "\n"
                + "Doctor: " + a.getDoctorName() + "\n"
                + "Pet: " + a.getAnimalSummary() + "\n"
                + "Reason: " + a.getReason() + "\n"
                + "Consultation: " + a.getConsultationType() + "\n"
                + "Date & Time: " + a.getDate() + " | " + a.getTime() + "\n"
                + "Submitted: " + a.getDisplayCreatedAt() + "\n\n"
                + "Notes:\n" + (a.getNotes().isBlank() ? "None" : a.getNotes()));
        d.showAndWait();
    }

    private VBox statCard(String label, Label value, String borderHex) {
        Label title = new Label(label);
        title.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #64748B;");
        value.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: " + DARK_GREEN + ";");
        VBox card = new VBox(8, title, value);
        card.setPadding(new Insets(16));
        card.setMaxWidth(Double.MAX_VALUE);
        card.setStyle("-fx-background-color: white; -fx-background-radius: 12;"
                + "-fx-border-color: " + borderHex + "; -fx-border-radius: 12; -fx-border-width: 2;");
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private String btnStyle(String hex) {
        return "-fx-background-color:" + hex + ";-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-background-radius:8;-fx-padding:8 14;-fx-cursor:hand;";
    }

    private Button miniBtn(String text, String hex) {
        Button b = new Button(text);
        b.setStyle("-fx-background-color:" + hex + ";-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-font-size:11px;-fx-background-radius:6;-fx-padding:5 8;-fx-cursor:hand;");
        return b;
    }

    private static boolean contains(String hay, String q) {
        return hay != null && hay.toLowerCase(Locale.ROOT).contains(q);
    }
}
