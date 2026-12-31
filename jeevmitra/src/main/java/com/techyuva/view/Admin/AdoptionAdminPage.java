package com.techyuva.view.Admin;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.controller.AdoptionController;
import com.techyuva.model.AdoptionListing;
import com.techyuva.model.AdoptionRequest;

import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Admin Dashboard section for managing the two-way Pet Adoption module:
 *   1. New Pet Listings     (PENDING_APPROVAL / INFO_REQUESTED)
 *   2. Available Pets       (APPROVED / AVAILABLE / ADOPTION_PENDING)
 *   3. Adoption Requests    (all requests; Approve / Reject / Mark COMPLETED)
 *   4. Completed Adoptions  (ADOPTED listings)
 *   5. Rejected Listings    (REJECTED / CLOSED listings)
 */
public class AdoptionAdminPage extends VBox {

    private static final String GREEN = "#145A43";
    private static final String DARK_GREEN = "#034638";
    private static final String BG = "#F4FAF8";
    private static final int AUTO_REFRESH_SECONDS = 45;
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy").withZone(ZoneId.systemDefault());

    private final AdoptionController controller = new AdoptionController();
    private final Map<String, Image> imageCache = new HashMap<>();
    private final AtomicBoolean refreshInFlight = new AtomicBoolean(false);

    private final ObservableList<AdoptionListing> allListings = FXCollections.observableArrayList();
    private final ObservableList<AdoptionRequest> allRequests = FXCollections.observableArrayList();

    private final Label newCountLbl = new Label("0");
    private final Label availCountLbl = new Label("0");
    private final Label reqCountLbl = new Label("0");
    private final Label adoptedCountLbl = new Label("0");
    private final Label rejectedCountLbl = new Label("0");
    private final Label statusLabel = new Label("Loading adoption data from Firebase...");

    private final TableView<AdoptionListing> newListingsTable = createListingsTable(true);
    private final TableView<AdoptionListing> availableTable = createListingsTable(false);
    private final TableView<AdoptionRequest> requestsTable = createRequestsTable();
    private final TableView<AdoptionListing> completedTable = createListingsTable(false);
    private final TableView<AdoptionListing> rejectedTable = createListingsTable(false);

    public AdoptionAdminPage(Runnable backAction) {
        setSpacing(16);
        setPadding(new Insets(22, 26, 26, 26));
        setMinWidth(0);
        setMaxWidth(Double.MAX_VALUE);
        setStyle("-fx-background-color:" + AdminUiStyle.LIGHT_BG + ";");

        Label title = new Label("Adoption Management");
        title.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");
        Label subtitle = new Label("Review new pet listings, manage approved pets, and finalize adoption requests (live Firestore sync).");
        subtitle.setStyle("-fx-font-size:13px;-fx-text-fill:" + AdminUiStyle.MUTED_TEXT + ";");
        VBox titleBox = new VBox(4, title, subtitle);
        HBox.setHgrow(titleBox, Priority.ALWAYS);

        // Back button removed per redesign requirements (sidebar navigation unchanged)
        Button refreshBtn = new Button("↻ Refresh");
        AdminUiStyle.stylePrimaryButton(refreshBtn, AdminUiStyle.PRIMARY_TEAL, AdminUiStyle.DEEP_TEAL);
        refreshBtn.setOnAction(e -> loadAll(true));

        HBox headerCard = new HBox(16, titleBox, refreshBtn);
        headerCard.setAlignment(Pos.CENTER_LEFT);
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
        VBox cNew = AdminUiStyle.statCard("New Pet Listings", newCountLbl, AdminUiStyle.WARNING_AMBER, null);
        VBox cAvail = AdminUiStyle.statCard("Available Pets", availCountLbl, AdminUiStyle.SUCCESS_GREEN, null);
        VBox cReq = AdminUiStyle.statCard("Adoption Requests", reqCountLbl, AdminUiStyle.ACCENT_BLUE, null);
        VBox cAdopted = AdminUiStyle.statCard("Completed Adoptions", adoptedCountLbl, AdminUiStyle.PRIMARY_TEAL, null);
        VBox cRej = AdminUiStyle.statCard("Rejected / Closed", rejectedCountLbl, AdminUiStyle.ERROR_CORAL, null);
        stats.add(cNew, 0, 0);
        stats.add(cAvail, 1, 0);
        stats.add(cReq, 2, 0);
        stats.add(cAdopted, 3, 0);
        stats.add(cRej, 4, 0);
        for (Node card : new Node[]{cNew, cAvail, cReq, cAdopted, cRej}) {
            GridPane.setHgrow(card, Priority.ALWAYS);
        }

        statusLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.MUTED_TEXT + ";");
        statusLabel.setWrapText(true);

