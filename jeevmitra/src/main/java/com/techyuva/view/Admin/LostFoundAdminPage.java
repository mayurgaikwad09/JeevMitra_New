package com.techyuva.view.Admin;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.controller.Admincontroller.LostFoundAdminController;
import com.techyuva.model.LostFoundReport;

import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Admin Dashboard section for managing, verifying, updating, and moderating
 * all Lost & Found pet reports stored in the shared Firestore collection: lost_found_reports.
 */
public class LostFoundAdminPage extends VBox {

    private static final String GREEN = "#145A43";
    private static final String DARK_GREEN = "#034638";
    private static final String BG = "#F4FAF8";
    private static final int AUTO_REFRESH_SECONDS = 45;

    private final LostFoundAdminController controller = new LostFoundAdminController();
    private final Map<String, Image> imageCache = new HashMap<>();
    private final ObservableList<LostFoundReport> allReports = FXCollections.observableArrayList();
    private final ObservableList<LostFoundReport> visibleReports = FXCollections.observableArrayList();
    private final Set<String> knownReportIds = new HashSet<>();
    private boolean initialLoadComplete = false;

    private final TableView<LostFoundReport> table = new TableView<>();
    private final Label totalLabel = new Label("0");
    private final Label lostLabel = new Label("0");
    private final Label foundLabel = new Label("0");
    private final Label verifiedLabel = new Label("0");
    private final Label completedLabel = new Label("0");
    private final Label statusLabel = new Label("Loading Lost & Found reports...");
    private final Label newReportBanner = new Label("");

    private final TextField searchField = new TextField();
    private final ComboBox<String> typeFilter = new ComboBox<>();
    private final ComboBox<String> statusFilter = new ComboBox<>();
    private final ComboBox<String> verifiedFilter = new ComboBox<>();

