package com.techyuva.view.User;

import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.controller.EmergencyContactController;
import com.techyuva.controller.LostFoundController;
import com.techyuva.model.LostFoundReport;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.util.Duration;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class LostFoundPage {

    private static final String GREEN = "#16815F";
    private static final String DARK_GREEN = "#10543F";
    private static final String MINT = "#E5F4E9";
    private static final String BG = "#F3FAF5";
    private static final String BORDER = "#D4E9DC";
    private static final String TEXT = "#26352D";
    private static final String RED = "#DC2626";
    private static final String BLUE = "#2563EB";
    private static final int AUTO_REFRESH_SECONDS = 45;

    private final LostFoundController controller = new LostFoundController();
    private final Map<String, Image> imageCache = new HashMap<>();

    private List<LostFoundReport> allReports = new ArrayList<>();
    private String activeTab = "ALL"; // ALL, FOUND, LOST
    private boolean updatingLocationItems = false;

    private TextField searchField;
    private ComboBox<String> animalFilter;
    private ComboBox<String> statusFilter;
    private ComboBox<String> locationFilter;

    private Button allTab;
    private Button foundTab;
    private Button lostTab;

    private TilePane lostGrid;
    private TilePane foundGrid;
    private TilePane completedGrid;
    private VBox lostSection;
    private VBox foundSection;
    private VBox completedSection;
    private Label lostEmptyLabel;
    private Label foundEmptyLabel;
    private Label syncStatusLabel;
    private Label toastLabel;
    private boolean showingErrorToast = false;
    private PauseTransition toastAutoHide;

    public Scene getLostFoundScene(Runnable backToHome) {
        searchField = new TextField();
        searchField.setPromptText("Search pet name, breed or location...");
        searchField.setPrefHeight(42);
        searchField.setStyle(inputStyle());

        animalFilter = combo("All Animals", LostFoundController.FILTER_ANIMAL_TYPES);
        statusFilter = combo("All Status", LostFoundController.FILTER_STATUS_OPTIONS);
        locationFilter = combo("All Locations", "All Locations");

        Button searchButton = new Button("⌕ Search");
        searchButton.setStyle(buttonStyle(true));
        Button resetButton = new Button("Reset");
        resetButton.setStyle(buttonStyle(false));

        HBox filters = new HBox(10, searchField, animalFilter, statusFilter, locationFilter,
                searchButton, resetButton);
        filters.setAlignment(Pos.CENTER_LEFT);
        filters.setFillHeight(true);
        HBox.setHgrow(searchField, Priority.ALWAYS);
        animalFilter.setPrefWidth(135);
        statusFilter.setPrefWidth(135);
        locationFilter.setPrefWidth(155);
        searchField.setPrefWidth(320);
        searchField.setMinWidth(180);

        lostGrid = createGrid();
        foundGrid = createGrid();
        completedGrid = createGrid();

        lostEmptyLabel = createEmptyStateLabel("No lost pets found.",
                "Try a different search or filter, or report a lost pet above.");
        foundEmptyLabel = createEmptyStateLabel("No found pets found.",
                "Try a different search or filter, or report a found pet above.");

        lostSection = petSection("🔴  Lost Pets", "Pets reported as lost by their owners", BG, lostGrid, lostEmptyLabel);
        foundSection = petSection("🐾  Found Pets", "Pets found and waiting for their owners", BG, foundGrid, foundEmptyLabel);
        completedSection = petSection("💙  Reunited & Completed Reports",
                "Resolved reports kept for community updates and owner management", "#EFF6FF", completedGrid, null);
        completedSection.setVisible(false);
        completedSection.setManaged(false);

        syncStatusLabel = new Label("Loading Lost & Found reports from Firebase...");
        syncStatusLabel.setStyle("-fx-font-size:12px;-fx-text-fill:#526C60;-fx-font-weight:bold;");

        toastLabel = new Label("");
        toastLabel.setWrapText(true);
        toastLabel.setMaxWidth(Double.MAX_VALUE);
        toastLabel.setVisible(false);
        toastLabel.setManaged(false);

        Button refreshButton = new Button("↻ Refresh");
        refreshButton.setStyle(buttonStyle(false));
        refreshButton.setOnAction(e -> refreshReports(true));

        Region syncSpacer = new Region();
        HBox.setHgrow(syncSpacer, Priority.ALWAYS);
        HBox syncRow = new HBox(10, syncStatusLabel, syncSpacer, refreshButton);
        syncRow.setAlignment(Pos.CENTER_LEFT);

        // Live filtering + Enter + Search + Reset
        searchField.textProperty().addListener((obs, o, n) -> applyFiltersAndRender());
        searchField.setOnAction(e -> applyFiltersAndRender());
        animalFilter.valueProperty().addListener((obs, o, n) -> applyFiltersAndRender());
        statusFilter.valueProperty().addListener((obs, o, n) -> {
            if ("Found".equalsIgnoreCase(n)) {
                setActiveTab("FOUND", false);
            } else if ("Lost".equalsIgnoreCase(n)) {
                setActiveTab("LOST", false);
            } else {
                setActiveTab("ALL", false);
            }
            applyFiltersAndRender();
        });
        locationFilter.valueProperty().addListener((obs, o, n) -> {
            if (!updatingLocationItems) {
                applyFiltersAndRender();
            }
        });
        searchButton.setOnAction(e -> applyFiltersAndRender());
        resetButton.setOnAction(e -> {
            searchField.clear();
            animalFilter.setValue("All Animals");
            statusFilter.setValue("All Status");
            locationFilter.setValue("All Locations");
            setActiveTab("ALL", false);
            applyFiltersAndRender();
        });

        Button reportLost = new Button("📣 Report Lost Pet");
        reportLost.setPrefSize(205, 40);
        reportLost.setMinWidth(185);
        reportLost.setMaxWidth(230);
        String lostNormal = "-fx-background-color:" + RED + ";-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-cursor:hand;-fx-padding:8px 16px;";
        String lostHover = "-fx-background-color:#B91C1C;-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-cursor:hand;-fx-padding:8px 16px;";
        DropShadow lostShadow = new DropShadow(8, 0, 2, Color.rgb(220, 38, 38, 0.22));
        DropShadow lostHoverShadow = new DropShadow(12, 0, 4, Color.rgb(185, 28, 28, 0.34));
        reportLost.setStyle(lostNormal);
        reportLost.setEffect(lostShadow);
        reportLost.setOnMouseEntered(e -> { reportLost.setStyle(lostHover); reportLost.setEffect(lostHoverShadow); });
        reportLost.setOnMouseExited(e -> { reportLost.setStyle(lostNormal); reportLost.setEffect(lostShadow); });
        reportLost.setOnAction(e -> openReportDialog(LostFoundReport.TYPE_LOST, null));

        Button reportFound = new Button("🐾 Report Found Pet");
        reportFound.setPrefSize(205, 40);
        reportFound.setMinWidth(185);
        reportFound.setMaxWidth(230);
        String foundNormal = "-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-cursor:hand;-fx-padding:8px 16px;";
        String foundHover = "-fx-background-color:" + DARK_GREEN + ";-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-cursor:hand;-fx-padding:8px 16px;";
        DropShadow foundShadow = new DropShadow(8, 0, 2, Color.rgb(16, 84, 63, 0.22));
        DropShadow foundHoverShadow = new DropShadow(12, 0, 4, Color.rgb(16, 84, 63, 0.36));
        reportFound.setStyle(foundNormal);
        reportFound.setEffect(foundShadow);
        reportFound.setOnMouseEntered(e -> { reportFound.setStyle(foundHover); reportFound.setEffect(foundHoverShadow); });
        reportFound.setOnMouseExited(e -> { reportFound.setStyle(foundNormal); reportFound.setEffect(foundShadow); });
        reportFound.setOnAction(e -> openReportDialog(LostFoundReport.TYPE_FOUND, null));

        HBox reportButtonsRow = new HBox(12, reportLost, reportFound);
        reportButtonsRow.setAlignment(Pos.CENTER_LEFT);

        VBox reportCard = new VBox(12,
                text("Report a Lost or Found Pet", 19, true, DARK_GREEN),
                text("Help bring them home!", 13, false, TEXT),
                reportButtonsRow);
        reportCard.setPadding(new Insets(18));
        reportCard.setStyle("-fx-background-color:linear-gradient(to right,#E8F8D9,#D9F5E5);"
                + "-fx-background-radius:16px;");

        VBox tipsCard = infoCard("💡 Tips to Reunite Pets",
                "✓ Check nearby areas regularly\n"
                + "✓ Share clear photos\n"
                + "✓ Mention exact location and date\n"
                + "✓ Check with local shelters\n"
                + "✓ Share with your community");

        HBox reportAndTips = new HBox(14, reportCard, tipsCard);
        reportAndTips.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(reportCard, Priority.ALWAYS);
        reportCard.setMaxWidth(Double.MAX_VALUE);
        tipsCard.setPrefWidth(300);
        tipsCard.setMinWidth(260);

        HBox statusTabs = new HBox(10);
        allTab = new Button("All Pets (0)");
        foundTab = new Button("Found Pets (0)");
        lostTab = new Button("Lost Pets (0)");
        for (Button tab : Arrays.asList(allTab, foundTab, lostTab)) {
            tab.setMaxWidth(Double.MAX_VALUE);
            tab.setStyle(buttonStyle(false));
            HBox.setHgrow(tab, Priority.ALWAYS);
        }
        allTab.setStyle(buttonStyle(true));
        allTab.setOnAction(e -> {
            setActiveTab("ALL", true);
            applyFiltersAndRender();
        });
        foundTab.setOnAction(e -> {
            setActiveTab("FOUND", true);
            applyFiltersAndRender();
        });
        lostTab.setOnAction(e -> {
            setActiveTab("LOST", true);
            applyFiltersAndRender();
        });
        statusTabs.getChildren().setAll(allTab, foundTab, lostTab);

        VBox lists = new VBox(14, syncRow, toastLabel, filters, statusTabs, lostSection, foundSection, completedSection);
        lists.setMinWidth(0);
        lists.setFillWidth(true);

        VBox titleBox = new VBox(5,
                text("Lost & Found", 28, true, DARK_GREEN),
                text("Help reunite pets with their families. Search lost and found animals.", 13, false, "#688177"));

        HBox header = new HBox(titleBox);
        header.setAlignment(Pos.CENTER_LEFT);

        VBox main = new VBox(18, header, reportAndTips, lists);
        main.setPadding(new Insets(22));
        main.setStyle("-fx-background-color:" + BG + ";");

        ScrollPane scroll = new ScrollPane(main);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setStyle("-fx-background:" + BG + ";-fx-background-color:" + BG + ";-fx-padding:0;");

        VBox sidebar = Sidebar.create("Lost & Found");

        HBox root = new HBox(0, sidebar, scroll);
        HBox.setHgrow(scroll, Priority.ALWAYS);
        root.setStyle("-fx-background-color:" + BG + ";");

        Scene scene = com.techyuva.view.Login.NavigationManager.createSizedScene(root);

        // Cleanly stop polling whenever the user leaves this page or logs out
        root.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (oldScene != null && newScene == null) {
                stopAutoRefresh();
            }
        });
        scene.windowProperty().addListener((obs, oldWin, newWin) -> {
            if (oldWin != null && newWin == null) {
                stopAutoRefresh();
            }
        });

        refreshReports(false);
        startAutoRefresh();

        return scene;
    }

    public void stopAutoRefresh() {
        controller.stopAutoRefresh();
    }

    private void startAutoRefresh() {
        controller.startAutoRefresh(
                AUTO_REFRESH_SECONDS,
                reports -> Platform.runLater(() -> onReportsLoaded(reports, false)),
                err -> Platform.runLater(() ->
                        syncStatusLabel.setText("Auto-sync delayed: " + err))
        );
    }

    private void refreshReports(boolean userInitiated) {
        if (userInitiated) {
            syncStatusLabel.setText("Refreshing Lost & Found reports...");
        }
        controller.fetchAllReports().whenComplete((reports, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                String msg = FirebaseAuthService.extractUserMessage(ex);
                syncStatusLabel.setText("Unable to load reports: " + msg);
                showToast("Firebase connection error: " + msg, true);
                applyFiltersAndRender();
                return;
            }
            onReportsLoaded(reports, userInitiated);
        }));
    }

    private void onReportsLoaded(List<LostFoundReport> reports, boolean userInitiated) {
        this.allReports = reports != null ? new ArrayList<>(reports) : new ArrayList<>();
        updateLocationDropdown(this.allReports);
        updateTabCounts(this.allReports);
        applyFiltersAndRender();

        long active = LostFoundController.countActive(this.allReports);
        syncStatusLabel.setText("Live synced • " + active + " active report"
                + (active == 1 ? "" : "s") + " (updates every " + AUTO_REFRESH_SECONDS + "s)");
        if (showingErrorToast) {
            hideToast();
        }
        if (userInitiated) {
            showToast("Lost & Found list refreshed.", false);
        }
    }

    private void updateLocationDropdown(List<LostFoundReport> reports) {
        String current = locationFilter.getValue();
        List<String> locations = LostFoundController.extractUniqueLocations(reports);
        if (locationFilter.getItems().equals(locations)) {
            return;
        }
        updatingLocationItems = true;
        try {
            locationFilter.getItems().setAll(locations);
            if (current != null && locations.contains(current)) {
                locationFilter.setValue(current);
            } else {
                locationFilter.setValue("All Locations");
            }
        } finally {
            updatingLocationItems = false;
        }
    }

    private void updateTabCounts(List<LostFoundReport> reports) {
        long allActive = LostFoundController.countActive(reports);
        long foundActive = LostFoundController.countActiveFound(reports);
        long lostActive = LostFoundController.countActiveLost(reports);
        allTab.setText("All Pets (" + allActive + ")");
        foundTab.setText("Found Pets (" + foundActive + ")");
        lostTab.setText("Lost Pets (" + lostActive + ")");
    }

    private void setActiveTab(String tab, boolean syncStatusCombo) {
        this.activeTab = tab;
        allTab.setStyle(buttonStyle("ALL".equals(tab)));
        foundTab.setStyle(buttonStyle("FOUND".equals(tab)));
        lostTab.setStyle(buttonStyle("LOST".equals(tab)));
        if (syncStatusCombo) {
            switch (tab) {
                case "FOUND" -> statusFilter.setValue("Found");
                case "LOST" -> statusFilter.setValue("Lost");
                default -> statusFilter.setValue("All Status");
            }
        }
    }

    private void applyFiltersAndRender() {
        String query = searchField.getText();
        String animal = animalFilter.getValue();
        String status = statusFilter.getValue();
        String location = locationFilter.getValue();

        List<LostFoundReport> filteredActive = LostFoundController.filterReports(
                allReports, query, animal, status, location, true);

        List<LostFoundReport> lostList = new ArrayList<>();
        List<LostFoundReport> foundList = new ArrayList<>();
        for (LostFoundReport r : filteredActive) {
            if (LostFoundReport.STATUS_LOST.equals(r.getStatus())) {
                lostList.add(r);
            } else if (LostFoundReport.STATUS_FOUND.equals(r.getStatus())) {
                foundList.add(r);
            }
        }

        lostGrid.getChildren().clear();
        for (LostFoundReport r : lostList) {
            lostGrid.getChildren().add(createPetCard(r));
        }
        lostEmptyLabel.setVisible(lostList.isEmpty());
        lostEmptyLabel.setManaged(lostList.isEmpty());

        foundGrid.getChildren().clear();
        for (LostFoundReport r : foundList) {
            foundGrid.getChildren().add(createPetCard(r));
        }
        foundEmptyLabel.setVisible(foundList.isEmpty());
        foundEmptyLabel.setManaged(foundList.isEmpty());

        boolean showLost = !"FOUND".equals(activeTab);
        boolean showFound = !"LOST".equals(activeTab);
        lostSection.setVisible(showLost);
        lostSection.setManaged(showLost);
        foundSection.setVisible(showFound);
        foundSection.setManaged(showFound);

        // Completed / Reunited / Returned / Closed reports
        List<LostFoundReport> completed = allReports.stream()
                .filter(LostFoundReport::isCompleted)
                .toList();
        completedGrid.getChildren().clear();
        for (LostFoundReport r : completed) {
            completedGrid.getChildren().add(createPetCard(r));
        }
        boolean showCompleted = !completed.isEmpty();
        completedSection.setVisible(showCompleted);
        completedSection.setManaged(showCompleted);
    }

    private TilePane createGrid() {
        TilePane grid = new TilePane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPrefColumns(3);
        grid.setPrefTileWidth(260);
        grid.setMinWidth(0);
        grid.setMaxWidth(Double.MAX_VALUE);
        grid.setAlignment(Pos.TOP_LEFT);

        grid.widthProperty().addListener((obs, oldWidth, newWidth) -> resizeGridCards(grid));
        grid.getChildren().addListener((javafx.collections.ListChangeListener<javafx.scene.Node>) change -> {
            resizeGridCards(grid);
        });
        return grid;
    }

    private void resizeGridCards(TilePane grid) {
        double available = grid.getWidth() - 28;
        double tileWidth = (available - grid.getHgap() * 2) / 3.0;
        if (tileWidth >= 210) {
            grid.setPrefTileWidth(tileWidth);
            for (javafx.scene.Node node : grid.getChildren()) {
                if (node instanceof VBox card) {
                    card.setPrefWidth(tileWidth);
                    card.setMinWidth(0);
                    card.setMaxWidth(Double.MAX_VALUE);
                }
            }
        }
    }

    private VBox petSection(String title, String subtitle, String background, TilePane grid, Label emptyLabel) {
        VBox headerText = new VBox(3,
                text(title, 19, true, DARK_GREEN),
                text(subtitle, 12, false, "#688177"));
        VBox section = new VBox(12, headerText, grid);
        if (emptyLabel != null) {
            section.getChildren().add(emptyLabel);
        }
        section.setPadding(new Insets(16));
        section.setStyle("-fx-background-color:" + background + ";-fx-background-radius:16px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:16px;");
        section.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.06)));
        return section;
    }

    private VBox createPetCard(LostFoundReport report) {
        ImageView petImage = loadRemoteImage(report.getPhotoUrl(), 360, 142);
        petImage.setPreserveRatio(true);
        petImage.setSmooth(true);

        StackPane photoPane = new StackPane(petImage);
        photoPane.setAlignment(Pos.CENTER);
        photoPane.setMinHeight(150);
        photoPane.setPrefHeight(150);
        photoPane.setMaxHeight(150);
        photoPane.setStyle("-fx-background-color:" + MINT + ";-fx-background-radius:10px;");
        petImage.fitWidthProperty().bind(photoPane.widthProperty().subtract(8));
        petImage.setFitHeight(142);

        Label statusBadge = new Label(report.getDisplayStatus().toUpperCase());
        statusBadge.setStyle("-fx-background-color:" + statusBadgeColor(report.getStatus())
                + ";-fx-text-fill:white;-fx-font-weight:bold;-fx-font-size:10px;"
                + "-fx-padding:4px 9px;-fx-background-radius:7px;");
        StackPane.setAlignment(statusBadge, Pos.TOP_LEFT);
        StackPane.setMargin(statusBadge, new Insets(7));
        photoPane.getChildren().add(statusBadge);

        if (report.isVerified()) {
            Label verifiedBadge = new Label("✓ VERIFIED");
            verifiedBadge.setStyle("-fx-background-color:#0F766E;-fx-text-fill:white;"
                    + "-fx-font-weight:bold;-fx-font-size:10px;-fx-padding:4px 8px;-fx-background-radius:7px;");
            StackPane.setAlignment(verifiedBadge, Pos.TOP_RIGHT);
            StackPane.setMargin(verifiedBadge, new Insets(7));
            photoPane.getChildren().add(verifiedBadge);
        }

        Label nameLabel = new Label(report.getDisplayTitle());
        nameLabel.setStyle("-fx-font-size:17px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");
        nameLabel.setWrapText(true);

        StringBuilder meta = new StringBuilder("🐾 ").append(report.getAnimalType());
        if (report.getBreed() != null) meta.append("  •  ").append(report.getBreed());
        if (report.getAge() != null) meta.append("  •  ").append(report.getAge());
        Label details = new Label(meta.toString());
        details.setWrapText(true);
        details.setStyle("-fx-font-size:12px;-fx-text-fill:#688177;");

        String extraLine = report.getGender() != null ? "Gender: " + report.getGender() + "  •  " : "";
        Label place = new Label("📍 " + report.getLocation());
        place.setWrapText(true);
        place.setStyle("-fx-font-size:12px;-fx-text-fill:#526C60;");

        Label dateLabel = new Label("◷ " + extraLine
                + (report.isLostType() ? "Lost on " : "Found on ") + report.getEventDate());
        dateLabel.setWrapText(true);
        dateLabel.setStyle("-fx-font-size:11px;-fx-text-fill:#526C60;");

        Label phoneLabel = new Label("📞 " + report.getContactPhone());
        phoneLabel.setStyle("-fx-font-size:11.5px;-fx-font-weight:bold;-fx-text-fill:" + GREEN + ";");

        Label shortDesc = new Label(shorten(report.getDescription(), 80));
        shortDesc.setWrapText(true);
        shortDesc.setStyle("-fx-font-size:11.5px;-fx-text-fill:#688177;");

        Button detailsButton = new Button("◉ View Details");
        detailsButton.setMaxWidth(Double.MAX_VALUE);
        detailsButton.setStyle(buttonStyle(true));
        detailsButton.setOnAction(e -> showPetDetails(report));

        VBox card = new VBox(8, photoPane, nameLabel, details, place, dateLabel, phoneLabel, shortDesc, detailsButton);
        card.setPadding(new Insets(12));
        card.setPrefWidth(260);
        card.setMinWidth(0);
        card.setMaxWidth(Double.MAX_VALUE);
        card.setFillWidth(true);
        String cardNormal = "-fx-background-color:white;-fx-background-radius:14px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:14px;-fx-cursor:hand;";
        String cardHover = "-fx-background-color:white;-fx-background-radius:14px;"
                + "-fx-border-color:" + GREEN + ";-fx-border-width:1.3px;-fx-border-radius:14px;-fx-cursor:hand;";
        DropShadow normalShadow = new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.07));
        DropShadow hoverShadow = new DropShadow(16, 0, 6, Color.rgb(16, 84, 63, 0.16));
        card.setStyle(cardNormal);
        card.setEffect(normalShadow);
        card.setOnMouseEntered(e -> { card.setStyle(cardHover); card.setEffect(hoverShadow); });
        card.setOnMouseExited(e -> { card.setStyle(cardNormal); card.setEffect(normalShadow); });
        card.setOnMouseClicked(e -> {
            if (e.getTarget() == detailsButton) return;
            showPetDetails(report);
        });

        photoPane.setMinWidth(0);
        photoPane.prefWidthProperty().bind(card.widthProperty().subtract(24));
        photoPane.maxWidthProperty().bind(card.widthProperty().subtract(24));
        return card;
    }

    // -------------------------------------------------------------------------
    // REPORT LOST / FOUND / EDIT DIALOG
    // -------------------------------------------------------------------------

    private void openReportDialog(String reportType, LostFoundReport existing) {
        boolean isEdit = existing != null;
        boolean isLost = isEdit ? existing.isLostType() : LostFoundReport.TYPE_LOST.equals(reportType);

        if (!SessionManager.getInstance().isAuthenticated()) {
            showAlert(Alert.AlertType.WARNING, "Sign In Required",
                    "Please sign in before submitting or editing a Lost & Found report.");
            return;
        }

        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        if (Home.primaryStage != null) {
            dialog.initOwner(Home.primaryStage);
        }
        dialog.setTitle(isEdit
                ? "Edit " + (isLost ? "Lost" : "Found") + " Pet Report"
                : (isLost ? "Report a Lost Pet" : "Report a Found Pet"));

        Label heading = new Label(isEdit
                ? "Edit Report — " + existing.getReportId()
                : (isLost ? "📣 Report a Lost Pet" : "🐾 Report a Found Pet"));
        heading.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");

        Label sub = new Label(isLost
                ? "Share your pet's details so the community can help bring them home."
                : "Share details of the found animal to help reunite them with their owner.");
        sub.setStyle("-fx-font-size:12.5px;-fx-text-fill:#688177;");
        sub.setWrapText(true);

        TextField petNameField = field("Pet name (required)");
        ComboBox<String> animalBox = combo("Dog", LostFoundController.ANIMAL_TYPES);
        TextField breedField = field(isLost ? "Breed (optional)" : "Breed (if known)");
        ComboBox<String> genderBox = combo("Unknown", LostFoundController.GENDER_OPTIONS);
        TextField ageField = field(isLost ? "Age (e.g. 2 years)" : "Estimated age (optional)");
        TextField colorField = field("Color (e.g. Golden / Black & White)");
        TextField marksField = field("Identification marks / collar details (optional)");
        TextField locationField = field(isLost ? "Last seen location (required)" : "Found location (required)");
        DatePicker datePicker = new DatePicker(LocalDate.now());
        datePicker.setMaxWidth(Double.MAX_VALUE);
        datePicker.setPrefHeight(38);
        TextField phoneField = field("Contact phone number (e.g. 9876543210)");
        TextArea descArea = new TextArea();
        descArea.setPromptText("Additional description (behavior, condition, landmarks...)");
        descArea.setWrapText(true);
        descArea.setPrefRowCount(3);
        descArea.setStyle(inputStyle());

        if (isEdit) {
            petNameField.setText(nullToEmpty(existing.getPetName()));
            animalBox.setValue(existing.getAnimalType() != null ? existing.getAnimalType() : "Dog");
            breedField.setText(nullToEmpty(existing.getBreed()));
            genderBox.setValue(existing.getGender() != null ? existing.getGender() : "Unknown");
            ageField.setText(nullToEmpty(existing.getAge()));
            colorField.setText(nullToEmpty(existing.getColor()));
            marksField.setText(nullToEmpty(existing.getIdentificationMarks()));
            locationField.setText(nullToEmpty(existing.getLocation()));
            try {
                if (existing.getEventDate() != null && !"Unknown".equals(existing.getEventDate())) {
                    datePicker.setValue(LocalDate.parse(existing.getEventDate()));
                }
            } catch (Exception ignored) { }
            phoneField.setText(nullToEmpty(existing.getContactPhone()));
            descArea.setText(nullToEmpty(existing.getDescription()));
        }

        // Photo selection + preview
        final File[] selectedPhoto = new File[1];
        ImageView previewView = isEdit
                ? loadRemoteImage(existing.getPhotoUrl(), 170, 115)
                : new ImageView();
        previewView.setFitWidth(170);
        previewView.setFitHeight(115);
        previewView.setPreserveRatio(true);

        Label placeholder = new Label("📷\nNo photo selected");
        placeholder.setStyle("-fx-text-fill:#688177;-fx-font-size:12px;");
        placeholder.setVisible(!isEdit);

        StackPane previewBox = new StackPane(previewView, placeholder);
        previewBox.setMinHeight(125);
        previewBox.setPrefHeight(125);
        previewBox.setAlignment(Pos.CENTER);
        previewBox.setStyle("-fx-background-color:#F7FCF9;-fx-border-color:#B9D5C6;"
                + "-fx-border-style:dashed;-fx-border-radius:10px;-fx-background-radius:10px;");

        Label fileLabel = new Label(isEdit ? "Current uploaded photo (select a new file to replace)" : "No photo selected");
        fileLabel.setStyle("-fx-font-size:11.5px;-fx-text-fill:#526C60;");
        fileLabel.setWrapText(true);

        Button choosePhotoBtn = new Button(isEdit ? "Replace Photograph" : "Upload Pet Photograph");
        choosePhotoBtn.setStyle(buttonStyle(false));
        choosePhotoBtn.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Select Pet Photograph");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                    "Image Files", "*.jpg", "*.jpeg", "*.png", "*.webp"));
            File file = chooser.showOpenDialog(dialog);
            if (file != null) {
                String err = CloudinaryService.validateImageFile(file);
                if (err != null) {
                    showAlert(Alert.AlertType.ERROR, "Invalid Image", err);
                    return;
                }
                selectedPhoto[0] = file;
                previewView.setImage(new Image(file.toURI().toString(), 170, 115, true, true));
                placeholder.setVisible(false);
                fileLabel.setText("Selected: " + file.getName());
            }
        });

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        int row = 0;
        if (isLost) {
            grid.add(labeled("Pet Name *", petNameField), 0, row);
            grid.add(labeled("Animal Type *", animalBox), 1, row);
        } else {
            grid.add(labeled("Animal Type *", animalBox), 0, row);
            grid.add(labeled("Breed (if known)", breedField), 1, row);
        }
        row++;
        if (isLost) {
            grid.add(labeled("Breed", breedField), 0, row);
            grid.add(labeled("Gender", genderBox), 1, row);
            row++;
            grid.add(labeled("Age", ageField), 0, row);
            grid.add(labeled("Color", colorField), 1, row);
        } else {
            grid.add(labeled("Estimated Age", ageField), 0, row);
            grid.add(labeled("Gender (if known)", genderBox), 1, row);
            row++;
            grid.add(labeled("Color", colorField), 0, row);
            grid.add(labeled("Identification Marks", marksField), 1, row);
        }
        row++;
        if (isLost) {
            grid.add(labeled("Identification Marks", marksField), 0, row, 2, 1);
            row++;
        }
        grid.add(labeled(isLost ? "Last Seen Location *" : "Found Location *", locationField), 0, row);
        grid.add(labeled(isLost ? "Last Seen Date *" : "Found Date *", datePicker), 1, row);
        row++;
        grid.add(labeled("Contact Phone Number *", phoneField), 0, row, 2, 1);
        row++;
        grid.add(labeled("Additional Description *", descArea), 0, row, 2, 1);

        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        grid.getColumnConstraints().addAll(c1, c2);

        Label feedback = new Label("");
        feedback.setWrapText(true);
        feedback.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + RED + ";");
        ProgressIndicator progress = new ProgressIndicator();
        progress.setPrefSize(22, 22);
        progress.setVisible(false);
        HBox statusRow = new HBox(8, progress, feedback);
        statusRow.setAlignment(Pos.CENTER_LEFT);

        Button cancelBtn = new Button("Cancel");
        cancelBtn.setStyle(buttonStyle(false));
        cancelBtn.setOnAction(e -> dialog.close());

        Button submitBtn = new Button(isEdit ? "Save Changes" : (isLost ? "Submit Lost Pet Report" : "Submit Found Pet Report"));
        submitBtn.setStyle(isLost ? buttonStyleRed() : buttonStyle(true));

        submitBtn.setOnAction(e -> {
            String eventDate = datePicker.getValue() != null ? datePicker.getValue().toString() : "";
            String petNameVal = petNameField.getText();
            String animalVal = animalBox.getValue();
            String breedVal = breedField.getText();
            String genderVal = genderBox.getValue();
            String ageVal = ageField.getText();
            String colorVal = colorField.getText();
            String marksVal = marksField.getText();
            String locVal = locationField.getText();
            String phoneVal = phoneField.getText();
            String descVal = descArea.getText();

            submitBtn.setDisable(true);
            cancelBtn.setDisable(true);
            choosePhotoBtn.setDisable(true);
            progress.setVisible(true);
            feedback.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + GREEN + ";");
            feedback.setText(selectedPhoto[0] != null
                    ? "Uploading photo to Cloudinary and saving report..."
                    : "Saving changes to Firebase...");

            java.util.concurrent.CompletableFuture<LostFoundReport> future;
            if (isEdit) {
                future = controller.updateOwnReport(existing, petNameVal, animalVal, breedVal, genderVal,
                        ageVal, colorVal, marksVal, locVal, eventDate, phoneVal, descVal, selectedPhoto[0]);
            } else if (isLost) {
                future = controller.submitLostReport(petNameVal, animalVal, breedVal, genderVal,
                        ageVal, colorVal, marksVal, locVal, eventDate, phoneVal, descVal, selectedPhoto[0]);
            } else {
                future = controller.submitFoundReport(animalVal, breedVal, genderVal,
                        ageVal, colorVal, marksVal, locVal, eventDate, phoneVal, descVal, selectedPhoto[0]);
            }

            future.whenComplete((saved, ex) -> Platform.runLater(() -> {
                progress.setVisible(false);
                submitBtn.setDisable(false);
                cancelBtn.setDisable(false);
                choosePhotoBtn.setDisable(false);

                if (ex != null) {
                    String err = FirebaseAuthService.extractUserMessage(ex);
                    feedback.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + RED + ";");
                    feedback.setText(err);
                    return;
                }

                dialog.close();
                showToast((isEdit ? "Report updated: " : "Report submitted: ")
                        + saved.getReportId() + " (" + saved.getDisplayStatus() + ")", false);
                if (!isEdit && isLost) {
                    setActiveTab("ALL", true);
                } else if (!isEdit) {
                    setActiveTab("FOUND", true);
                }
                refreshReports(false);
            }));
        });

        HBox buttons = new HBox(10, cancelBtn, submitBtn);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        VBox photoBlock = new VBox(8,
                labeled("Pet Photograph" + (isEdit ? " (optional replace)" : " *"), previewBox),
                new HBox(10, choosePhotoBtn, fileLabel));
        ((HBox) photoBlock.getChildren().get(1)).setAlignment(Pos.CENTER_LEFT);

        Button autofillBtn = new Button("Autofill");
        autofillBtn.setStyle(buttonStyle(false));
        autofillBtn.setCursor(javafx.scene.Cursor.HAND);
        autofillBtn.setVisible(!isEdit);
        autofillBtn.setManaged(!isEdit);
        autofillBtn.setOnMouseEntered(e -> autofillBtn.setStyle(
                "-fx-background-color:#E7F6EE;-fx-text-fill:" + DARK_GREEN + ";-fx-font-weight:bold;"
                        + "-fx-font-size:13.5px;-fx-border-color:" + GREEN + ";-fx-border-width:1.2px;"
                        + "-fx-border-radius:10px;-fx-background-radius:10px;-fx-padding:11px 18px;-fx-cursor:hand;"));
        autofillBtn.setOnMouseExited(e -> autofillBtn.setStyle(buttonStyle(false)));
        autofillBtn.setOnAction(e -> {
            if (isLost) {
                petNameField.setText("Rocky");
                animalBox.setValue("Dog");
                breedField.setText("Indie");
                genderBox.setValue("Male");
                ageField.setText("3 Years");
                colorField.setText("Brown with white patch");
                marksField.setText("White patch on chest, wearing red collar");
                locationField.setText("FC Road, Pune");
                datePicker.setValue(LocalDate.now().minusDays(1));
                descArea.setText("Friendly brown dog wearing a red collar, last seen near the main gate.");
            } else {
                petNameField.setText("Unknown");
                animalBox.setValue("Cat");
                breedField.setText("Domestic Shorthair");
                genderBox.setValue("Unknown");
                ageField.setText("1 Year");
                colorField.setText("White and grey");
                marksField.setText("Soft white paws, calm and clean coat");
                locationField.setText("Kothrud, Pune");
                datePicker.setValue(LocalDate.now());
                descArea.setText("Calm and healthy cat found near the park, safe and currently with me.");
            }
            if (phoneField.getText() == null || phoneField.getText().isBlank()) {
                var profile = SessionManager.getInstance().getCurrentProfile();
                if (profile != null && profile.getMobileNumber() != null && !profile.getMobileNumber().isBlank()) {
                    phoneField.setText(profile.getMobileNumber().trim());
                } else {
                    phoneField.setText("9876543210");
                }
            }
        });

        HBox headingRow = new HBox(10, heading, new Region(), autofillBtn);
        HBox.setHgrow(headingRow.getChildren().get(1), Priority.ALWAYS);
        headingRow.setAlignment(Pos.CENTER_LEFT);

        VBox body = new VBox(12, headingRow, sub, grid, photoBlock, statusRow, buttons);
        body.setPadding(new Insets(20));
        body.setStyle("-fx-background-color:white;");

        ScrollPane sp = new ScrollPane(body);
        sp.setFitToWidth(true);
        sp.setStyle("-fx-background-color:white;-fx-background:white;");

        Scene dialogScene = new Scene(sp, 580, 660);
        dialog.setScene(dialogScene);
        dialog.showAndWait();
    }

    // -------------------------------------------------------------------------
    // DETAILED VIEW + CONTACT + OWNER MANAGEMENT
    // -------------------------------------------------------------------------

    private void showPetDetails(LostFoundReport report) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        if (Home.primaryStage != null) {
            dialog.initOwner(Home.primaryStage);
        }
        dialog.setTitle(report.getDisplayTitle() + " — " + report.getDisplayStatus());

        ImageView image = loadRemoteImage(report.getPhotoUrl(), 420, 240);
        image.setPreserveRatio(true);
        image.setSmooth(true);
        image.setStyle("-fx-cursor:hand;");
        image.setOnMouseClicked(e -> showFullImagePopup(report.getPhotoUrl(), report.getDisplayTitle()));

        StackPane photoBox = new StackPane(image);
        photoBox.setAlignment(Pos.CENTER);
        photoBox.setPrefHeight(240);
        photoBox.setStyle("-fx-background-color:" + MINT + ";-fx-background-radius:12px;");

        Label statusBadge = new Label(report.getDisplayStatus().toUpperCase());
        statusBadge.setStyle("-fx-background-color:" + statusBadgeColor(report.getStatus())
                + ";-fx-text-fill:white;-fx-font-weight:bold;-fx-padding:5px 12px;-fx-background-radius:8px;");

        HBox badges = new HBox(8, statusBadge);
        badges.setAlignment(Pos.CENTER_LEFT);
        if (report.isVerified()) {
            Label verified = new Label("✓ ADMIN VERIFIED");
            verified.setStyle("-fx-background-color:#0F766E;-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-padding:5px 10px;-fx-background-radius:8px;");
            badges.getChildren().add(verified);
        }
        Label idLabel = new Label("ID: " + report.getReportId());
        idLabel.setStyle("-fx-font-size:12px;-fx-text-fill:#64748B;-fx-font-weight:bold;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        badges.getChildren().addAll(spacer, idLabel);

        Label title = new Label(report.getDisplayTitle());
        title.setStyle("-fx-font-size:21px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");

        StringBuilder infoText = new StringBuilder();
        infoText.append("Type: ").append(report.getReportType())
                .append("  |  Animal: ").append(report.getAnimalType()).append("\n");
        if (report.getBreed() != null) infoText.append("Breed: ").append(report.getBreed()).append("\n");
        if (report.getGender() != null) infoText.append("Gender: ").append(report.getGender()).append("\n");
        if (report.getAge() != null) infoText.append("Age: ").append(report.getAge()).append("\n");
        if (report.getColor() != null) infoText.append("Color: ").append(report.getColor()).append("\n");
        if (report.getIdentificationMarks() != null) {
            infoText.append("Marks: ").append(report.getIdentificationMarks()).append("\n");
        }
        infoText.append("Location: ").append(report.getLocation()).append("\n");
        infoText.append(report.isLostType() ? "Last Seen Date: " : "Found Date: ")
                .append(report.getEventDate()).append("\n");
        infoText.append("Posted By: ").append(report.getUserName() != null ? report.getUserName() : "User")
                .append(" (").append(report.getDisplayTimestamp()).append(")\n");
        infoText.append("Contact: ").append(report.getContactPhone());

        Label info = new Label(infoText.toString());
        info.setWrapText(true);
        info.setStyle("-fx-font-size:13px;-fx-text-fill:" + TEXT + ";");

        Label descBox = new Label(report.getDescription());
        descBox.setWrapText(true);
        descBox.setMaxWidth(Double.MAX_VALUE);
        descBox.setStyle("-fx-background-color:" + MINT + ";-fx-padding:12px;-fx-background-radius:10px;"
                + "-fx-text-fill:" + TEXT + ";-fx-font-size:13px;");

        Button contactBtn = new Button(report.isLostType() ? "📞 Contact Owner" : "📞 Contact Finder");
        contactBtn.setStyle(buttonStyle(true));
        contactBtn.setOnAction(e -> {
            EmergencyContactController.CallResult res = controller.contactByPhone(report.getContactPhone());
            showAlert(Alert.AlertType.INFORMATION,
                    res.status() == EmergencyContactController.CallStatus.HANDED_OFF_TO_DIALER
                            ? "Calling App Opened" : "Phone Contact",
                    res.message());
        });

        Button copyBtn = new Button("📋 Copy Phone");
        copyBtn.setStyle(buttonStyle(false));
        copyBtn.setOnAction(e -> {
            ClipboardContent cc = new ClipboardContent();
            cc.putString(report.getContactPhone());
            Clipboard.getSystemClipboard().setContent(cc);
            showToast("Phone number copied: " + report.getContactPhone(), false);
            copyBtn.setText("✓ Copied!");
        });

        Button fullImgBtn = new Button("🖼 Full Image");
        fullImgBtn.setStyle(buttonStyle(false));
        fullImgBtn.setOnAction(e -> showFullImagePopup(report.getPhotoUrl(), report.getDisplayTitle()));

        HBox contactActions = new HBox(10, contactBtn, copyBtn, fullImgBtn);
        contactActions.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(12, photoBox, badges, title, info, descBox, contactActions);
        content.setPadding(new Insets(18));
        content.setStyle("-fx-background-color:white;");

        // Owner-only management controls
        String currentUid = SessionManager.getInstance().getCurrentUser();
        if (report.isOwnedBy(currentUid)) {
            Separator sep = new Separator();
            Label ownerHeading = new Label("Manage Your Report");
            ownerHeading.setStyle("-fx-font-size:14px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");

            Button editBtn = new Button("✏ Edit Report");
            editBtn.setStyle(buttonStyle(false));
            editBtn.setOnAction(e -> {
                dialog.close();
                openReportDialog(report.getReportType(), report);
            });

            String resolvedStatus = report.isLostType()
                    ? LostFoundReport.STATUS_REUNITED
                    : LostFoundReport.STATUS_RETURNED_TO_OWNER;
            String resolvedLabel = report.isLostType() ? "✓ Mark Reunited" : "✓ Returned to Owner";

            Button resolveBtn = new Button(resolvedLabel);
            resolveBtn.setStyle("-fx-background-color:" + BLUE + ";-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-background-radius:9px;-fx-cursor:hand;-fx-padding:9px 12px;");
            resolveBtn.setDisable(resolvedStatus.equals(report.getStatus()));
            resolveBtn.setOnAction(e -> updateOwnerStatus(report, resolvedStatus, dialog));

            Button closeOrReopenBtn = new Button(report.isCompleted() ? "↻ Reopen Report" : "Close Report");
            closeOrReopenBtn.setStyle(buttonStyle(false));
            closeOrReopenBtn.setOnAction(e -> updateOwnerStatus(report,
                    report.isCompleted()
                            ? (report.isLostType() ? LostFoundReport.STATUS_LOST : LostFoundReport.STATUS_FOUND)
                            : LostFoundReport.STATUS_CLOSED,
                    dialog));

            Button deleteBtn = new Button("🗑 Delete");
            deleteBtn.setStyle(buttonStyleRed());
            deleteBtn.setOnAction(e -> confirmDeleteOwnReport(report, dialog));

            FlowPane ownerRow = new FlowPane(8, 8, editBtn, resolveBtn, closeOrReopenBtn, deleteBtn);
            content.getChildren().addAll(sep, ownerHeading, ownerRow);
        }

        Button closeDialog = new Button("Close");
        closeDialog.setStyle(buttonStyle(false));
        closeDialog.setOnAction(e -> dialog.close());
        HBox closeRow = new HBox(closeDialog);
        closeRow.setAlignment(Pos.CENTER_RIGHT);
        content.getChildren().add(closeRow);

        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setStyle("-fx-background-color:white;-fx-background:white;");

        dialog.setScene(new Scene(sp, 500, 620));
        dialog.showAndWait();
    }

    private void updateOwnerStatus(LostFoundReport report, String newStatus, Stage dialogToClose) {
        controller.updateOwnReportStatus(report, newStatus).whenComplete((updated, ex) -> Platform.runLater(() -> {
            if (ex != null) {
                showAlert(Alert.AlertType.ERROR, "Update Failed", FirebaseAuthService.extractUserMessage(ex));
                return;
            }
            dialogToClose.close();
            showToast("Report " + updated.getReportId() + " marked as " + updated.getDisplayStatus() + ".", false);
            refreshReports(false);
        }));
    }

    private void confirmDeleteOwnReport(LostFoundReport report, Stage dialogToClose) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Delete Report");
        confirm.setHeaderText("Delete " + report.getDisplayTitle() + " (" + report.getReportId() + ")?");
        confirm.setContentText("This permanently removes your report from JeevMitra.");
        confirm.showAndWait().ifPresent(res -> {
            if (res == ButtonType.OK) {
                controller.deleteOwnReport(report).whenComplete((v, ex) -> Platform.runLater(() -> {
                    if (ex != null) {
                        showAlert(Alert.AlertType.ERROR, "Delete Failed", FirebaseAuthService.extractUserMessage(ex));
                        return;
                    }
                    dialogToClose.close();
                    showToast("Report " + report.getReportId() + " deleted.", false);
                    refreshReports(false);
                }));
            }
        });
    }

    private void showFullImagePopup(String photoUrl, String title) {
        if (photoUrl == null || photoUrl.isBlank()) {
            return;
        }
        Stage popup = new Stage();
        popup.initModality(Modality.APPLICATION_MODAL);
        popup.setTitle(title + " — Full Image");
        ImageView view = loadRemoteImage(photoUrl, 760, 560);
        view.setPreserveRatio(true);
        StackPane pane = new StackPane(view);
        pane.setPadding(new Insets(16));
        pane.setStyle("-fx-background-color:#0F172A;");
        popup.setScene(new Scene(pane, 800, 600));
        popup.showAndWait();
    }

    private ImageView loadRemoteImage(String url, double maxW, double maxH) {
        ImageView view = new ImageView();
        view.setFitWidth(maxW);
        view.setFitHeight(maxH);
        view.setPreserveRatio(true);
        if (url == null || url.isBlank()) {
            return view;
        }
        Image cached = imageCache.get(url);
        if (cached != null) {
            view.setImage(cached);
            return view;
        }
        try {
            Image img = new Image(url, maxW, maxH, true, true, true);
            imageCache.put(url, img);
            view.setImage(img);
        } catch (Exception ignored) {
            // Gracefully leave blank frame if URL cannot load
        }
        return view;
    }

    // -------------------------------------------------------------------------
    // UI HELPERS
    // -------------------------------------------------------------------------

    private void showToast(String message, boolean error) {
        if (toastAutoHide != null) {
            toastAutoHide.stop();
        }
        showingErrorToast = error;
        toastLabel.setText(message);
        toastLabel.setStyle(error
                ? "-fx-background-color:#FEE2E2;-fx-text-fill:#991B1B;-fx-font-weight:bold;"
                  + "-fx-font-size:12px;-fx-padding:8px 12px;-fx-background-radius:8px;"
                : "-fx-background-color:#DCFCE7;-fx-text-fill:#166534;-fx-font-weight:bold;"
                  + "-fx-font-size:12px;-fx-padding:8px 12px;-fx-background-radius:8px;");
        toastLabel.setVisible(true);
        toastLabel.setManaged(true);
        if (!error) {
            toastAutoHide = new PauseTransition(Duration.seconds(5));
            toastAutoHide.setOnFinished(e -> hideToast());
            toastAutoHide.play();
        }
    }

    private void hideToast() {
        if (toastAutoHide != null) {
            toastAutoHide.stop();
        }
        showingErrorToast = false;
        toastLabel.setText("");
        toastLabel.setVisible(false);
        toastLabel.setManaged(false);
    }

    private Label createEmptyStateLabel(String title, String subtitle) {
        Label label = new Label(title + "\n" + subtitle);
        label.setStyle("-fx-font-size:13px;-fx-text-fill:#688177;-fx-padding:16px;"
                + "-fx-background-color:white;-fx-background-radius:10px;-fx-border-color:" + BORDER
                + ";-fx-border-radius:10px;");
        label.setMaxWidth(Double.MAX_VALUE);
        label.setAlignment(Pos.CENTER);
        label.setVisible(false);
        label.setManaged(false);
        return label;
    }

    private VBox infoCard(String title, String body) {
        Label heading = new Label(title);
        heading.setStyle("-fx-font-size:17px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");
        Label description = new Label(body);
        description.setWrapText(true);
        description.setStyle("-fx-font-size:13px;-fx-text-fill:#526C60;");
        VBox card = new VBox(12, heading, description);
        card.setPadding(new Insets(16));
        card.setStyle("-fx-background-color:#FFF9E6;-fx-background-radius:15px;"
                + "-fx-border-color:#F1E7BF;-fx-border-radius:15px;");
        return card;
    }

    private VBox labeled(String title, javafx.scene.Node control) {
        Label l = new Label(title);
        l.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");
        VBox box = new VBox(4, l, control);
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private TextField field(String prompt) {
        TextField tf = new TextField();
        tf.setPromptText(prompt);
        tf.setPrefHeight(38);
        tf.setStyle(inputStyle());
        return tf;
    }

    private <T> ComboBox<T> combo(String prompt, T... values) {
        ComboBox<T> combo = new ComboBox<>();
        combo.getItems().addAll(Arrays.asList(values));
        combo.setValue((T) prompt);
        combo.setPrefHeight(42);
        combo.setMaxWidth(Double.MAX_VALUE);
        combo.setStyle(inputStyle());
        return combo;
    }

    private Text text(String value, double size, boolean bold, String color) {
        Text text = new Text(value);
        text.setFont(Font.font("System", bold ? FontWeight.BOLD : FontWeight.NORMAL, size));
        text.setFill(Color.web(color));
        return text;
    }

    private String statusBadgeColor(String status) {
        return switch (status) {
            case LostFoundReport.STATUS_LOST -> RED;
            case LostFoundReport.STATUS_FOUND -> GREEN;
            case LostFoundReport.STATUS_REUNITED, LostFoundReport.STATUS_RETURNED_TO_OWNER -> BLUE;
            default -> "#64748B";
        };
    }

    private String inputStyle() {
        return "-fx-font-size:12.5px;-fx-text-fill:" + TEXT + ";-fx-background-color:white;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:10px;-fx-background-radius:10px;-fx-padding:8px 10px;";
    }

    private String buttonStyle(boolean primary) {
        if (primary) {
            return "-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-background-radius:10px;-fx-cursor:hand;-fx-padding:9px 14px;"
                    + "-fx-effect:dropshadow(gaussian,rgba(16,84,63,0.22),8,0.15,0,2);";
        }
        return "-fx-background-color:white;-fx-text-fill:" + DARK_GREEN + ";-fx-font-weight:bold;"
                + "-fx-border-color:" + BORDER + ";-fx-border-width:1.2px;-fx-border-radius:10px;"
                + "-fx-background-radius:10px;-fx-cursor:hand;-fx-padding:9px 14px;";
    }

    private String buttonStyleRed() {
        return "-fx-background-color:" + RED + ";-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-background-radius:10px;-fx-cursor:hand;-fx-padding:10px 14px;"
                + "-fx-effect:dropshadow(gaussian,rgba(220,38,38,0.24),8,0.15,0,2);";
    }

    private String shorten(String value, int max) {
        if (value == null) return "";
        String clean = value.replace('\n', ' ').trim();
        return clean.length() <= max ? clean : clean.substring(0, max - 3) + "...";
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle("JeevMitra - Lost & Found");
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