        // Modern 5-tab pill navigation (horizontally scrollable if narrow)
        String[] tabNames = {
                "New Pet Listings",
                "Available Pets",
                "Adoption Requests",
                "Completed Adoptions",
                "Rejected Listings"
        };
        VBox[] tabViews = {
                wrapTable(tabNames[0], newListingsTable),
                wrapTable(tabNames[1], availableTable),
                wrapTable(tabNames[2], requestsTable),
                wrapTable(tabNames[3], completedTable),
                wrapTable(tabNames[4], rejectedTable)
        };
        Button[] tabBtns = new Button[5];
        HBox tabStrip = new HBox(7);
        AdminUiStyle.styleTabStrip(tabStrip);

        StackPane tabContentHost = new StackPane(tabViews[0]);
        tabContentHost.setAlignment(Pos.TOP_LEFT);
        tabContentHost.setMaxWidth(Double.MAX_VALUE);

        final int[] activeTab = {0};
        Runnable applyTabStyles = () -> {
            for (int i = 0; i < 5; i++) {
                AdminUiStyle.styleTabButton(tabBtns[i], activeTab[0] == i, true);
            }
        };

        for (int i = 0; i < 5; i++) {
            final int idx = i;
            Button b = new Button(tabNames[i]);
            b.setFocusTraversable(false);
            AdminUiStyle.attachHoverScale(b, 1.025);
            b.setOnAction(e -> {
                if (activeTab[0] == idx) return;
                activeTab[0] = idx;
                applyTabStyles.run();
                Node next = tabViews[idx];
                next.setOpacity(0.0);
                tabContentHost.getChildren().setAll(next);
                FadeTransition ft = new FadeTransition(Duration.millis(200), next);
                ft.setFromValue(0.0);
                ft.setToValue(1.0);
                ft.play();
            });
            tabBtns[i] = b;
            tabStrip.getChildren().add(b);
        }
        applyTabStyles.run();

        ScrollPane tabScroll = new ScrollPane(tabStrip);
        tabScroll.setFitToHeight(true);
        tabScroll.setFitToWidth(false);
        tabScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        tabScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        tabScroll.setMinHeight(50);
        tabScroll.setStyle("-fx-background:transparent;-fx-background-color:transparent;"
                + "-fx-border-color:transparent;-fx-padding:0;");

        getChildren().addAll(headerCard, stats, statusLabel, tabScroll, tabContentHost);
        VBox.setVgrow(tabContentHost, Priority.ALWAYS);