    public LostFoundAdminPage(Runnable backAction) {
        setSpacing(16);
        setPadding(new Insets(22, 26, 26, 26));
        setFillWidth(true);
        setStyle("-fx-background-color: " + AdminUiStyle.LIGHT_BG + ";");

        Label title = new Label("Lost & Found Management");
        title.setStyle("-fx-font-size: 27px; -fx-font-weight: bold; -fx-text-fill: " + AdminUiStyle.DEEP_TEAL + ";");

        Label subtitle = new Label(
                "View, verify, moderate, and update all user-submitted Lost & Found pet reports (live Firestore sync).");
        subtitle.setStyle("-fx-font-size: 13px; -fx-text-fill: " + AdminUiStyle.MUTED_TEXT + ";");

        // Back button removed per redesign requirements (sidebar navigation unchanged)
        VBox headerCard = new VBox(4, title, subtitle);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        AdminUiStyle.styleWhiteCard(headerCard);

        GridPane stats = new GridPane();
        stats.setHgap(12);
        stats.setMaxWidth(Double.MAX_VALUE);
        for (int i = 0; i < 5; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(20);
            cc.setHgrow(Priority.ALWAYS);
            stats.getColumnConstraints().add(cc);
        }
        VBox cTot = AdminUiStyle.statCard("Total Reports", totalLabel, AdminUiStyle.PRIMARY_TEAL, null);
        VBox cLost = AdminUiStyle.statCard("Active Lost", lostLabel, AdminUiStyle.ERROR_CORAL, null);
        VBox cFound = AdminUiStyle.statCard("Active Found", foundLabel, AdminUiStyle.ACCENT_BLUE, null);
        VBox cVer = AdminUiStyle.statCard("Verified", verifiedLabel, AdminUiStyle.SUCCESS_GREEN, null);
        VBox cDone = AdminUiStyle.statCard("Reunited / Closed", completedLabel, AdminUiStyle.MUTED_TEXT, null);
        stats.add(cTot, 0, 0);
        stats.add(cLost, 1, 0);
        stats.add(cFound, 2, 0);
        stats.add(cVer, 3, 0);
        stats.add(cDone, 4, 0);
        for (javafx.scene.Node card : new javafx.scene.Node[]{cTot, cLost, cFound, cVer, cDone}) {
            GridPane.setHgrow(card, Priority.ALWAYS);
        }

        searchField.setPromptText("Search ID, user, pet name, breed, location, or phone...");
        AdminUiStyle.styleInput(searchField);
        searchField.textProperty().addListener((obs, o, n) -> applyFilters());

        typeFilter.getItems().addAll("All Types", "Lost", "Found");
        typeFilter.setValue("All Types");
        typeFilter.setPrefWidth(118);
        AdminUiStyle.styleInput(typeFilter);
        typeFilter.valueProperty().addListener((obs, o, n) -> applyFilters());

        statusFilter.getItems().addAll("All Status", "Lost", "Found", "Reunited", "Returned to Owner", "Closed");
        statusFilter.setValue("All Status");
        statusFilter.setPrefWidth(148);
        AdminUiStyle.styleInput(statusFilter);
        statusFilter.valueProperty().addListener((obs, o, n) -> applyFilters());

        verifiedFilter.getItems().addAll("All Verification", "Verified", "Unverified");
        verifiedFilter.setValue("All Verification");
        verifiedFilter.setPrefWidth(146);
        AdminUiStyle.styleInput(verifiedFilter);
        verifiedFilter.valueProperty().addListener((obs, o, n) -> applyFilters());

        Button refreshBtn = new Button("↻ Refresh");
        AdminUiStyle.stylePrimaryButton(refreshBtn, AdminUiStyle.PRIMARY_TEAL, AdminUiStyle.DEEP_TEAL);
        refreshBtn.setOnAction(e -> loadReports(true));

        Button resetBtn = new Button("Reset");
        AdminUiStyle.styleSecondaryButton(resetBtn);
        resetBtn.setOnAction(e -> {
            searchField.clear();
            typeFilter.setValue("All Types");
            statusFilter.setValue("All Status");
            verifiedFilter.setValue("All Verification");
            applyFilters();
        });

        HBox filters = new HBox(10, searchField, typeFilter, statusFilter, verifiedFilter, refreshBtn, resetBtn);
        filters.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(searchField, Priority.ALWAYS);

        VBox filterCard = new VBox(filters);
        filterCard.setPadding(new Insets(14, 18, 14, 18));
        AdminUiStyle.styleWhiteCard(filterCard);

        statusLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: " + AdminUiStyle.MUTED_TEXT + ";");
        statusLabel.setWrapText(true);

        newReportBanner.setStyle(
                "-fx-background-color: #FEF3C7; -fx-text-fill: #92400E; -fx-font-weight: bold;"
                + "-fx-font-size: 12.5px; -fx-padding: 8 12; -fx-background-radius: 8;");
        newReportBanner.setVisible(false);
        newReportBanner.setManaged(false);
        newReportBanner.setMaxWidth(Double.MAX_VALUE);

        configureTable();
        table.setItems(visibleReports);
        table.setPlaceholder(new Label("No Lost & Found reports available."));
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.setMinWidth(0);
        table.setMaxWidth(Double.MAX_VALUE);
        table.setPrefHeight(430);
        AdminUiStyle.installTableDesign(table, 58);

        Label tableTitle = new Label("All Lost & Found Reports");
        tableTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");
        HBox tableHdr = new HBox(12, tableTitle, new Region(), statusLabel);
        HBox.setHgrow(tableHdr.getChildren().get(1), Priority.ALWAYS);
        tableHdr.setAlignment(Pos.CENTER_LEFT);

        VBox tableCard = new VBox(12, tableHdr, newReportBanner, table);
        tableCard.setMinWidth(0);
        tableCard.setMaxWidth(Double.MAX_VALUE);
        tableCard.setPadding(new Insets(18, 20, 18, 20));
        AdminUiStyle.styleWhiteCard(tableCard);
        VBox.setVgrow(table, Priority.ALWAYS);
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        getChildren().addAll(headerCard, stats, filterCard, tableCard);

        loadReports(false);
        controller.startAutoRefresh(
                AUTO_REFRESH_SECONDS,
                list -> Platform.runLater(() -> onDataLoaded(list, false)),
                err -> Platform.runLater(() -> statusLabel.setText("Auto-sync delayed: " + err))
        );
    }

    public void stopAutoRefresh() {
        controller.stopAutoRefresh();
    }

    private void loadReports(boolean userInitiated) {
        if (userInitiated) {
            statusLabel.setText("Refreshing Lost & Found reports...");
        }
        controller.fetchAllReports().whenComplete((list, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                statusLabel.setText("Error loading reports: " + FirebaseAuthService.extractUserMessage(ex));
                return;
            }
            onDataLoaded(list, userInitiated);
        }));
    }

    private void onDataLoaded(List<LostFoundReport> list, boolean userInitiated) {
        int newlyArrived = 0;
        if (initialLoadComplete) {
            for (LostFoundReport r : list) {
                if (!knownReportIds.contains(r.getReportId())) {
                    newlyArrived++;
                }
            }
        }
        knownReportIds.clear();
        for (LostFoundReport r : list) {
            knownReportIds.add(r.getReportId());
        }
        initialLoadComplete = true;

        allReports.setAll(list);
        updateStats(list);
        applyFilters();

        if (newlyArrived > 0) {
            newReportBanner.setText("🔔 " + newlyArrived + " new Lost & Found report"
                    + (newlyArrived == 1 ? "" : "s") + " received!");
            newReportBanner.setVisible(true);
            newReportBanner.setManaged(true);
        } else if (userInitiated) {
            newReportBanner.setVisible(false);
            newReportBanner.setManaged(false);
        }

        statusLabel.setText("Live synced • " + list.size() + " total report"
                + (list.size() == 1 ? "" : "s") + " (updates every " + AUTO_REFRESH_SECONDS + "s)");
    }

    private void updateStats(List<LostFoundReport> list) {
        long lostActive = list.stream().filter(r -> r.isActive() && LostFoundReport.STATUS_LOST.equals(r.getStatus())).count();
        long foundActive = list.stream().filter(r -> r.isActive() && LostFoundReport.STATUS_FOUND.equals(r.getStatus())).count();
        long verified = list.stream().filter(LostFoundReport::isVerified).count();
        long completed = list.stream().filter(LostFoundReport::isCompleted).count();

        totalLabel.setText(String.valueOf(list.size()));
        lostLabel.setText(String.valueOf(lostActive));
        foundLabel.setText(String.valueOf(foundActive));
        verifiedLabel.setText(String.valueOf(verified));
        completedLabel.setText(String.valueOf(completed));
    }

    private void applyFilters() {
        List<LostFoundReport> filtered = LostFoundAdminController.filterAdminReports(
                allReports,
                searchField.getText(),
                typeFilter.getValue(),
                statusFilter.getValue(),
                verifiedFilter.getValue()
        );
        visibleReports.setAll(filtered);
    }

    private void configureTable() {
        TableColumn<LostFoundReport, String> idCol = new TableColumn<>("Report ID");
        idCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getReportId()));
        idCol.setPrefWidth(104);
        idCol.setMinWidth(94);

        TableColumn<LostFoundReport, String> photoCol = new TableColumn<>("Photo");
        photoCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPhotoUrl()));
        photoCol.setPrefWidth(74);
        photoCol.setMinWidth(68);
        photoCol.setCellFactory(col -> new TableCell<>() {
            private final ImageView iv = new ImageView();
            private final StackPane frame = AdminUiStyle.roundedThumbnail(iv, 48, 48, 10);
            @Override
            protected void updateItem(String url, boolean empty) {
                super.updateItem(url, empty);
                if (empty || url == null || url.isBlank()) {
                    setGraphic(null);
                } else {
                    iv.setImage(loadCachedImage(url, 60, 60));
                    setGraphic(frame);
                    setAlignment(Pos.CENTER);
                }
            }
        });

        TableColumn<LostFoundReport, String> typeCol = new TableColumn<>("Type");
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getReportType()));
        typeCol.setPrefWidth(94);
        typeCol.setMinWidth(88);
        typeCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    boolean lost = "LOST".equalsIgnoreCase(item);
                    Label badge = AdminUiStyle.pillBadge(item,
                            lost ? "#FEE2E2" : "#DBEAFE",
                            lost ? "#991B1B" : "#1D4ED8");
                    setGraphic(badge);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<LostFoundReport, String> petCol = new TableColumn<>("Pet / Breed");
        petCol.setCellValueFactory(c -> {
            LostFoundReport r = c.getValue();
            String text = r.getDisplayTitle() + "\n" + r.getAnimalType()
                    + (r.getBreed() != null ? " • " + r.getBreed() : "");
            return new SimpleStringProperty(text);
        });
        petCol.setPrefWidth(142);
        petCol.setMinWidth(120);

        TableColumn<LostFoundReport, String> userCol = new TableColumn<>("Reporter");
        userCol.setCellValueFactory(c -> {
            LostFoundReport r = c.getValue();
            String name = r.getUserName() != null ? r.getUserName() : "User";
            String uid = r.getUserId() != null ? r.getUserId() : "";
            return new SimpleStringProperty(name + "\n" + uid);
        });
        userCol.setPrefWidth(142);
        userCol.setMinWidth(118);

        TableColumn<LostFoundReport, String> locCol = new TableColumn<>("Location & Contact");
        locCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getLocation() + "\n" + c.getValue().getContactPhone()));
        locCol.setPrefWidth(148);
        locCol.setMinWidth(122);

        TableColumn<LostFoundReport, String> dateCol = new TableColumn<>("Submitted");
        dateCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDisplayTimestamp()));
        dateCol.setPrefWidth(126);
        dateCol.setMinWidth(112);

        TableColumn<LostFoundReport, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDisplayStatus()));
        statusCol.setPrefWidth(142);
        statusCol.setMinWidth(128);
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    String[] c = switch (item) {
                        case "Lost" -> new String[]{"#FEE2E2", "#991B1B"};
                        case "Found" -> new String[]{"#DCFCE7", "#166534"};
                        case "Reunited", "Returned to Owner" -> new String[]{"#DBEAFE", "#1D4ED8"};
                        default -> new String[]{"#E2E8F0", "#334155"};
                    };
                    setGraphic(AdminUiStyle.pillBadge(item, c[0], c[1]));
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<LostFoundReport, String> verifiedCol = new TableColumn<>("Verified");
        verifiedCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().isVerified() ? "Verified" : "Unverified"));
        verifiedCol.setPrefWidth(116);
        verifiedCol.setMinWidth(106);
        verifiedCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    boolean v = "Verified".equals(item);
                    Label badge = AdminUiStyle.pillBadge(
                            v ? "✓ Verified" : "Pending",
                            v ? "#DCFCE7" : "#FEF3C7",
                            v ? "#166534" : "#92400E");
                    setGraphic(badge);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<LostFoundReport, Void> actionsCol = new TableColumn<>("Actions");
        actionsCol.setPrefWidth(238);
        actionsCol.setMinWidth(226);
        actionsCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = new Button("View");
            private final Button verifyBtn = new Button("Verify");
            private final Button delBtn = new Button("Delete");
            private final HBox box = new HBox(5, viewBtn, verifyBtn, delBtn);

            {
                AdminUiStyle.styleRowButton(viewBtn, AdminUiStyle.ACCENT_BLUE);
                AdminUiStyle.styleRowButton(delBtn, AdminUiStyle.ERROR_CORAL);
                box.setAlignment(Pos.CENTER_LEFT);
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                    setGraphic(null);
                    return;
                }
                LostFoundReport r = getTableRow().getItem();
                verifyBtn.setText(r.isVerified() ? "Unverify" : "Verify");
                AdminUiStyle.styleRowButton(verifyBtn, r.isVerified() ? AdminUiStyle.MUTED_TEXT : AdminUiStyle.PRIMARY_TEAL);

                viewBtn.setOnAction(e -> openAdminDetailDialog(r));
                verifyBtn.setOnAction(e -> toggleVerify(r, !r.isVerified()));
                delBtn.setOnAction(e -> confirmDelete(r));
                setGraphic(box);
            }
        });

        table.getColumns().setAll(idCol, photoCol, typeCol, petCol, userCol, locCol, dateCol, statusCol, verifiedCol, actionsCol);
    }

    private void openAdminDetailDialog(LostFoundReport r) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Moderate Report — " + r.getReportId());

        ImageView image = new ImageView(loadCachedImage(r.getPhotoUrl(), 420, 240));
        image.setFitWidth(420);
        image.setFitHeight(240);
        image.setPreserveRatio(true);

        StackPane photoBox = new StackPane(image);
        photoBox.setPrefHeight(240);
        photoBox.setStyle("-fx-background-color:#E7F6EE;-fx-background-radius:10;");

        Label details = new Label(
                "Report ID: " + r.getReportId() + "\n"
                + "Type: " + r.getReportType() + "  |  Status: " + r.getDisplayStatus()
                + "  |  Verified: " + (r.isVerified() ? "Yes" : "No") + "\n"
                + "Pet: " + r.getDisplayTitle() + " (" + r.getAnimalType()
                + (r.getBreed() != null ? ", " + r.getBreed() : "") + ")\n"
                + "Reporter: " + (r.getUserName() != null ? r.getUserName() : "User") + "  |  UID: " + r.getUserId() + "\n"
                + "Location: " + r.getLocation() + "\n"
                + "Contact: " + r.getContactPhone() + "\n"
                + "Event Date: " + r.getEventDate() + "\n"
                + "Submitted: " + r.getDisplayTimestamp() + "\n\n"
                + "Description:\n" + r.getDescription()
        );
        details.setWrapText(true);
        details.setStyle("-fx-font-size:13px;-fx-text-fill:#1E293B;");

        ComboBox<String> statusBox = new ComboBox<>();
        statusBox.getItems().addAll("Lost", "Found", "Reunited", "Returned to Owner", "Closed");
        statusBox.setValue(r.getDisplayStatus());

        Button saveStatusBtn = new Button("Update Status");
        saveStatusBtn.setStyle(buttonStyle(true));
        saveStatusBtn.setOnAction(e -> {
            saveStatusBtn.setDisable(true);
            controller.updateStatus(r, statusBox.getValue()).whenComplete((updated, ex) -> Platform.runLater(() -> {
                saveStatusBtn.setDisable(false);
                if (ex != null) {
                    showAlert(Alert.AlertType.ERROR, "Status Update Failed", FirebaseAuthService.extractUserMessage(ex));
                    return;
                }
                dialog.close();
                statusLabel.setText("Updated " + updated.getReportId() + " to " + updated.getDisplayStatus() + ".");
                loadReports(false);
            }));
        });

        Button verifyBtn = new Button(r.isVerified() ? "Remove Verification" : "Mark Verified");
        verifyBtn.setStyle(miniBtnStyle(r.isVerified() ? "#64748B" : "#0F766E"));
        verifyBtn.setOnAction(e -> {
            dialog.close();
            toggleVerify(r, !r.isVerified());
        });

        Button deleteBtn = new Button("Delete Report");
        deleteBtn.setStyle(miniBtnStyle("#DC2626"));
        deleteBtn.setOnAction(e -> {
            dialog.close();
            confirmDelete(r);
        });

        Button closeBtn = new Button("Close");
        closeBtn.setStyle(buttonStyle(false));
        closeBtn.setOnAction(e -> dialog.close());

        HBox statusControls = new HBox(10, new Label("Status:"), statusBox, saveStatusBtn);
        statusControls.setAlignment(Pos.CENTER_LEFT);

        HBox modActions = new HBox(10, verifyBtn, deleteBtn, new Region(), closeBtn);
        HBox.setHgrow(modActions.getChildren().get(2), Priority.ALWAYS);
        modActions.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(12, photoBox, details, new Separator(), statusControls, modActions);
        content.setPadding(new Insets(18));
        content.setStyle("-fx-background-color:white;");

        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        dialog.setScene(new Scene(sp, 520, 620));
        dialog.showAndWait();
    }

    private void toggleVerify(LostFoundReport r, boolean verify) {
        controller.setVerified(r, verify).whenComplete((updated, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                showAlert(Alert.AlertType.ERROR, "Verification Failed", FirebaseAuthService.extractUserMessage(ex));
                return;
            }
            statusLabel.setText(updated.getReportId() + (verify ? " marked as Verified." : " verification removed."));
            loadReports(false);
        }));
    }

    private void confirmDelete(LostFoundReport r) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Delete Lost & Found Report");
        confirm.setHeaderText("Delete " + r.getReportId() + " (" + r.getDisplayTitle() + ")?");
        confirm.setContentText("This permanently removes the report from Firestore for all users.");
        confirm.showAndWait().ifPresent(res -> {
            if (res == ButtonType.OK) {
                controller.deleteReport(r).whenComplete((v, ex) -> Platform.runLater(() -> {
                    if (ex != null) {
                        showAlert(Alert.AlertType.ERROR, "Delete Failed", FirebaseAuthService.extractUserMessage(ex));
                        return;
                    }
                    statusLabel.setText("Deleted report " + r.getReportId() + ".");
                    loadReports(false);
                }));
            }
        });
    }

    private Image loadCachedImage(String url, double w, double h) {
        if (url == null || url.isBlank()) return null;
        return imageCache.computeIfAbsent(url, u -> new Image(u, w, h, true, true, true));
    }

    private VBox statCard(String label, Label valueLabel, String borderHex) {
        Label title = new Label(label);
        title.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #64748B;");
        valueLabel.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: " + DARK_GREEN + ";");
        VBox card = new VBox(8, title, valueLabel);
        card.setPadding(new Insets(16));
        card.setMaxWidth(Double.MAX_VALUE);
        card.setStyle("-fx-background-color: white; -fx-background-radius: 12;"
                + "-fx-border-color: " + borderHex + "; -fx-border-radius: 12; -fx-border-width: 2;");
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private String buttonStyle(boolean primary) {
        if (primary) {
            return "-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-background-radius:8;-fx-padding:8 14;-fx-cursor:hand;";
        }
        return "-fx-background-color:white;-fx-text-fill:" + GREEN + ";-fx-font-weight:bold;"
                + "-fx-border-color:#CBD5E1;-fx-border-radius:8;-fx-background-radius:8;"
                + "-fx-padding:8 14;-fx-cursor:hand;";
    }

    private String miniBtnStyle(String bgHex) {
        return "-fx-background-color:" + bgHex + ";-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-font-size:11px;-fx-background-radius:6;-fx-padding:5 9;-fx-cursor:hand;";
    }

    private void showAlert(Alert.AlertType type, String header, String message) {
        Alert alert = new Alert(type);
        alert.setTitle("JeevMitra Admin - Lost & Found");
        alert.setHeaderText(header);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