        loadAll(false);
        controller.startAutoRefresh(AUTO_REFRESH_SECONDS, () -> loadAll(false));
    }

    public void stopAutoRefresh() {
        controller.stopAutoRefresh();
    }

    private VBox wrapTable(String sectionTitle, TableView<?> table) {
        Label tblTitle = new Label(sectionTitle);
        tblTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");
        VBox box = new VBox(12, tblTitle, table);
        box.setPadding(new Insets(18, 20, 18, 20));
        box.setMinWidth(0);
        box.setMaxWidth(Double.MAX_VALUE);
        VBox.setVgrow(table, Priority.ALWAYS);
        AdminUiStyle.styleWhiteCard(box);
        return box;
    }

    private void loadAll(boolean manual) {
        if (!refreshInFlight.compareAndSet(false, true)) return;
        if (manual) {
            Platform.runLater(() -> statusLabel.setText("Refreshing adoption listings and requests..."));
        }

        final int[] done = {0};
        final int[] errors = {0};
        final String[] errMsg = {""};

        Runnable check = () -> {
            synchronized (done) {
                done[0]++;
                if (done[0] < 2) return;
            }
            refreshInFlight.set(false);
            Platform.runLater(() -> {
                if (errors[0] > 0) {
                    statusLabel.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#B91C1C;");
                    statusLabel.setText("Sync error: " + errMsg[0]);
                } else {
                    partitionData();
                    statusLabel.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#15803D;");
                    statusLabel.setText("Live synced • " + allListings.size() + " listings • "
                            + allRequests.size() + " requests (updates every " + AUTO_REFRESH_SECONDS + "s)");
                }
            });
        };

        controller.loadAllListingsAdmin().whenComplete((list, ex) -> {
            if (ex != null) {
                errors[0]++;
                errMsg[0] = FirebaseAuthService.extractUserMessage(ex);
            } else {
                Platform.runLater(() -> allListings.setAll(list));
            }
            check.run();
        });

        controller.loadAllRequestsAdmin().whenComplete((list, ex) -> {
            if (ex != null) {
                errors[0]++;
                if (errMsg[0].isEmpty()) errMsg[0] = FirebaseAuthService.extractUserMessage(ex);
            } else {
                Platform.runLater(() -> allRequests.setAll(list));
            }
            check.run();
        });
    }

    private void partitionData() {
        List<AdoptionListing> newOnes = allListings.stream().filter(AdoptionListing::isPendingReview).toList();
        List<AdoptionListing> avail = allListings.stream()
                .filter(l -> l.isPubliclyAvailable() || AdoptionListing.STATUS_ADOPTION_PENDING.equals(l.getStatus()))
                .toList();
        List<AdoptionListing> completed = allListings.stream()
                .filter(l -> AdoptionListing.STATUS_ADOPTED.equals(l.getStatus())).toList();
        List<AdoptionListing> rejected = allListings.stream()
                .filter(l -> AdoptionListing.STATUS_REJECTED.equals(l.getStatus())
                        || AdoptionListing.STATUS_CLOSED.equals(l.getStatus())).toList();

        newListingsTable.setItems(FXCollections.observableArrayList(newOnes));
        availableTable.setItems(FXCollections.observableArrayList(avail));
        requestsTable.setItems(FXCollections.observableArrayList(allRequests));
        completedTable.setItems(FXCollections.observableArrayList(completed));
        rejectedTable.setItems(FXCollections.observableArrayList(rejected));

        newCountLbl.setText(String.valueOf(newOnes.size()));
        availCountLbl.setText(String.valueOf(avail.size()));
        reqCountLbl.setText(String.valueOf(allRequests.size()));
        adoptedCountLbl.setText(String.valueOf(completed.size()));
        rejectedCountLbl.setText(String.valueOf(rejected.size()));
    }

    private TableView<AdoptionListing> createListingsTable(boolean isPendingTab) {
        TableView<AdoptionListing> t = new TableView<>();
        t.setMinWidth(0);
        t.setMaxWidth(Double.MAX_VALUE);
        t.setPrefHeight(400);
        t.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        t.setPlaceholder(new Label("No listings in this section."));
        AdminUiStyle.installTableDesign(t, 58);

        TableColumn<AdoptionListing, String> photoCol = new TableColumn<>("Photo");
        photoCol.setPrefWidth(72);
        photoCol.setMinWidth(68);
        photoCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPrimaryImageUrl()));
        photoCol.setCellFactory(c -> new TableCell<>() {
            private final ImageView iv = new ImageView();
            private final StackPane frame = AdminUiStyle.roundedThumbnail(iv, 46, 46, 10);
            @Override
            protected void updateItem(String url, boolean empty) {
                super.updateItem(url, empty);
                if (empty || url == null || url.isBlank()) setGraphic(null);
                else {
                    iv.setImage(imageCache.computeIfAbsent(url, u -> new Image(u, 60, 60, true, true, true)));
                    setGraphic(frame);
                    setAlignment(Pos.CENTER);
                }
            }
        });

        TableColumn<AdoptionListing, String> statusCol = col("Status", 136, AdoptionListing::getStatusDisplayLabel);
        statusCol.setMinWidth(122);
        statusCol.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null || status.isBlank()) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String up = status.toUpperCase();
                    String[] colors = up.contains("ADOPT") || up.contains("AVAIL") || up.contains("APPROV")
                            ? new String[]{"#DCFCE7", "#166534"}
                            : up.contains("REJECT") ? new String[]{"#FEE2E2", "#991B1B"}
                            : up.contains("CLOSED") ? new String[]{"#E2E8F0", "#334155"}
                            : new String[]{"#FEF3C7", "#92400E"};
                    setText(null);
                    setGraphic(AdminUiStyle.pillBadge(status, colors[0], colors[1]));
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<AdoptionListing, Void> actCol = new TableColumn<>("Actions");
        actCol.setPrefWidth(isPendingTab ? 360 : 215);
        actCol.setMinWidth(isPendingTab ? 345 : 200);
        actCol.setCellFactory(c -> new TableCell<>() {
            private final Button viewBtn = new Button("View");
            private final Button approveBtn = new Button("Approve");
            private final Button infoBtn = new Button("Req Info");
            private final Button rejectBtn = new Button("Reject");
            private final Button closeBtn = new Button("Close");
            private final Button delBtn = new Button("Remove");
            private final HBox box = new HBox(5);
            {
                box.setAlignment(Pos.CENTER_LEFT);
                AdminUiStyle.styleRowButton(viewBtn, AdminUiStyle.ACCENT_BLUE);
                AdminUiStyle.styleRowButton(approveBtn, AdminUiStyle.SUCCESS_GREEN);
                AdminUiStyle.styleRowButton(infoBtn, AdminUiStyle.SLATE_BLUE);
                AdminUiStyle.styleRowButton(rejectBtn, AdminUiStyle.ERROR_CORAL);
                AdminUiStyle.styleRowButton(closeBtn, AdminUiStyle.MUTED_TEXT);
                AdminUiStyle.styleRowButton(delBtn, "#B91C1C");

                viewBtn.setOnAction(e -> showListingModal(getTableRow().getItem()));
                approveBtn.setOnAction(e -> {
                    AdoptionListing l = getTableRow().getItem();
                    if (l == null) return;
                    controller.adminApproveListing(l, "Approved for public adoption.").whenComplete((v, ex) ->
                            Platform.runLater(() -> handleResult(ex, "Listing " + l.getPetId() + " approved and now live!")));
                });
                infoBtn.setOnAction(e -> {
                    AdoptionListing l = getTableRow().getItem();
                    if (l == null) return;
                    promptText("Request More Info", "Notes for owner of " + l.getPetName() + ":", notes ->
                            controller.adminRequestMoreInfo(l, notes).whenComplete((v, ex) ->
                                    Platform.runLater(() -> handleResult(ex, "Info request sent to owner."))));
                });
                rejectBtn.setOnAction(e -> {
                    AdoptionListing l = getTableRow().getItem();
                    if (l == null) return;
                    promptText("Reject Listing", "Rejection reason for " + l.getPetId() + ":", reason ->
                            controller.adminRejectListing(l, reason).whenComplete((v, ex) ->
                                    Platform.runLater(() -> handleResult(ex, "Listing rejected."))));
                });
                closeBtn.setOnAction(e -> {
                    AdoptionListing l = getTableRow().getItem();
                    if (l == null) return;
                    controller.adminCloseListing(l, "Closed by Admin.").whenComplete((v, ex) ->
                            Platform.runLater(() -> handleResult(ex, "Listing closed.")));
                });
                delBtn.setOnAction(e -> {
                    AdoptionListing l = getTableRow().getItem();
                    if (l == null) return;
                    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                            "Permanently remove listing " + l.getPetId() + "?", ButtonType.OK, ButtonType.CANCEL);
                    confirm.showAndWait().ifPresent(b -> {
                        if (b == ButtonType.OK) {
                            controller.adminDeleteListing(l).whenComplete((v, ex) ->
                                    Platform.runLater(() -> handleResult(ex, "Listing removed.")));
                        }
                    });
                });

                if (isPendingTab) {
                    box.getChildren().addAll(viewBtn, approveBtn, infoBtn, rejectBtn, delBtn);
                } else {
                    box.getChildren().addAll(viewBtn, closeBtn, delBtn);
                }
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                AdoptionListing l = empty ? null : getTableRow().getItem();
                if (empty || l == null) setGraphic(null);
                else {
                    approveBtn.setDisable(AdoptionListing.STATUS_ADOPTED.equals(l.getStatus()));
                    closeBtn.setDisable(AdoptionListing.STATUS_CLOSED.equals(l.getStatus())
                            || AdoptionListing.STATUS_ADOPTED.equals(l.getStatus()));
                    setGraphic(box);
                }
            }
        });

        t.getColumns().addAll(
                photoCol,
                col("Listing ID", 115, AdoptionListing::getPetId),
                col("Pet", 115, AdoptionListing::getPetName),
                col("Type / Breed", 130, l -> l.getPetType() + (l.getBreed().isBlank() ? "" : " • " + l.getBreed())),
                col("Owner", 125, AdoptionListing::getOwnerName),
                col("City", 105, AdoptionListing::getCity),
                statusCol,
                col("Submitted", 100, l -> formatDate(l.getCreatedAt())),
                actCol
        );
        return t;
    }

    private TableView<AdoptionRequest> createRequestsTable() {
        TableView<AdoptionRequest> t = new TableView<>();
        t.setMinWidth(0);
        t.setMaxWidth(Double.MAX_VALUE);
        t.setPrefHeight(400);
        t.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        t.setPlaceholder(new Label("No adoption requests yet."));
        AdminUiStyle.installTableDesign(t, 48);

        TableColumn<AdoptionRequest, String> statusCol = col("Status", 132, AdoptionRequest::getStatusDisplayLabel);
        statusCol.setMinWidth(118);
        statusCol.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null || status.isBlank()) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String up = status.toUpperCase();
                    String[] colors = up.contains("COMPLET") ? new String[]{"#DCFCE7", "#166534"}
                            : up.contains("APPROV") ? new String[]{"#DBEAFE", "#1D4ED8"}
                            : up.contains("REJECT") || up.contains("CANCEL") ? new String[]{"#FEE2E2", "#991B1B"}
                            : new String[]{"#FEF3C7", "#92400E"};
                    setText(null);
                    setGraphic(AdminUiStyle.pillBadge(status, colors[0], colors[1]));
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<AdoptionRequest, Void> actCol = new TableColumn<>("Actions");
        actCol.setPrefWidth(332);
        actCol.setMinWidth(316);
        actCol.setCellFactory(c -> new TableCell<>() {
            private final Button viewBtn = new Button("View");
            private final Button appBtn = new Button("Approve");
            private final Button rejBtn = new Button("Reject");
            private final Button doneBtn = new Button("Mark Completed");
            private final HBox box = new HBox(5, viewBtn, appBtn, rejBtn, doneBtn);
            {
                box.setAlignment(Pos.CENTER_LEFT);
                AdminUiStyle.styleRowButton(viewBtn, AdminUiStyle.ACCENT_BLUE);
                AdminUiStyle.styleRowButton(appBtn, AdminUiStyle.PRIMARY_TEAL);
                AdminUiStyle.styleRowButton(rejBtn, AdminUiStyle.ERROR_CORAL);
                AdminUiStyle.styleRowButton(doneBtn, AdminUiStyle.SUCCESS_GREEN);

                viewBtn.setOnAction(e -> showRequestModal(getTableRow().getItem()));
                appBtn.setOnAction(e -> {
                    AdoptionRequest r = getTableRow().getItem();
                    if (r == null) return;
                    controller.adminApproveRequest(r, "Approved by Admin.").whenComplete((v, ex) ->
                            Platform.runLater(() -> handleResult(ex, "Adoption request approved.")));
                });
                rejBtn.setOnAction(e -> {
                    AdoptionRequest r = getTableRow().getItem();
                    if (r == null) return;
                    promptText("Reject Adoption Request", "Admin note for " + r.getRequestId() + ":", note ->
                            controller.adminRejectRequest(r, note).whenComplete((v, ex) ->
                                    Platform.runLater(() -> handleResult(ex, "Adoption request rejected."))));
                });
                doneBtn.setOnAction(e -> {
                    AdoptionRequest r = getTableRow().getItem();
                    if (r == null) return;
                    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                            "Mark adoption " + r.getRequestId() + " for " + r.getPetName() + " as COMPLETED?\n"
                                    + "This will atomically set the listing status to ADOPTED.",
                            ButtonType.OK, ButtonType.CANCEL);
                    confirm.showAndWait().ifPresent(b -> {
                        if (b == ButtonType.OK) {
                            controller.adminCompleteAdoption(r, "Adoption completed and verified by Admin.")
                                    .whenComplete((v, ex) -> Platform.runLater(() ->
                                            handleResult(ex, "Adoption completed! Listing marked ADOPTED.")));
                        }
                    });
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                AdoptionRequest r = empty ? null : getTableRow().getItem();
                if (empty || r == null) setGraphic(null);
                else {
                    boolean finished = AdoptionRequest.STATUS_COMPLETED.equals(r.getStatus())
                            || AdoptionRequest.STATUS_REJECTED.equals(r.getStatus())
                            || AdoptionRequest.STATUS_CANCELLED.equals(r.getStatus());
                    appBtn.setDisable(finished);
                    rejBtn.setDisable(finished);
                    doneBtn.setDisable(finished);
                    setGraphic(box);
                }
            }
        });

        t.getColumns().addAll(
                col("Request ID", 115, AdoptionRequest::getRequestId),
                col("Pet", 115, r -> r.getPetName() + " (" + r.getPetId() + ")"),
                col("Applicant", 130, AdoptionRequest::getApplicantName),
                col("Contact", 115, AdoptionRequest::getApplicantContact),
                col("Housing", 115, AdoptionRequest::getHousingType),
                col("City", 95, AdoptionRequest::getCity),
                statusCol,
                col("Submitted", 100, r -> formatDate(r.getCreatedAt())),
                actCol
        );
        return t;
    }

    private void showListingModal(AdoptionListing l) {
        if (l == null) return;
        Stage modal = new Stage();
        modal.initModality(Modality.APPLICATION_MODAL);
        modal.setTitle("Listing Details — " + l.getPetId());
        FlowPane gallery = new FlowPane(8, 8);
        for (String url : l.getImages()) {
            Image img = imageCache.computeIfAbsent(url, u -> new Image(u, 220, 170, true, true, true));
            ImageView iv = new ImageView(img);
            iv.setFitWidth(180);
            iv.setFitHeight(140);
            iv.setPreserveRatio(true);
            gallery.getChildren().add(iv);
        }
        String text = "Listing ID: " + l.getPetId()
                + "\nStatus: " + l.getStatusDisplayLabel()
                + "\nOwner: " + l.getOwnerName() + " (UID: " + l.getOwnerId() + ")"
                + "\nContact: " + l.getContactNumber() + " (" + l.getPreferredContactMethod() + ")"
                + "\nPet: " + l.getPetName() + " | " + l.getPetType() + " • " + l.getBreed()
                + "\nAge / Gender / Color / Weight: " + l.getAge() + " / " + l.getGender()
                + " / " + l.getColor() + " / " + l.getWeight()
                + "\nVaccination: " + l.getVaccinationStatus() + " | Health: " + l.getHealthCondition()
                + " | Neutered: " + l.getNeuteredSpayed()
                + "\nLocation: " + l.getDisplayLocation()
                + "\n\nReason:\n" + l.getAdoptionReason()
                + "\n\nPersonality:\n" + l.getPersonality()
                + "\n\nSpecial Care:\n" + l.getSpecialCare()
                + (l.getRejectionReason().isBlank() ? "" : "\n\nRejection Reason:\n" + l.getRejectionReason())
                + (l.getAdminNotes().isBlank() ? "" : "\n\nAdmin Notes:\n" + l.getAdminNotes());
        TextArea area = new TextArea(text);
        area.setEditable(false);
        area.setWrapText(true);
        area.setPrefRowCount(13);
        VBox box = new VBox(12, gallery, area);
        box.setPadding(new Insets(16));
        modal.setScene(new Scene(new ScrollPane(box), 640, 560));
        modal.showAndWait();
    }

    private void showRequestModal(AdoptionRequest r) {
        if (r == null) return;
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setTitle("Adoption Request Details");
        a.setHeaderText(r.getRequestId() + " — " + r.getStatusDisplayLabel());
        a.setContentText("Pet: " + r.getPetName() + " (" + r.getPetId() + ")"
                + "\nApplicant: " + r.getApplicantName()
                + "\nContact: " + r.getApplicantContact() + " | Email: " + r.getApplicantEmail()
                + "\nAddress: " + r.getApplicantAddress() + ", " + r.getCity()
                + "\nHousing: " + r.getHousingType()
                + "\nPrevious Experience: " + r.getPreviousPetExperience()
                + "\nHome Verification Ready: " + (r.isHomeVerificationReady() ? "Yes" : "No")
                + "\n\nReason:\n" + r.getAdoptionReason()
                + (r.getOwnerRemarks().isBlank() ? "" : "\n\nOwner Remarks:\n" + r.getOwnerRemarks())
                + (r.getAdminNotes().isBlank() ? "" : "\n\nAdmin Notes:\n" + r.getAdminNotes()));
        a.showAndWait();
    }

    private void handleResult(Throwable ex, String successMsg) {
        if (ex != null) {
            Alert a = new Alert(Alert.AlertType.ERROR, FirebaseAuthService.extractUserMessage(ex));
            a.showAndWait();
        } else {
            statusLabel.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#15803D;");
            statusLabel.setText(successMsg);
            loadAll(true);
        }
    }

    private void promptText(String title, String header, java.util.function.Consumer<String> onOk) {
        TextInputDialog d = new TextInputDialog();
        d.setTitle(title);
        d.setHeaderText(header);
        d.showAndWait().ifPresent(val -> {
            if (!val.isBlank()) onOk.accept(val.trim());
        });
    }

    private VBox statCard(String title, Label value, String borderColor) {
        Label t = new Label(title);
        t.setStyle("-fx-font-size:12.5px;-fx-text-fill:#64748B;");
        value.setStyle("-fx-font-size:24px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");
        VBox card = new VBox(8, t, value);
        card.setPadding(new Insets(14));
        card.setMinWidth(130);
        card.setStyle("-fx-background-color:white;-fx-background-radius:12;-fx-border-color:" + borderColor
                + ";-fx-border-width:2;-fx-border-radius:12;");
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private <T> TableColumn<T, String> col(String title, double w, java.util.function.Function<T, String> fn) {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setPrefWidth(w);
        c.setCellValueFactory(v -> new SimpleStringProperty(v.getValue() == null ? "" : fn.apply(v.getValue())));
        return c;
    }

    private String buttonStyle(boolean primary) {
        return primary
                ? "-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-weight:bold;-fx-background-radius:8;-fx-padding:8 14;-fx-cursor:hand;"
                : "-fx-background-color:white;-fx-text-fill:" + DARK_GREEN + ";-fx-font-weight:bold;-fx-border-color:#CBD5E1;-fx-border-radius:8;-fx-background-radius:8;-fx-padding:8 14;-fx-cursor:hand;";
    }

    private static String formatDate(String iso) {
        if (iso == null || iso.isBlank()) return "—";
        try { return DATE_FMT.format(Instant.parse(iso)); }
        catch (Exception ignored) { return iso.length() >= 10 ? iso.substring(0, 10) : iso; }
    }
}
