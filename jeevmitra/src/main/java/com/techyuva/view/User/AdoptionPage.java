package com.techyuva.view.User;

import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.controller.AdoptionController;
import com.techyuva.model.AdoptionListing;
import com.techyuva.model.AdoptionRequest;
import com.techyuva.model.UserProfile;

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
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.File;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Enhanced two-way JeevMitra Pet Adoption Page:
 *   1. Adopt a Pet         — live approved/available Firestore listings, 7 filters, 4 sort modes, Adopt Now modal
 *   2. Give a Pet          — owner submission form with multi-image Cloudinary upload (PENDING_APPROVAL)
 *   3. My Adoption Listings — owner listing management, incoming adoption requests, and my sent applications
 */
public class AdoptionPage {

    private static final String GREEN = "#087653";
    private static final String DARK = "#073D30";
    private static final String BG = "#F3FAF5"; // Matches LostFoundPage background
    private static final String BORDER = "#DDECE4";
    private static final String MINT = "#E4F5EB";
    private static final int AUTO_REFRESH_SECONDS = 45;
    private static final Map<String, String> LOCAL_DEMO_IMAGES = Map.of(
            "DEMO-BRUNO", "/assets/img/adoption/charlie.jpg",
            "DEMO-BELLA", "/assets/img/adoption/luna.jpg",
            "DEMO-MAX", "/assets/img/adoption/rocky.jpg",
            "DEMO-LILY", "/assets/img/adoption/misty.jpg"
    );
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy").withZone(ZoneId.systemDefault());

    private final AdoptionController controller = new AdoptionController();
    private final Map<String, Image> imageCache = new HashMap<>();
    private final AtomicBoolean refreshInFlight = new AtomicBoolean(false);

    // Data state (real Firestore data only — zero hardcoded sample pets)
    private final List<AdoptionListing> availableListings = new ArrayList<>();
    private final List<AdoptionListing> myListings = new ArrayList<>();
    private final List<AdoptionRequest> mySentRequests = new ArrayList<>();
    private final ObservableList<AdoptionRequest> incomingRequests = FXCollections.observableArrayList();

    private boolean adoptionTermsAccepted = false;
    private String activeTab = "ADOPT";

    // UI refs for switching & refreshing
    private StackPane sectionContainer;
    private Node adoptSectionNode;
    private Node giveSectionNode;
    private Node mySectionNode;
    private Button tabAdoptBtn;
    private Button tabGiveBtn;
    private Button tabMyBtn;
    private Label syncStatusLabel;
    private Label errorBanner;

    // Adopt a Pet controls
    private TextField searchField;
    private ComboBox<String> animalFilter;
    private TextField breedFilter;
    private ComboBox<String> ageFilter;
    private ComboBox<String> genderFilter;
    private TextField locationFilter;
    private ComboBox<String> vaccinationFilter;
    private ComboBox<String> healthFilter;
    private ComboBox<String> sortCombo;
    private FlowPane petGrid;
    private Label countLabel;
    private CheckBox acceptWhyCheck;
    private CheckBox acceptGuidelinesCheck;
    private CheckBox acceptResponsibilityCheck;
    private final List<Button> adoptNowButtons = new ArrayList<>();

    // My Adoption Listings controls
    private VBox myListingsBox;
    private Label myListingsCountLabel;
    private TableView<AdoptionRequest> incomingTable;
    private TableView<AdoptionRequest> sentRequestsTable;

    // Give a Pet form state
    private final List<File> selectedNewFiles = new ArrayList<>();
    private int selectedPrimaryIndex = 0;
    private FlowPane giveImagePreviewPane;
    private Label giveUploadStatusLabel;
    private ProgressIndicator giveProgress;

    public Scene getAdoptionScene(Runnable backToHome) {
        VBox title = new VBox(2,
                text("Pet Adoption", 30, true, DARK),
                text("Adopt a loving companion or safely rehome your pet with admin verification.", 13, false, "#547468"));

        Button giveTopBtn = new Button("+ Give a Pet for Adoption");
        giveTopBtn.setStyle(primaryButtonStyle());
        giveTopBtn.setOnAction(e -> switchTab("GIVE"));

        Button myTopBtn = new Button("My Adoption Listings");
        myTopBtn.setStyle(outlineButtonStyle());
        myTopBtn.setOnAction(e -> switchTab("MY"));

        Region headSpacer = new Region();
        HBox.setHgrow(headSpacer, Priority.ALWAYS);
        HBox heading = new HBox(14, title, headSpacer, myTopBtn, giveTopBtn);
        heading.setAlignment(Pos.CENTER_LEFT);

        HBox banner = new HBox(12,
                new VBox(6,
                        text("Adopt Love. Change a Life.", 22, true, DARK),
                        text("Every pet deserves kindness, safety, and a forever family. All listings are reviewed by Admin.", 13.5, false, DARK)),
                new Region());
        banner.setAlignment(Pos.CENTER_LEFT);
        banner.setPadding(new Insets(18));
        banner.setStyle("-fx-background-color:linear-gradient(to right,#EAF8D9,#D9F5E7);"
                + "-fx-background-radius:16px;");
        HBox.setHgrow(banner.getChildren().get(1), Priority.ALWAYS);

        // Tab switcher
        tabAdoptBtn = new Button("♥ Adopt a Pet");
        tabGiveBtn = new Button("+ Give a Pet");
        tabMyBtn = new Button("📋 My Adoption Listings");
        tabAdoptBtn.setOnAction(e -> switchTab("ADOPT"));
        tabGiveBtn.setOnAction(e -> switchTab("GIVE"));
        tabMyBtn.setOnAction(e -> switchTab("MY"));
        HBox tabBar = new HBox(10, tabAdoptBtn, tabGiveBtn, tabMyBtn);
        tabBar.setAlignment(Pos.CENTER_LEFT);

        syncStatusLabel = new Label("Connecting to Firebase...");
        syncStatusLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#547468;");
        Button refreshBtn = new Button("↻ Refresh");
        refreshBtn.setStyle(outlineButtonStyle());
        refreshBtn.setOnAction(e -> refreshAllData(true));
        HBox syncRow = new HBox(10, syncStatusLabel, new Region(), refreshBtn);
        syncRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(syncRow.getChildren().get(1), Priority.ALWAYS);

        errorBanner = new Label("");
        errorBanner.setWrapText(true);
        errorBanner.setMaxWidth(Double.MAX_VALUE);
        errorBanner.setStyle("-fx-background-color:#FEE2E2;-fx-text-fill:#991B1B;-fx-font-size:12px;"
                + "-fx-font-weight:bold;-fx-padding:9px 12px;-fx-background-radius:8px;");
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);

        adoptSectionNode = buildAdoptSection();
        giveSectionNode = buildGiveSection();
        mySectionNode = buildMyListingsSection();

        sectionContainer = new StackPane(adoptSectionNode, giveSectionNode, mySectionNode);
        switchTab("ADOPT");

        VBox pageContent = new VBox(14, heading, banner, tabBar, syncRow, errorBanner, sectionContainer);
        pageContent.setPadding(new Insets(18));
        pageContent.setStyle("-fx-background-color:" + BG + ";");

        ScrollPane scrollPane = new ScrollPane(pageContent);
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setPannable(true);
        scrollPane.setStyle("-fx-background:" + BG + ";-fx-background-color:" + BG + ";-fx-padding:0;");

        VBox sidebar = Sidebar.create("Adoption");

        HBox root = new HBox(0, sidebar, scrollPane);
        HBox.setHgrow(scrollPane, Priority.ALWAYS);
        root.setStyle("-fx-background-color:" + BG + ";");

        Scene scene = com.techyuva.view.Login.NavigationManager.createSizedScene(root);

        // Initial load + controlled live sync polling (cleanly stopped on page leave!)
        root.sceneProperty().addListener((obs, oldS, newS) -> {
            if (oldS != null && newS == null) {
                controller.stopAutoRefresh();
            }
        });
        applyFilters();
        refreshAllData(false);
        controller.startAutoRefresh(AUTO_REFRESH_SECONDS, () -> refreshAllData(false));

        return scene;
    }

    private void switchTab(String tab) {
        activeTab = tab;
        adoptSectionNode.setVisible("ADOPT".equals(tab));
        adoptSectionNode.setManaged("ADOPT".equals(tab));
        giveSectionNode.setVisible("GIVE".equals(tab));
        giveSectionNode.setManaged("GIVE".equals(tab));
        mySectionNode.setVisible("MY".equals(tab));
        mySectionNode.setManaged("MY".equals(tab));

        styleTabButton(tabAdoptBtn, "ADOPT".equals(tab));
        styleTabButton(tabGiveBtn, "GIVE".equals(tab));
        styleTabButton(tabMyBtn, "MY".equals(tab));
    }

    private void styleTabButton(Button btn, boolean active) {
        if (active) {
            btn.setStyle("-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-font-size:13px;-fx-background-radius:10px;-fx-padding:10px 18px;-fx-cursor:hand;");
        } else {
            btn.setStyle("-fx-background-color:white;-fx-text-fill:" + DARK + ";-fx-font-weight:bold;"
                    + "-fx-font-size:13px;-fx-border-color:" + BORDER + ";-fx-border-radius:10px;"
                    + "-fx-background-radius:10px;-fx-padding:10px 18px;-fx-cursor:hand;");
        }
    }

    // ================= DATA SYNC =================

    private void refreshAllData(boolean manual) {
        if (!SessionManager.getInstance().isAuthenticated()) {
            Platform.runLater(() -> showError("Please sign in to view live adoption listings."));
            return;
        }
        if (!refreshInFlight.compareAndSet(false, true)) return;
        if (manual) {
            Platform.runLater(() -> syncStatusLabel.setText("Refreshing adoption data from Firebase..."));
        }

        final int[] done = {0};
        final int[] errors = {0};
        final String[] lastErr = {""};

        Runnable finishOne = () -> {
            synchronized (done) {
                done[0]++;
                if (done[0] < 4) return;
            }
            refreshInFlight.set(false);
            Platform.runLater(() -> {
                if (errors[0] == 0) {
                    clearError();
                    syncStatusLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#15803D;");
                    syncStatusLabel.setText("Live synced • " + availableListings.size() + " available pet"
                            + (availableListings.size() == 1 ? "" : "s") + " • "
                            + myListings.size() + " my listing" + (myListings.size() == 1 ? "" : "s")
                            + " (updates every " + AUTO_REFRESH_SECONDS + "s)");
                } else {
                    showError("Sync issue: " + lastErr[0] + " (Ensure updated firestore.rules are published.)");
                }
            });
        };

        controller.loadAvailableListings().whenComplete((list, ex) -> {
            if (ex != null) {
                errors[0]++;
                lastErr[0] = FirebaseAuthService.extractUserMessage(ex);
            } else {
                Platform.runLater(() -> {
                    availableListings.clear();
                    availableListings.addAll(list);
                    applyFilters();
                });
            }
            finishOne.run();
        });

        controller.loadMyListings().whenComplete((list, ex) -> {
            if (ex != null) {
                errors[0]++;
                if (lastErr[0].isEmpty()) lastErr[0] = FirebaseAuthService.extractUserMessage(ex);
            } else {
                Platform.runLater(() -> {
                    myListings.clear();
                    myListings.addAll(list);
                    renderMyListings();
                });
            }
            finishOne.run();
        });

        controller.loadRequestsForMyPets().whenComplete((list, ex) -> {
            if (ex != null) {
                errors[0]++;
                if (lastErr[0].isEmpty()) lastErr[0] = FirebaseAuthService.extractUserMessage(ex);
            } else {
                Platform.runLater(() -> incomingRequests.setAll(list));
            }
            finishOne.run();
        });

        controller.loadMySubmittedRequests().whenComplete((list, ex) -> {
            if (ex != null) {
                errors[0]++;
                if (lastErr[0].isEmpty()) lastErr[0] = FirebaseAuthService.extractUserMessage(ex);
            } else {
                Platform.runLater(() -> {
                    mySentRequests.clear();
                    mySentRequests.addAll(list);
                    if (sentRequestsTable != null) {
                        sentRequestsTable.setItems(FXCollections.observableArrayList(mySentRequests));
                    }
                    updateAdoptNowButtonsState();
                });
            }
            finishOne.run();
        });
    }

    private void showError(String message) {
        errorBanner.setText(message);
        errorBanner.setVisible(true);
        errorBanner.setManaged(true);
    }

    private void clearError() {
        errorBanner.setText("");
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
    }

    // ================= TAB 1: ADOPT A PET =================

    private Node buildAdoptSection() {
        // Info row (preserves existing Why Adopt + Guidelines + Agreement checkboxes)
        acceptWhyCheck = new CheckBox("I understand why adoption matters.");
        acceptGuidelinesCheck = new CheckBox("I accept all adoption guidelines.");
        acceptResponsibilityCheck = new CheckBox(
                "I agree to provide long-term care and take full responsibility for the adopted pet.");
        for (CheckBox check : List.of(acceptWhyCheck, acceptGuidelinesCheck, acceptResponsibilityCheck)) {
            check.setWrapText(true);
            check.setMaxWidth(Double.MAX_VALUE);
            check.setStyle("-fx-font-size:12px;-fx-text-fill:#315F50;");
        }

        Label agreementHeading = new Label("Agreement");
        agreementHeading.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");
        Label agreementHint = new Label("Please confirm all boxes to enable the Adopt Now buttons.");
        agreementHint.setWrapText(true);
        agreementHint.setStyle("-fx-font-size:11px;-fx-text-fill:#547468;");

        VBox agreementCard = new VBox(10, agreementHeading, agreementHint,
                acceptWhyCheck, acceptGuidelinesCheck, acceptResponsibilityCheck);
        agreementCard.setPadding(new Insets(14));
        agreementCard.setMinWidth(240);
        agreementCard.setStyle("-fx-background-color:#EAF8F1;-fx-background-radius:15px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:15px;");

        VBox whyCard = whyAdoptCard();
        VBox guidelineCard = guidelinesCard();
        HBox infoRow = new HBox(12, whyCard, guidelineCard, agreementCard);
        infoRow.setAlignment(Pos.TOP_LEFT);
        infoRow.setFillHeight(true);
        HBox.setHgrow(whyCard, Priority.SOMETIMES);
        HBox.setHgrow(guidelineCard, Priority.ALWAYS);
        HBox.setHgrow(agreementCard, Priority.SOMETIMES);

        acceptWhyCheck.selectedProperty().addListener((o, ov, nv) -> updateAdoptNowButtonsState());
        acceptGuidelinesCheck.selectedProperty().addListener((o, ov, nv) -> updateAdoptNowButtonsState());
        acceptResponsibilityCheck.selectedProperty().addListener((o, ov, nv) -> updateAdoptNowButtonsState());
        updateAdoptNowButtonsState();

        // Search + 7 filters + sort
        searchField = new TextField();
        searchField.setPromptText("Search pet name, breed, type, city, or ID...");
        searchField.setPrefHeight(38);
        searchField.setStyle(inputStyle());
        searchField.textProperty().addListener((o, ov, nv) -> applyFilters());

        animalFilter = styledCombo(List.of("All Animals", "Dog", "Cat", "Bird", "Rabbit", "Cow", "Goat", "Other"));
        animalFilter.valueProperty().addListener((o, ov, nv) -> applyFilters());

        breedFilter = new TextField();
        breedFilter.setPromptText("Breed...");
        breedFilter.setPrefWidth(120);
        breedFilter.setPrefHeight(38);
        breedFilter.setStyle(inputStyle());
        breedFilter.textProperty().addListener((o, ov, nv) -> applyFilters());

        ageFilter = styledCombo(List.of("Any Age", "Puppy/Kitten", "Young", "Adult", "Senior"));
        ageFilter.valueProperty().addListener((o, ov, nv) -> applyFilters());

        genderFilter = styledCombo(List.of("Any Gender", "Male", "Female", "Unknown"));
        genderFilter.valueProperty().addListener((o, ov, nv) -> applyFilters());

        locationFilter = new TextField();
        locationFilter.setPromptText("City / location...");
        locationFilter.setPrefWidth(135);
        locationFilter.setPrefHeight(38);
        locationFilter.setStyle(inputStyle());
        locationFilter.textProperty().addListener((o, ov, nv) -> applyFilters());

        vaccinationFilter = styledCombo(List.of("All Vaccination", "Fully Vaccinated", "Partially Vaccinated", "Not Vaccinated", "Unknown"));
        vaccinationFilter.valueProperty().addListener((o, ov, nv) -> applyFilters());

        healthFilter = styledCombo(List.of("All Health", "Healthy", "Under Treatment", "Special Needs", "Recovering"));
        healthFilter.valueProperty().addListener((o, ov, nv) -> applyFilters());

        sortCombo = styledCombo(List.of("Newest", "Oldest", "Youngest Pets", "Oldest Pets"));
        sortCombo.valueProperty().addListener((o, ov, nv) -> applyFilters());

        Button searchButton = new Button("⌕ Search");
        searchButton.setStyle(primaryButtonStyle());
        searchButton.setOnAction(e -> applyFilters());

        Button resetButton = new Button("Reset");
        resetButton.setStyle(outlineButtonStyle());
        resetButton.setOnAction(e -> {
            searchField.clear();
            animalFilter.setValue("All Animals");
            breedFilter.clear();
            ageFilter.setValue("Any Age");
            genderFilter.setValue("Any Gender");
            locationFilter.clear();
            vaccinationFilter.setValue("All Vaccination");
            healthFilter.setValue("All Health");
            sortCombo.setValue("Newest");
            applyFilters();
        });

        HBox filterRow1 = new HBox(8, searchField, animalFilter, breedFilter, ageFilter, genderFilter);
        HBox.setHgrow(searchField, Priority.ALWAYS);
        filterRow1.setAlignment(Pos.CENTER_LEFT);

        HBox filterRow2 = new HBox(8, locationFilter, vaccinationFilter, healthFilter,
                new Label("Sort:"), sortCombo, searchButton, resetButton);
        HBox.setHgrow(locationFilter, Priority.ALWAYS);
        filterRow2.setAlignment(Pos.CENTER_LEFT);

        VBox filterCard = new VBox(8, filterRow1, filterRow2);
        filterCard.setPadding(new Insets(12));
        filterCard.setStyle("-fx-background-color:white;-fx-background-radius:12px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:12px;");

        Label meetHeading = new Label("Meet your new best friend");
        meetHeading.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");
        countLabel = new Label("Available Pets (0)");
        countLabel.setStyle("-fx-font-size:14px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");

        petGrid = new FlowPane(12, 12);
        petGrid.setAlignment(Pos.TOP_LEFT);
        petGrid.setPrefWrapLength(980);
        petGrid.setMaxWidth(Double.MAX_VALUE);

        return new VBox(14, infoRow, meetHeading, filterCard, countLabel, petGrid);
    }

    private void applyFilters() {
        if (petGrid == null) return;
        boolean showingSampleFallback = availableListings.isEmpty();
        List<AdoptionListing> sourceList = showingSampleFallback
                ? buildLocalShowcaseListings()
                : availableListings;

        List<AdoptionListing> filtered = AdoptionController.filterAndSortListings(
                sourceList,
                searchField.getText(),
                animalFilter.getValue(),
                breedFilter.getText(),
                ageFilter.getValue(),
                genderFilter.getValue(),
                locationFilter.getText(),
                vaccinationFilter.getValue(),
                healthFilter.getValue(),
                sortCombo.getValue()
        );
        petGrid.getChildren().clear();
        adoptNowButtons.clear();
        countLabel.setText(showingSampleFallback
                ? "Sample Preview Pets (" + filtered.size() + ") — Real Firestore listings appear here once approved"
                : "Available Pets (" + filtered.size() + ")");

        if (filtered.isEmpty()) {
            VBox emptyBox = new VBox(8,
                    text("No adoption listings match your filters right now.", 14, true, DARK),
                    text("Try clearing filters or submit a pet via '+ Give a Pet for Adoption'.", 12, false, "#547468"));
            emptyBox.setPadding(new Insets(24));
            emptyBox.setAlignment(Pos.CENTER);
            emptyBox.setMaxWidth(Double.MAX_VALUE);
            emptyBox.setStyle("-fx-background-color:white;-fx-background-radius:12px;"
                    + "-fx-border-color:" + BORDER + ";-fx-border-radius:12px;");
            petGrid.getChildren().add(emptyBox);
            return;
        }

        String currentUid = SessionManager.getInstance().getCurrentUser();
        for (AdoptionListing pet : filtered) {
            petGrid.getChildren().add(createListingCard(pet, currentUid));
        }
        updateAdoptNowButtonsState();
    }

    private boolean areAllAgreementsAccepted() {
        return acceptWhyCheck != null && acceptWhyCheck.isSelected()
                && acceptGuidelinesCheck != null && acceptGuidelinesCheck.isSelected()
                && acceptResponsibilityCheck != null && acceptResponsibilityCheck.isSelected();
    }

    private boolean hasActiveRequestForPet(String petId, String currentUid) {
        if (petId == null || petId.isBlank() || currentUid == null || currentUid.isBlank()) {
            return false;
        }
        String uid = currentUid.trim();
        for (AdoptionRequest r : mySentRequests) {
            if (petId.equals(r.getPetId()) && uid.equals(r.getApplicantId()) && r.isActive()) {
                return true;
            }
        }
        return false;
    }

    private void applyAdoptButtonState(Button btn, boolean requestSent, boolean allAccepted) {
        if (requestSent) {
            btn.setText("Request Sent");
            btn.setDisable(true);
            btn.setOpacity(0.82);
            btn.setStyle(mutedAdoptButtonStyle());
        } else {
            btn.setText("♥ Adopt Now");
            btn.setDisable(!allAccepted);
            btn.setOpacity(allAccepted ? 1.0 : 0.78);
            btn.setStyle(allAccepted ? primaryButtonStyle() : mutedAdoptButtonStyle());
        }
    }

    private void updateAdoptNowButtonsState() {
        boolean allAccepted = areAllAgreementsAccepted();
        adoptionTermsAccepted = allAccepted;
        String currentUid = SessionManager.getInstance().getCurrentUser();
        for (Button btn : adoptNowButtons) {
            Object petIdObj = btn.getProperties().get("petId");
            String petId = petIdObj instanceof String s ? s : "";
            boolean requestSent = hasActiveRequestForPet(petId, currentUid);
            applyAdoptButtonState(btn, requestSent, allAccepted);
        }
    }

    private String mutedAdoptButtonStyle() {
        return "-fx-background-color:#BFE0CF;-fx-text-fill:#47735F;-fx-font-weight:bold;"
                + "-fx-background-radius:10px;-fx-padding:9px 16px;-fx-cursor:default;";
    }

    /**
     * Local read-only demonstration listings (never written to Firestore!) shown ONLY
     * when no real approved Firestore adoption listings are currently available.
     */
    private static List<AdoptionListing> buildLocalShowcaseListings() {
        return List.of(
                demoPet("DEMO-BRUNO", "Bruno", "Dog", "Golden Retriever", "2 years", 24, "Male",
                        "Golden", "Fully Vaccinated", "Healthy",
                        "Friendly, playful, vaccinated, and loves spending time with people.", "Pune"),
                demoPet("DEMO-BELLA", "Bella", "Cat", "Persian", "1 year", 12, "Female",
                        "White / Cream", "Fully Vaccinated", "Healthy",
                        "Gentle, adorable, and comfortable around families.", "Pune"),
                demoPet("DEMO-MAX", "Max", "Dog", "Indie", "8 months", 8, "Male",
                        "Brown & White", "Vaccinated", "Healthy",
                        "Healthy, energetic, rescued, and looking for a loving home.", "Pune"),
                demoPet("DEMO-LILY", "Lily", "Cat", "Kitten", "4 months", 4, "Female",
                        "Tabby", "Vaccinated", "Healthy",
                        "Cute, playful, affectionate, and ready for adoption.", "Pune")
        );
    }

    private static AdoptionListing demoPet(
            String id, String name, String type, String breed, String age, int ageMonths,
            String gender, String color, String vac, String health, String desc, String city
    ) {
        return new AdoptionListing(
                id, "DEMO-OWNER", "JeevMitra Care Preview",
                name, type, breed, age, "", ageMonths, gender, color, "",
                vac, health, "Unknown", desc, "Yes", "Yes", "",
                List.of(), "", city, city, "", "In-App", desc,
                AdoptionListing.STATUS_APPROVED, "", "Local sample preview (not stored in Firestore)",
                "", "", "", ""
        );
    }

    private static boolean isDemoPet(AdoptionListing pet) {
        return pet != null && LOCAL_DEMO_IMAGES.containsKey(pet.getPetId());
    }

    private VBox createListingCard(AdoptionListing pet, String currentUid) {
        boolean isDemo = isDemoPet(pet);
        String imgSource = isDemo ? LOCAL_DEMO_IMAGES.get(pet.getPetId()) : pet.getPrimaryImageUrl();
        ImageView petImage = isDemo ? loadLocalResourceImage(imgSource, 286, 168) : loadRemoteImage(imgSource, 286, 168);
        petImage.setPreserveRatio(false);
        petImage.setSmooth(true);

        StackPane imageFrame = new StackPane(petImage);
        imageFrame.setMinSize(0, 168);
        imageFrame.setPrefSize(286, 168);
        imageFrame.setMaxSize(Double.MAX_VALUE, 168);
        imageFrame.setStyle("-fx-background-color:" + MINT + ";-fx-background-radius:11px;");
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(imageFrame.widthProperty());
        clip.heightProperty().bind(imageFrame.heightProperty());
        clip.setArcWidth(16);
        clip.setArcHeight(16);
        imageFrame.setClip(clip);
        petImage.fitWidthProperty().bind(imageFrame.widthProperty());

        Label typeBadge = new Label(pet.getPetType());
        typeBadge.setStyle("-fx-background-color:" + GREEN + ";-fx-text-fill:white;"
                + "-fx-font-size:10.5px;-fx-font-weight:bold;-fx-padding:4px 9px;-fx-background-radius:8px;");
        StackPane.setAlignment(typeBadge, Pos.TOP_LEFT);
        StackPane.setMargin(typeBadge, new Insets(8));
        imageFrame.getChildren().add(typeBadge);

        Label availBadge = new Label(isDemo ? "Available • Sample" : "Available");
        availBadge.setStyle("-fx-background-color:" + (isDemo ? "#0F766E" : "#15803D") + ";-fx-text-fill:white;"
                + "-fx-font-size:10px;-fx-font-weight:bold;-fx-padding:4px 9px;-fx-background-radius:8px;");
        StackPane.setAlignment(availBadge, Pos.TOP_RIGHT);
        StackPane.setMargin(availBadge, new Insets(8));
        imageFrame.getChildren().add(availBadge);

        if (pet.getImages().size() > 1) {
            Label photoCount = new Label("📷 " + pet.getImages().size());
            photoCount.setStyle("-fx-background-color:rgba(7,61,48,0.78);-fx-text-fill:white;"
                    + "-fx-font-size:10px;-fx-font-weight:bold;-fx-padding:3px 7px;-fx-background-radius:8px;");
            StackPane.setAlignment(photoCount, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(photoCount, new Insets(8));
            imageFrame.getChildren().add(photoCount);
        }

        Label name = new Label(pet.getPetName() + (pet.getBreed().isBlank() ? "" : " • " + pet.getBreed()));
        name.setWrapText(true);
        name.setStyle("-fx-font-size:16px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");

        Label meta = new Label("▦ " + pet.getAge() + " • " + pet.getGender() + " • 📍 " + pet.getDisplayLocation());
        meta.setWrapText(true);
        meta.setStyle("-fx-font-size:11.5px;-fx-text-fill:#547468;");

        Label healthChip = new Label("💉 " + (pet.getVaccinationStatus().isBlank() ? "Unknown" : pet.getVaccinationStatus())
                + "  •  " + (pet.getHealthCondition().isBlank() ? "Healthy" : pet.getHealthCondition()));
        healthChip.setWrapText(true);
        healthChip.setStyle("-fx-font-size:10.5px;-fx-text-fill:#166534;-fx-background-color:#DCFCE7;"
                + "-fx-padding:3px 9px;-fx-background-radius:8px;");

        Label desc = new Label(pet.getPersonality().isBlank() ? pet.getAdoptionReason() : pet.getPersonality());
        desc.setWrapText(true);
        desc.setMinHeight(34);
        desc.setStyle("-fx-font-size:12px;-fx-text-fill:#45675B;");

        Button detailsBtn = new Button("View Details");
        detailsBtn.setStyle(outlineButtonStyle());
        detailsBtn.setOnAction(e -> showListingDetailsModal(pet));

        Button adoptBtn = new Button("♥ Adopt Now");
        adoptBtn.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(adoptBtn, Priority.ALWAYS);
        adoptBtn.getProperties().put("petId", pet.getPetId());
        adoptNowButtons.add(adoptBtn);
        boolean allAccepted = areAllAgreementsAccepted();
        boolean alreadyRequested = hasActiveRequestForPet(pet.getPetId(), currentUid);
        applyAdoptButtonState(adoptBtn, alreadyRequested, allAccepted);
        adoptBtn.setOnAction(e -> {
            System.out.println("[Adoption] Adopt Now clicked");
            System.out.println("[Adoption] Checking agreement acceptance");
            if (!areAllAgreementsAccepted()) {
                showAlert(Alert.AlertType.WARNING, "Adoption Agreement",
                        "Please accept all three agreement checkboxes before adopting.");
                return;
            }
            if (isDemo) {
                showAlert(Alert.AlertType.INFORMATION, "Sample Preview Listing",
                        pet.getPetName() + " (" + pet.getBreed() + ") is a local preview card shown because "
                                + "no approved Firestore adoption listings are currently available.\n\n"
                                + "Submit real pets using '+ Give a Pet for Adoption' to enable live adoption requests.");
            } else {
                showAdoptionRequestDialog(pet, adoptBtn);
            }
        });

        HBox actions = new HBox(8, detailsBtn, adoptBtn);
        actions.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(8, imageFrame, name, meta, healthChip, desc, actions);
        card.setPadding(new Insets(12));
        card.setPrefWidth(298);
        card.setMinWidth(276);
        card.setMaxWidth(314);
        card.setStyle("-fx-background-color:white;-fx-background-radius:15px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:15px;");
        card.setEffect(new DropShadow(12, 0, 3, Color.rgb(7, 61, 48, 0.08)));
        return card;
    }

    // ================= TAB 2: GIVE A PET FOR ADOPTION =================

    private Node buildGiveSection() {
        VBox info = new VBox(4,
                text("Give a Pet for Adoption (Safe & Admin-Verified)", 18, true, DARK),
                text("Submit clear details and photos of your pet. Newly submitted listings start as PENDING_APPROVAL and only appear publicly after Admin approval.", 12.5, false, "#315F50"));
        info.setPadding(new Insets(14));
        info.setStyle("-fx-background-color:#EAF8F1;-fx-background-radius:12px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:12px;");

        TextField petNameField = styledField("Pet name (e.g., Bruno)");
        ComboBox<String> petTypeCombo = styledCombo(List.of("Dog", "Cat", "Bird", "Rabbit", "Cow", "Goat", "Other"));
        petTypeCombo.setValue("Dog");
        TextField customTypeField = styledField("Specify animal type");
        customTypeField.setVisible(false);
        customTypeField.setManaged(false);
        petTypeCombo.valueProperty().addListener((o, ov, nv) -> {
            boolean other = "Other".equals(nv);
            customTypeField.setVisible(other);
            customTypeField.setManaged(other);
        });

        TextField breedField = styledField("Breed (e.g., Labrador, Indie)");
        TextField ageField = styledField("Age (e.g., 8 months, 2 years)");
        ComboBox<String> genderCombo = styledCombo(List.of("Male", "Female", "Unknown"));
        genderCombo.setValue("Male");
        TextField colorField = styledField("Color / markings");
        TextField weightField = styledField("Weight (optional, e.g., 12 kg)");
        ComboBox<String> vacCombo = styledCombo(List.of("Fully Vaccinated", "Partially Vaccinated", "Not Vaccinated", "Unknown"));
        vacCombo.setValue("Fully Vaccinated");
        ComboBox<String> healthCombo = styledCombo(List.of("Healthy", "Under Treatment", "Special Needs", "Recovering"));
        healthCombo.setValue("Healthy");
        ComboBox<String> neuteredCombo = styledCombo(List.of("Unknown", "Yes", "No"));
        neuteredCombo.setValue("Unknown");

        // Multi-image selector
        giveImagePreviewPane = new FlowPane(10, 10);
        giveImagePreviewPane.setPrefWrapLength(820);
        giveImagePreviewPane.setPadding(new Insets(10));
        giveImagePreviewPane.setStyle("-fx-background-color:#F8FCFA;-fx-border-color:" + BORDER
                + ";-fx-border-style:dashed;-fx-border-radius:10px;-fx-background-radius:10px;");
        giveImagePreviewPane.getChildren().add(new Label("No photos selected yet. Add JPG, JPEG, PNG, or WEBP images."));

        Button addPhotosBtn = new Button("+ Add Pet Photos");
        addPhotosBtn.setStyle(outlineButtonStyle());
        addPhotosBtn.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Select Pet Images");
            chooser.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter("Images", "*.jpg", "*.jpeg", "*.png", "*.webp"));
            Stage owner = (Stage) addPhotosBtn.getScene().getWindow();
            List<File> files = chooser.showOpenMultipleDialog(owner);
            if (files != null && !files.isEmpty()) {
                for (File f : files) {
                    String err = CloudinaryService.validateImageFile(f);
                    if (err != null) {
                        showAlert(Alert.AlertType.WARNING, "Invalid Image", f.getName() + ": " + err);
                    } else {
                        selectedNewFiles.add(f);
                    }
                }
                if (selectedPrimaryIndex >= selectedNewFiles.size()) selectedPrimaryIndex = 0;
                refreshGiveImagePreviews();
            }
        });

        // Adoption info
        TextArea reasonArea = styledArea("Why are you giving this pet for adoption?", 3);
        TextArea personalityArea = styledArea("Describe the pet's personality & habits...", 2);
        ComboBox<String> kidsCombo = styledCombo(List.of("Yes", "No", "Unknown"));
        kidsCombo.setValue("Yes");
        ComboBox<String> animalsCombo = styledCombo(List.of("Yes", "No", "Unknown"));
        animalsCombo.setValue("Unknown");
        TextArea specialCareArea = styledArea("Special diet, medication, or care requirements (optional)", 2);
        TextField locationField = styledField("Area / locality / landmark");
        TextField cityField = styledField("City (e.g., Pune, Ahmednagar)");
        TextField contactField = styledField("Contact number (10+ digits)");
        UserProfile prof = SessionManager.getInstance().getCurrentProfile();
        if (prof != null && prof.getMobileNumber() != null && !prof.getMobileNumber().isBlank()) {
            contactField.setText(prof.getMobileNumber());
        }
        ComboBox<String> contactMethodCombo = styledCombo(List.of("Phone Call", "WhatsApp", "Email", "In-App Message"));
        contactMethodCombo.setValue("Phone Call");

        CheckBox declarationCheck = new CheckBox(
                "I confirm that I am the owner or authorized caretaker of this pet and the information provided is correct.");
        declarationCheck.setWrapText(true);
        declarationCheck.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");

        giveProgress = new ProgressIndicator();
        giveProgress.setPrefSize(22, 22);
        giveProgress.setVisible(false);
        giveUploadStatusLabel = new Label("");
        giveUploadStatusLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + GREEN + ";");

        Button submitBtn = new Button("Submit for Adoption");
        submitBtn.setStyle(primaryButtonStyle());
        Button resetBtn = new Button("Reset");
        resetBtn.setStyle(outlineButtonStyle());
        Button cancelBtn = new Button("Cancel");
        cancelBtn.setStyle(outlineButtonStyle());

        Runnable resetForm = () -> {
            petNameField.clear();
            petTypeCombo.setValue("Dog");
            customTypeField.clear();
            breedField.clear();
            ageField.clear();
            genderCombo.setValue("Male");
            colorField.clear();
            weightField.clear();
            vacCombo.setValue("Fully Vaccinated");
            healthCombo.setValue("Healthy");
            neuteredCombo.setValue("Unknown");
            reasonArea.clear();
            personalityArea.clear();
            kidsCombo.setValue("Yes");
            animalsCombo.setValue("Unknown");
            specialCareArea.clear();
            locationField.clear();
            cityField.clear();
            declarationCheck.setSelected(false);
            selectedNewFiles.clear();
            selectedPrimaryIndex = 0;
            refreshGiveImagePreviews();
            giveUploadStatusLabel.setText("");
        };

        resetBtn.setOnAction(e -> resetForm.run());
        cancelBtn.setOnAction(e -> switchTab("ADOPT"));

        submitBtn.setOnAction(e -> {
            String resolvedType = "Other".equals(petTypeCombo.getValue())
                    ? customTypeField.getText().trim() : petTypeCombo.getValue();
            String err = AdoptionController.validateListingForm(
                    petNameField.getText(), resolvedType, ageField.getText(),
                    genderCombo.getValue(), colorField.getText(), vacCombo.getValue(),
                    healthCombo.getValue(), reasonArea.getText(), locationField.getText(),
                    cityField.getText(), contactField.getText(), declarationCheck.isSelected(),
                    selectedNewFiles.size());
            if (err != null) {
                showAlert(Alert.AlertType.WARNING, "Incomplete Form", err);
                return;
            }

            AdoptionListing draft = new AdoptionListing();
            draft.setPetName(petNameField.getText());
            draft.setPetType(resolvedType);
            draft.setBreed(breedField.getText());
            draft.setAge(ageField.getText());
            draft.setGender(genderCombo.getValue());
            draft.setColor(colorField.getText());
            draft.setWeight(weightField.getText());
            draft.setVaccinationStatus(vacCombo.getValue());
            draft.setHealthCondition(healthCombo.getValue());
            draft.setNeuteredSpayed(neuteredCombo.getValue());
            draft.setAdoptionReason(reasonArea.getText());
            draft.setPersonality(personalityArea.getText());
            draft.setFriendlyWithChildren(kidsCombo.getValue());
            draft.setFriendlyWithAnimals(animalsCombo.getValue());
            draft.setSpecialCare(specialCareArea.getText());
            draft.setLocation(locationField.getText());
            draft.setCity(cityField.getText());
            draft.setContactNumber(contactField.getText());
            draft.setPreferredContactMethod(contactMethodCombo.getValue());

            submitBtn.setDisable(true);
            giveProgress.setVisible(true);
            giveUploadStatusLabel.setText("Starting Cloudinary upload...");

            List<File> filesCopy = new ArrayList<>(selectedNewFiles);
            int pIdx = selectedPrimaryIndex;
            controller.submitNewListing(draft, filesCopy, pIdx,
                    msg -> Platform.runLater(() -> giveUploadStatusLabel.setText(msg)))
                    .whenComplete((saved, ex) -> Platform.runLater(() -> {
                        submitBtn.setDisable(false);
                        giveProgress.setVisible(false);
                        if (ex != null) {
                            giveUploadStatusLabel.setText("");
                            showAlert(Alert.AlertType.ERROR, "Submission Failed",
                                    FirebaseAuthService.extractUserMessage(ex));
                            return;
                        }
                        showAlert(Alert.AlertType.INFORMATION, "Listing Submitted",
                                "Thank you! Listing " + saved.getPetId() + " for " + saved.getPetName()
                                        + " has been submitted with status PENDING_APPROVAL.\n"
                                        + "It will appear publicly in 'Adopt a Pet' once an Admin approves it.");
                        resetForm.run();
                        refreshAllData(true);
                        switchTab("MY");
                    }));
        });

        GridPane petGridForm = formGrid();
        petGridForm.addRow(0, lbl("Pet Name *"), petNameField, lbl("Pet Type *"), new VBox(4, petTypeCombo, customTypeField));
        petGridForm.addRow(1, lbl("Breed"), breedField, lbl("Age *"), ageField);
        petGridForm.addRow(2, lbl("Gender *"), genderCombo, lbl("Color *"), colorField);
        petGridForm.addRow(3, lbl("Weight"), weightField, lbl("Vaccination *"), vacCombo);
        petGridForm.addRow(4, lbl("Health Condition *"), healthCombo, lbl("Neutered/Spayed"), neuteredCombo);

        GridPane adoptGridForm = formGrid();
        adoptGridForm.addRow(0, lbl("Friendly w/ Kids"), kidsCombo, lbl("Friendly w/ Animals"), animalsCombo);
        adoptGridForm.addRow(1, lbl("Current Location *"), locationField, lbl("City *"), cityField);
        adoptGridForm.addRow(2, lbl("Contact Number *"), contactField, lbl("Contact Method"), contactMethodCombo);

        Button autofillBtn = new Button("Autofill");
        autofillBtn.setStyle(outlineButtonStyle());
        autofillBtn.setCursor(javafx.scene.Cursor.HAND);
        autofillBtn.setOnMouseEntered(e -> autofillBtn.setStyle(
                "-fx-background-color:#E7F6EE;-fx-text-fill:" + DARK + ";-fx-font-weight:bold;"
                        + "-fx-border-color:" + GREEN + ";-fx-border-radius:10px;"
                        + "-fx-background-radius:10px;-fx-padding:9px 16px;-fx-cursor:hand;"));
        autofillBtn.setOnMouseExited(e -> autofillBtn.setStyle(outlineButtonStyle()));
        autofillBtn.setOnAction(e -> {
            petNameField.setText("Bruno");
            petTypeCombo.setValue("Dog");
            customTypeField.clear();
            breedField.setText("Labrador Retriever");
            ageField.setText("2 Years");
            genderCombo.setValue("Male");
            colorField.setText("Golden");
            weightField.setText("18 kg");
            vacCombo.setValue("Fully Vaccinated");
            healthCombo.setValue("Healthy");
            neuteredCombo.setValue("Yes");
            reasonArea.setText("Relocating for work and looking for a loving, caring family who can give Bruno the time and space he deserves.");
            personalityArea.setText("Playful, affectionate, well-trained, and friendly on a leash. Loves walks and playing fetch.");
            kidsCombo.setValue("Yes");
            animalsCombo.setValue("Yes");
            specialCareArea.setText("Balanced dry dog food twice daily, fresh water, and regular evening walks.");
            locationField.setText("FC Road, Deccan");
            cityField.setText("Pune");
            if (contactField.getText() == null || contactField.getText().isBlank()) {
                UserProfile logged = SessionManager.getInstance().getCurrentProfile();
                if (logged != null && logged.getMobileNumber() != null && !logged.getMobileNumber().isBlank()) {
                    contactField.setText(logged.getMobileNumber().trim());
                } else {
                    contactField.setText("9876543210");
                }
            }
            contactMethodCombo.setValue("Phone Call");
            declarationCheck.setSelected(true);
        });

        HBox petInfoHeader = new HBox(10, sectionHeading("1. Pet Information"), new Region(), autofillBtn);
        HBox.setHgrow(petInfoHeader.getChildren().get(1), Priority.ALWAYS);
        petInfoHeader.setAlignment(Pos.CENTER_LEFT);

        HBox actionRow = new HBox(10, submitBtn, resetBtn, cancelBtn, giveProgress, giveUploadStatusLabel);
        actionRow.setAlignment(Pos.CENTER_LEFT);

        VBox formCard = new VBox(14,
                petInfoHeader, petGridForm,
                sectionHeading("2. Pet Photos (Select 1 or more; mark one Primary)"),
                new HBox(10, addPhotosBtn, new Label("Supported: JPG, JPEG, PNG, WEBP (max 10 MB each)")),
                giveImagePreviewPane,
                sectionHeading("3. Adoption Information"),
                new VBox(6, lbl("Reason for Giving Pet *"), reasonArea),
                new VBox(6, lbl("Pet's Personality"), personalityArea),
                new VBox(6, lbl("Special Care Requirements"), specialCareArea),
                adoptGridForm,
                declarationCheck,
                actionRow
        );
        formCard.setPadding(new Insets(20));
        formCard.setStyle("-fx-background-color:white;-fx-background-radius:14px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:14px;");

        return new VBox(14, info, formCard);
    }

    private void refreshGiveImagePreviews() {
        giveImagePreviewPane.getChildren().clear();
        if (selectedNewFiles.isEmpty()) {
            giveImagePreviewPane.getChildren().add(
                    new Label("No photos selected yet. Add JPG, JPEG, PNG, or WEBP images."));
            return;
        }
        for (int i = 0; i < selectedNewFiles.size(); i++) {
            final int idx = i;
            File f = selectedNewFiles.get(i);
            boolean isPrimary = (i == selectedPrimaryIndex);

            ImageView iv = new ImageView(new Image(f.toURI().toString(), 110, 82, true, true));
            iv.setFitWidth(110);
            iv.setFitHeight(82);
            iv.setPreserveRatio(true);

            Button primaryBtn = new Button(isPrimary ? "★ Primary" : "Set Primary");
            primaryBtn.setStyle(isPrimary
                    ? "-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-size:10px;-fx-font-weight:bold;-fx-background-radius:6px;"
                    : "-fx-background-color:#E2E8F0;-fx-text-fill:#1E293B;-fx-font-size:10px;-fx-background-radius:6px;");
            primaryBtn.setOnAction(e -> {
                selectedPrimaryIndex = idx;
                refreshGiveImagePreviews();
            });

            Button replaceBtn = new Button("Replace");
            replaceBtn.setStyle("-fx-font-size:10px;-fx-padding:3 6;");
            replaceBtn.setOnAction(e -> {
                FileChooser fc = new FileChooser();
                fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.jpg", "*.jpeg", "*.png", "*.webp"));
                File replacement = fc.showOpenDialog(replaceBtn.getScene().getWindow());
                if (replacement != null && CloudinaryService.validateImageFile(replacement) == null) {
                    selectedNewFiles.set(idx, replacement);
                    refreshGiveImagePreviews();
                }
            });

            Button removeBtn = new Button("Remove");
            removeBtn.setStyle("-fx-background-color:#FEE2E2;-fx-text-fill:#991B1B;-fx-font-size:10px;-fx-background-radius:6px;");
            removeBtn.setOnAction(e -> {
                selectedNewFiles.remove(idx);
                if (selectedPrimaryIndex >= selectedNewFiles.size()) {
                    selectedPrimaryIndex = Math.max(0, selectedNewFiles.size() - 1);
                }
                refreshGiveImagePreviews();
            });

            VBox thumb = new VBox(5, iv, new Label(trimName(f.getName())), primaryBtn, new HBox(4, replaceBtn, removeBtn));
            thumb.setAlignment(Pos.CENTER);
            thumb.setPadding(new Insets(8));
            thumb.setStyle("-fx-background-color:white;-fx-border-color:" + (isPrimary ? GREEN : BORDER)
                    + ";-fx-border-width:" + (isPrimary ? "2" : "1") + ";-fx-border-radius:8px;-fx-background-radius:8px;");
            giveImagePreviewPane.getChildren().add(thumb);
        }
    }

    // ================= TAB 3: MY ADOPTION LISTINGS & REQUESTS =================

    private Node buildMyListingsSection() {
        myListingsCountLabel = new Label("My Submitted Listings (0)");
        myListingsCountLabel.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");
        myListingsBox = new VBox(10);

        VBox myCard = new VBox(12, myListingsCountLabel, myListingsBox);
        myCard.setPadding(new Insets(16));
        myCard.setStyle("-fx-background-color:white;-fx-background-radius:14px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:14px;");

        // Incoming requests for the user's own pets
        Label incomingTitle = new Label("Incoming Adoption Requests (For My Pets)");
        incomingTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");
        incomingTable = buildIncomingRequestsTable();
        incomingTable.setItems(incomingRequests);
        VBox incomingCard = new VBox(10, incomingTitle,
                new Label("Accepting a request marks the pet as ADOPTION_PENDING and notifies Admin for final review."),
                incomingTable);
        incomingCard.setPadding(new Insets(16));
        incomingCard.setMinWidth(0);
        incomingCard.setMaxWidth(Double.MAX_VALUE);
        incomingCard.setStyle("-fx-background-color:white;-fx-background-radius:14px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:14px;");

        // Outgoing adoption applications sent by this user
        Label sentTitle = new Label("My Sent Adoption Applications");
        sentTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");
        sentRequestsTable = buildSentRequestsTable();
        VBox sentCard = new VBox(10, sentTitle, sentRequestsTable);
        sentCard.setPadding(new Insets(16));
        sentCard.setMinWidth(0);
        sentCard.setMaxWidth(Double.MAX_VALUE);
        sentCard.setStyle("-fx-background-color:white;-fx-background-radius:14px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:14px;");

        return new VBox(16, myCard, incomingCard, sentCard);
    }

    private void renderMyListings() {
        if (myListingsBox == null) return;
        myListingsBox.getChildren().clear();
        myListingsCountLabel.setText("My Submitted Listings (" + myListings.size() + ")");
        if (myListings.isEmpty()) {
            Button cta = new Button("+ Give a Pet for Adoption");
            cta.setStyle(primaryButtonStyle());
            cta.setOnAction(e -> switchTab("GIVE"));
            VBox empty = new VBox(8, new Label("You haven't submitted any pets for adoption yet."), cta);
            empty.setAlignment(Pos.CENTER);
            empty.setPadding(new Insets(20));
            myListingsBox.getChildren().add(empty);
            return;
        }
        for (AdoptionListing l : myListings) {
            ImageView iv = loadRemoteImage(l.getPrimaryImageUrl(), 90, 72);
            iv.setPreserveRatio(false);
            Rectangle clip = new Rectangle(90, 72);
            clip.setArcWidth(10);
            clip.setArcHeight(10);
            iv.setClip(clip);

            Label name = new Label(l.getPetName() + " (" + l.getPetType() + ")  •  " + l.getPetId());
            name.setStyle("-fx-font-size:15px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");
            Label meta = new Label("Submitted: " + formatDate(l.getCreatedAt()) + "  •  📍 " + l.getDisplayLocation()
                    + "  •  📷 " + l.getImages().size() + " photo(s)");
            meta.setStyle("-fx-font-size:11.5px;-fx-text-fill:#547468;");

            VBox info = new VBox(4, name, meta);
            if (!l.getRejectionReason().isBlank()) {
                Label rej = new Label("Admin Rejection Reason: " + l.getRejectionReason());
                rej.setStyle("-fx-font-size:11.5px;-fx-text-fill:#991B1B;-fx-font-weight:bold;");
                rej.setWrapText(true);
                info.getChildren().add(rej);
            } else if (!l.getAdminNotes().isBlank()) {
                Label note = new Label("Admin Note: " + l.getAdminNotes());
                note.setStyle("-fx-font-size:11.5px;-fx-text-fill:#1D4ED8;-fx-font-weight:bold;");
                note.setWrapText(true);
                info.getChildren().add(note);
            }

            Label statusBadge = statusChip(l.getStatus(), l.getStatusDisplayLabel());

            Button viewBtn = new Button("View");
            viewBtn.setStyle(outlineButtonStyle());
            viewBtn.setOnAction(e -> showListingDetailsModal(l));

            Button editBtn = new Button("Edit / Photos");
            editBtn.setStyle(outlineButtonStyle());
            editBtn.setDisable(AdoptionListing.STATUS_ADOPTED.equals(l.getStatus()));
            editBtn.setOnAction(e -> showEditListingDialog(l));

            Button closeBtn = new Button("Close");
            closeBtn.setStyle(outlineButtonStyle());
            closeBtn.setDisable(AdoptionListing.STATUS_CLOSED.equals(l.getStatus())
                    || AdoptionListing.STATUS_ADOPTED.equals(l.getStatus()));
            closeBtn.setOnAction(e -> controller.closeOwnerListing(l).whenComplete((v, ex) -> Platform.runLater(() -> {
                if (ex != null) showAlert(Alert.AlertType.ERROR, "Error", FirebaseAuthService.extractUserMessage(ex));
                else refreshAllData(true);
            })));

            Button delBtn = new Button("Delete");
            delBtn.setStyle("-fx-background-color:#FEE2E2;-fx-text-fill:#991B1B;-fx-font-weight:bold;"
                    + "-fx-background-radius:8px;-fx-padding:8px 12px;-fx-cursor:hand;");
            delBtn.setOnAction(e -> {
                Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                        "Delete listing " + l.getPetId() + " (" + l.getPetName() + ")?\n"
                                + "Deletion is blocked if an active adoption request exists.",
                        ButtonType.OK, ButtonType.CANCEL);
                confirm.showAndWait().ifPresent(btn -> {
                    if (btn == ButtonType.OK) {
                        controller.deleteOwnerListing(l).whenComplete((v, ex) -> Platform.runLater(() -> {
                            if (ex != null) {
                                showAlert(Alert.AlertType.WARNING, "Cannot Delete Listing",
                                        FirebaseAuthService.extractUserMessage(ex));
                            } else {
                                refreshAllData(true);
                            }
                        }));
                    }
                });
            });

            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            HBox row = new HBox(12, iv, info, sp, statusBadge, viewBtn, editBtn, closeBtn, delBtn);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(10));
            row.setStyle("-fx-background-color:#F8FCFA;-fx-border-color:" + BORDER
                    + ";-fx-border-radius:10px;-fx-background-radius:10px;");
            myListingsBox.getChildren().add(row);
        }
    }

    private TableView<AdoptionRequest> buildIncomingRequestsTable() {
        TableView<AdoptionRequest> t = new TableView<>();
        t.setMinWidth(0);
        t.setMaxWidth(Double.MAX_VALUE);
        t.setPrefHeight(220);
        t.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        t.setPlaceholder(new Label("No incoming adoption requests yet."));

        TableColumn<AdoptionRequest, String> idCol = col("Request ID", 115, r -> r.getRequestId());
        TableColumn<AdoptionRequest, String> petCol = col("Pet", 110, r -> r.getPetName() + " (" + r.getPetId() + ")");
        TableColumn<AdoptionRequest, String> appCol = col("Applicant", 130, r -> r.getApplicantName());
        TableColumn<AdoptionRequest, String> phoneCol = col("Contact", 115, r -> r.getApplicantContact());
        TableColumn<AdoptionRequest, String> houseCol = col("Housing", 120, r -> r.getHousingType());
        TableColumn<AdoptionRequest, String> cityCol = col("City", 100, r -> r.getCity());
        TableColumn<AdoptionRequest, String> statusCol = col("Status", 120, r -> r.getStatusDisplayLabel());

        TableColumn<AdoptionRequest, Void> actCol = new TableColumn<>("Actions");
        actCol.setPrefWidth(290);
        actCol.setCellFactory(c -> new TableCell<>() {
            private final Button viewBtn = new Button("View");
            private final Button accBtn = new Button("Accept");
            private final Button rejBtn = new Button("Reject");
            private final Button copyBtn = new Button("Contact");
            private final HBox box = new HBox(5, viewBtn, accBtn, rejBtn, copyBtn);
            {
                viewBtn.setStyle("-fx-font-size:11px;");
                accBtn.setStyle("-fx-background-color:#DCFCE7;-fx-text-fill:#166534;-fx-font-weight:bold;-fx-font-size:11px;");
                rejBtn.setStyle("-fx-background-color:#FEE2E2;-fx-text-fill:#991B1B;-fx-font-weight:bold;-fx-font-size:11px;");
                copyBtn.setStyle("-fx-background-color:#DBEAFE;-fx-text-fill:#1D4ED8;-fx-font-size:11px;");
                viewBtn.setOnAction(e -> showRequestDetailsModal(getTableRow().getItem()));
                copyBtn.setOnAction(e -> {
                    AdoptionRequest r = getTableRow().getItem();
                    if (r != null) copyToClipboard(r.getApplicantContact(), "Applicant phone copied: " + r.getApplicantContact());
                });
                accBtn.setOnAction(e -> {
                    AdoptionRequest r = getTableRow().getItem();
                    if (r == null) return;
                    TextInputDialog dlg = new TextInputDialog("Happy to proceed — pending admin verification.");
                    dlg.setTitle("Accept Adoption Request");
                    dlg.setHeaderText("Accept " + r.getApplicantName() + " for " + r.getPetName() + "?");
                    dlg.setContentText("Optional remarks:");
                    dlg.showAndWait().ifPresent(notes ->
                            controller.ownerAcceptRequest(r, notes).whenComplete((v, ex) -> Platform.runLater(() -> {
                                if (ex != null) showAlert(Alert.AlertType.ERROR, "Error", FirebaseAuthService.extractUserMessage(ex));
                                else {
                                    showAlert(Alert.AlertType.INFORMATION, "Request Accepted",
                                            "Request accepted! Listing status is now ADOPTION_PENDING and Admin has been queued for final review.");
                                    refreshAllData(true);
                                }
                            })));
                });
                rejBtn.setOnAction(e -> {
                    AdoptionRequest r = getTableRow().getItem();
                    if (r == null) return;
                    TextInputDialog dlg = new TextInputDialog();
                    dlg.setTitle("Reject Adoption Request");
                    dlg.setHeaderText("Reject request " + r.getRequestId() + "?");
                    dlg.setContentText("Reason / remarks:");
                    dlg.showAndWait().ifPresent(notes ->
                            controller.ownerRejectRequest(r, notes).whenComplete((v, ex) -> Platform.runLater(() -> {
                                if (ex != null) showAlert(Alert.AlertType.ERROR, "Error", FirebaseAuthService.extractUserMessage(ex));
                                else refreshAllData(true);
                            })));
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                AdoptionRequest r = empty ? null : getTableRow().getItem();
                if (empty || r == null) {
                    setGraphic(null);
                } else {
                    boolean canAct = AdoptionRequest.STATUS_PENDING.equals(r.getStatus());
                    accBtn.setDisable(!canAct);
                    rejBtn.setDisable(!canAct);
                    setGraphic(box);
                }
            }
        });

        t.getColumns().addAll(idCol, petCol, appCol, phoneCol, houseCol, cityCol, statusCol, actCol);
        return t;
    }

    private TableView<AdoptionRequest> buildSentRequestsTable() {
        TableView<AdoptionRequest> t = new TableView<>();
        t.setMinWidth(0);
        t.setMaxWidth(Double.MAX_VALUE);
        t.setPrefHeight(190);
        t.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        t.setPlaceholder(new Label("You have not submitted any adoption requests yet."));
        t.getColumns().addAll(
                col("Request ID", 120, AdoptionRequest::getRequestId),
                col("Pet Name", 130, AdoptionRequest::getPetName),
                col("Pet ID", 120, AdoptionRequest::getPetId),
                col("Submitted", 110, r -> formatDate(r.getCreatedAt())),
                col("Status", 135, AdoptionRequest::getStatusDisplayLabel),
                col("Owner Remarks", 200, AdoptionRequest::getOwnerRemarks),
                col("Admin Notes", 200, AdoptionRequest::getAdminNotes)
        );
        return t;
    }

    // ================= MODALS =================

    private void showAdoptionRequestDialog(AdoptionListing pet, Button clickedBtn) {
        if (!areAllAgreementsAccepted()) {
            showAlert(Alert.AlertType.WARNING, "Adoption Agreement",
                    "Please accept all three agreement checkboxes before adopting.");
            return;
        }

        System.out.println("[Adoption] Selected pet ID retrieved");
        if (pet == null || pet.getPetId() == null || pet.getPetId().isBlank()) {
            showAlert(Alert.AlertType.WARNING, "Invalid Pet Listing",
                    "Could not identify the selected pet listing.");
            return;
        }
        if (pet.getOwnerId() == null || pet.getOwnerId().isBlank()) {
            showAlert(Alert.AlertType.WARNING, "Missing Owner Information",
                    "Missing owner information for this pet listing.");
            return;
        }

        System.out.println("[Adoption] Logged-in user profile retrieved");
        SessionManager session = SessionManager.getInstance();
        String currentUid = session.getCurrentUser();
        UserProfile profile = session.getCurrentProfile();
        if (!session.isAuthenticated() || currentUid == null || currentUid.isBlank()) {
            showAlert(Alert.AlertType.WARNING, "Sign In Required",
                    "Please sign in to submit an adoption request.");
            return;
        }

        System.out.println("[Adoption] Checking existing adoption requests");
        String guard = AdoptionController.checkCanSubmitRequest(pet, currentUid, mySentRequests);
        if (guard != null) {
            showAlert(Alert.AlertType.WARNING, "Cannot Submit Request", guard);
            if ("You have already submitted an adoption request for this pet.".equals(guard) && clickedBtn != null) {
                applyAdoptButtonState(clickedBtn, true, areAllAgreementsAccepted());
            }
            return;
        }

        System.out.println("[Adoption] Opening adoption request dialog");
        Stage modal = new Stage();
        modal.initModality(Modality.APPLICATION_MODAL);
        if (clickedBtn != null && clickedBtn.getScene() != null && clickedBtn.getScene().getWindow() != null) {
            modal.initOwner(clickedBtn.getScene().getWindow());
        }
        modal.setResizable(false);
        modal.setTitle("Adoption Request");

        // Palette matching JeevMitra theme
        final String dlgDarkGreen = "#1B5E42";
        final String dlgPrimaryGreen = "#16815F";
        final String dlgLightMint = "#F3FAF5";
        final String dlgBorder = "#D4E9DC";
        final String dlgDarkText = "#26352E";
        final String dlgSecondaryText = "#718078";

        Label heading = new Label("Adoption Request");
        heading.setStyle("-fx-font-size:21px;-fx-font-weight:bold;-fx-text-fill:" + dlgDarkGreen + ";");
        Label subtitle = new Label("Complete your contact details to send an adoption request for this pet.");
        subtitle.setStyle("-fx-font-size:12px;-fx-text-fill:" + dlgSecondaryText + ";");
        VBox headerBox = new VBox(2, heading, subtitle);

        // Selected Pet Summary Card
        StackPane photoBox = new StackPane();
        photoBox.setPrefSize(118, 102);
        photoBox.setMinSize(118, 102);
        photoBox.setMaxSize(118, 102);
        photoBox.setStyle("-fx-background-color:" + dlgLightMint + ";-fx-background-radius:12px;"
                + "-fx-border-color:" + dlgBorder + ";-fx-border-radius:12px;");
        String primaryUrl = pet.getPrimaryImageUrl();
        if (primaryUrl != null && !primaryUrl.isBlank()) {
            ImageView iv = loadRemoteImage(primaryUrl, 118, 102);
            iv.setPreserveRatio(false);
            iv.setSmooth(true);
            Rectangle clip = new Rectangle(118, 102);
            clip.setArcWidth(20);
            clip.setArcHeight(20);
            iv.setClip(clip);
            photoBox.getChildren().add(iv);
        } else {
            Label noPhoto = new Label("No Photo");
            noPhoto.setStyle("-fx-font-size:11px;-fx-font-weight:bold;-fx-text-fill:" + dlgSecondaryText + ";");
            photoBox.getChildren().add(noPhoto);
        }

        GridPane summaryGrid = new GridPane();
        summaryGrid.setHgap(12);
        summaryGrid.setVgap(4);
        addConfirmRow(summaryGrid, 0, "Pet Name:", safeText(pet.getPetName()));
        addConfirmRow(summaryGrid, 1, "Breed:", safeText(pet.getBreed()));
        addConfirmRow(summaryGrid, 2, "Age:", safeText(pet.getAge()));
        addConfirmRow(summaryGrid, 3, "Location:", safeText(pet.getDisplayLocation()));
        addConfirmRow(summaryGrid, 4, "Owner:", safeText(pet.getOwnerName().isBlank() ? "Registered Owner" : pet.getOwnerName()));
        addConfirmRow(summaryGrid, 5, "Listing Status:", safeText(pet.getStatusDisplayLabel()));

        Label summaryTitle = new Label("Selected Pet Summary");
        summaryTitle.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:" + dlgDarkGreen + ";");
        HBox summaryContent = new HBox(14, photoBox, summaryGrid);
        summaryContent.setAlignment(Pos.CENTER_LEFT);
        VBox summaryCard = new VBox(8, summaryTitle, summaryContent);
        summaryCard.setPadding(new Insets(12, 14, 12, 14));
        summaryCard.setStyle("-fx-background-color:" + dlgLightMint + ";-fx-background-radius:12px;"
                + "-fx-border-color:" + dlgBorder + ";-fx-border-radius:12px;");

        // Editable Adoption Request Form (pre-filled from UserProfile; leaves empty if unavailable)
        String dlgInputStyle = "-fx-background-color:#FFFFFF;-fx-border-color:" + dlgBorder
                + ";-fx-border-radius:9px;-fx-background-radius:9px;-fx-padding:8px 11px;"
                + "-fx-font-size:12.5px;-fx-text-fill:" + dlgDarkText + ";";

        TextField fullNameField = new TextField();
        fullNameField.setPromptText("Enter your full name");
        fullNameField.setStyle(dlgInputStyle);
        if (profile != null) {
            if (profile.getFullName() != null && !profile.getFullName().isBlank()) {
                fullNameField.setText(profile.getFullName().trim());
            } else if (profile.getDisplayName() != null && !profile.getDisplayName().isBlank()) {
                fullNameField.setText(profile.getDisplayName().trim());
            }
        }

        TextField phoneField = new TextField();
        phoneField.setPromptText("Enter your phone number");
        phoneField.setStyle(dlgInputStyle);
        if (profile != null && profile.getMobileNumber() != null && !profile.getMobileNumber().isBlank()) {
            phoneField.setText(profile.getMobileNumber().trim());
        }

        TextArea addressArea = new TextArea();
        addressArea.setPromptText("Enter your city or complete address");
        addressArea.setPrefRowCount(2);
        addressArea.setWrapText(true);
        addressArea.setStyle("-fx-control-inner-background:#FFFFFF;-fx-border-color:" + dlgBorder
                + ";-fx-border-radius:9px;-fx-background-radius:9px;-fx-font-size:12.5px;"
                + "-fx-text-fill:" + dlgDarkText + ";");
        if (profile != null && profile.getAddress() != null && !profile.getAddress().isBlank()) {
            addressArea.setText(profile.getAddress().trim());
        }

        TextArea reasonArea = new TextArea();
        reasonArea.setPromptText("Why do you want to adopt this pet?");
        reasonArea.setPrefRowCount(3);
        reasonArea.setWrapText(true);
        reasonArea.setStyle("-fx-control-inner-background:#FFFFFF;-fx-border-color:" + dlgBorder
                + ";-fx-border-radius:9px;-fx-background-radius:9px;-fx-font-size:12.5px;"
                + "-fx-text-fill:" + dlgDarkText + ";");

        Label formHeading = new Label("Adoption Request Form");
        formHeading.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:" + dlgDarkGreen + ";");

        VBox formBox = new VBox(8,
                formHeading,
                labeledDialogField("Full Name *", fullNameField, dlgDarkText),
                labeledDialogField("Phone Number *", phoneField, dlgDarkText),
                labeledDialogField("City / Address *", addressArea, dlgDarkText),
                labeledDialogField("Short Reason / Message (Optional)", reasonArea, dlgDarkText)
        );

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(20, 20);
        spinner.setVisible(false);
        spinner.setManaged(false);
        Label statusLbl = new Label("");
        statusLbl.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + dlgPrimaryGreen + ";");
        statusLbl.setVisible(false);
        statusLbl.setManaged(false);
        HBox progressBox = new HBox(8, spinner, statusLbl);
        progressBox.setAlignment(Pos.CENTER_LEFT);

        String cancelNormal = "-fx-background-color:#FFFFFF;-fx-text-fill:" + dlgDarkGreen
                + ";-fx-font-weight:bold;-fx-font-size:12.5px;-fx-border-color:" + dlgBorder
                + ";-fx-border-radius:10px;-fx-background-radius:10px;-fx-padding:9px 18px;-fx-cursor:hand;";
        String cancelHover = "-fx-background-color:" + dlgLightMint + ";-fx-text-fill:" + dlgDarkGreen
                + ";-fx-font-weight:bold;-fx-font-size:12.5px;-fx-border-color:" + dlgPrimaryGreen
                + ";-fx-border-radius:10px;-fx-background-radius:10px;-fx-padding:9px 18px;-fx-cursor:hand;";
        String confirmNormal = "-fx-background-color:" + dlgDarkGreen + ";-fx-text-fill:#FFFFFF;"
                + "-fx-font-weight:bold;-fx-font-size:12.5px;-fx-background-radius:10px;"
                + "-fx-padding:9px 20px;-fx-cursor:hand;";
        String confirmHover = "-fx-background-color:" + dlgPrimaryGreen + ";-fx-text-fill:#FFFFFF;"
                + "-fx-font-weight:bold;-fx-font-size:12.5px;-fx-background-radius:10px;"
                + "-fx-padding:9px 20px;-fx-cursor:hand;";

        Button cancelBtn = new Button("Cancel");
        cancelBtn.setStyle(cancelNormal);
        cancelBtn.setOnMouseEntered(ev -> { if (!cancelBtn.isDisabled()) cancelBtn.setStyle(cancelHover); });
        cancelBtn.setOnMouseExited(ev -> cancelBtn.setStyle(cancelNormal));

        Button confirmBtn = new Button("Confirm Adoption Request");
        confirmBtn.setStyle(confirmNormal);
        confirmBtn.setOnMouseEntered(ev -> { if (!confirmBtn.isDisabled()) confirmBtn.setStyle(confirmHover); });
        confirmBtn.setOnMouseExited(ev -> confirmBtn.setStyle(confirmNormal));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox buttonRow = new HBox(10, progressBox, spacer, cancelBtn, confirmBtn);
        buttonRow.setAlignment(Pos.CENTER_RIGHT);

        AtomicBoolean submitting = new AtomicBoolean(false);
        modal.setOnCloseRequest(ev -> {
            if (submitting.get()) {
                ev.consume();
            }
        });

        cancelBtn.setOnAction(e -> {
            if (!submitting.get()) {
                modal.close();
            }
        });

        confirmBtn.setOnAction(e -> {
            if (submitting.get()) {
                return;
            }
            System.out.println("[Adoption] Validating adoption request");
            String fullName = fullNameField.getText() == null ? "" : fullNameField.getText().trim();
            String phone = phoneField.getText() == null ? "" : phoneField.getText().trim();
            String address = addressArea.getText() == null ? "" : addressArea.getText().trim();
            String message = reasonArea.getText() == null ? "" : reasonArea.getText().trim();

            if (fullName.isEmpty()) {
                showAlert(Alert.AlertType.WARNING, "Validation Error", "Please enter your full name.");
                fullNameField.requestFocus();
                return;
            }
            if (phone.isEmpty()) {
                showAlert(Alert.AlertType.WARNING, "Validation Error", "Please enter your phone number.");
                phoneField.requestFocus();
                return;
            }
            if (!AdoptionController.isValidPhone(phone)) {
                showAlert(Alert.AlertType.WARNING, "Validation Error",
                        "Please enter a valid phone number (10 to 13 digits).");
                phoneField.requestFocus();
                return;
            }
            if (address.isEmpty()) {
                showAlert(Alert.AlertType.WARNING, "Validation Error",
                        "Please enter your city or complete address.");
                addressArea.requestFocus();
                return;
            }

            if (!submitting.compareAndSet(false, true)) {
                return;
            }

            // Lock controls while Firestore save is in progress
            confirmBtn.setDisable(true);
            cancelBtn.setDisable(true);
            spinner.setVisible(true);
            spinner.setManaged(true);
            statusLbl.setText("Saving request...");
            statusLbl.setVisible(true);
            statusLbl.setManaged(true);

            AdoptionRequest req = new AdoptionRequest();
            req.setApplicantName(fullName);
            req.setApplicantContact(phone);
            req.setApplicantAddress(address);
            req.setCity(extractCityFromAddress(address));
            if (profile != null && profile.getEmail() != null) {
                req.setApplicantEmail(profile.getEmail().trim());
            }
            req.setAdoptionReason(message);
            req.setLongTermCare(true);
            req.setHomeVerificationReady(true);

            System.out.println("[Adoption] Saving adoption request to Firestore");
            try {
                controller.submitAdoptionRequest(pet, req).whenComplete((saved, ex) -> Platform.runLater(() -> {
                    if (ex != null) {
                        ex.printStackTrace();
                        submitting.set(false);
                        confirmBtn.setDisable(false);
                        cancelBtn.setDisable(false);
                        spinner.setVisible(false);
                        spinner.setManaged(false);
                        statusLbl.setText("");
                        statusLbl.setVisible(false);
                        statusLbl.setManaged(false);
                        String errMsg = FirebaseAuthService.extractUserMessage(ex);
                        showAlert(Alert.AlertType.ERROR, "Adoption Request Failed", errMsg);
                        if ("You have already submitted an adoption request for this pet.".equals(errMsg) && clickedBtn != null) {
                            applyAdoptButtonState(clickedBtn, true, areAllAgreementsAccepted());
                        }
                        return;
                    }

                    System.out.println("[Adoption] Firestore save successful");
                    submitting.set(false);

                    System.out.println("[Adoption] Updating selected pet card");
                    mySentRequests.add(saved);
                    if (clickedBtn != null) {
                        applyAdoptButtonState(clickedBtn, true, areAllAgreementsAccepted());
                    }
                    updateAdoptNowButtonsState();
                    if (sentRequestsTable != null) {
                        sentRequestsTable.setItems(FXCollections.observableArrayList(mySentRequests));
                    }

                    modal.close();
                    refreshAllData(true);
                    System.out.println("[Adoption] Adoption request completed");

                    showAlert(Alert.AlertType.INFORMATION, "Adoption Request",
                            "Adoption request submitted! Admin will review your request.");
                }));
            } catch (Exception ex) {
                ex.printStackTrace();
                submitting.set(false);
                confirmBtn.setDisable(false);
                cancelBtn.setDisable(false);
                spinner.setVisible(false);
                spinner.setManaged(false);
                statusLbl.setText("");
                statusLbl.setVisible(false);
                statusLbl.setManaged(false);
                showAlert(Alert.AlertType.ERROR, "Adoption Request Failed",
                        FirebaseAuthService.extractUserMessage(ex));
            }
        });

        VBox card = new VBox(14, headerBox, summaryCard, formBox, buttonRow);
        card.setPadding(new Insets(20));
        card.setStyle("-fx-background-color:#FFFFFF;-fx-background-radius:16px;"
                + "-fx-border-color:" + dlgBorder + ";-fx-border-radius:16px;");
        card.setEffect(new DropShadow(16, 0, 4, Color.rgb(27, 94, 66, 0.14)));

        ScrollPane sp = new ScrollPane(card);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.setStyle("-fx-background:" + dlgLightMint + ";-fx-background-color:" + dlgLightMint + ";-fx-padding:12;");

        Scene scene = new Scene(sp, 560, 615);
        modal.setScene(scene);
        modal.showAndWait();
    }

    private VBox labeledDialogField(String labelText, Control control, String textColor) {
        Label l = new Label(labelText);
        l.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + textColor + ";");
        VBox box = new VBox(4, l, control);
        return box;
    }

    private static String extractCityFromAddress(String address) {
        if (address == null || address.isBlank()) return "";
        String trimmed = address.trim();
        int lastComma = trimmed.lastIndexOf(',');
        if (lastComma >= 0 && lastComma + 1 < trimmed.length()) {
            String candidate = trimmed.substring(lastComma + 1).trim();
            if (!candidate.isEmpty()) return candidate;
        }
        return trimmed;
    }

    private void addConfirmRow(GridPane grid, int row, String key, String value) {
        Label k = new Label(key);
        k.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#45675B;");
        Label v = new Label(value);
        v.setWrapText(true);
        v.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");
        grid.addRow(row, k, v);
    }

    private static String resolveAdopterDisplayName(UserProfile profile, String uid) {
        if (profile != null) {
            if (profile.getDisplayName() != null && !profile.getDisplayName().isBlank()) {
                return profile.getDisplayName().trim();
            }
            if (profile.getFullName() != null && !profile.getFullName().isBlank()) {
                return profile.getFullName().trim();
            }
            if (profile.getEmail() != null && !profile.getEmail().isBlank()) {
                String email = profile.getEmail().trim();
                int at = email.indexOf('@');
                return at > 0 ? email.substring(0, at) : email;
            }
        }
        return "User (" + (uid.length() > 6 ? uid.substring(0, 6) : uid) + ")";
    }

    private static String safeText(String value) {
        return (value == null || value.isBlank()) ? "Not specified" : value.trim();
    }

    private void showEditListingDialog(AdoptionListing existing) {
        Stage modal = new Stage();
        modal.initModality(Modality.APPLICATION_MODAL);
        modal.setTitle("Edit Listing — " + existing.getPetId());

        TextField nameF = styledField(""); nameF.setText(existing.getPetName());
        TextField breedF = styledField(""); breedF.setText(existing.getBreed());
        TextField ageF = styledField(""); ageF.setText(existing.getAge());
        ComboBox<String> genderC = styledCombo(List.of("Male", "Female", "Unknown")); genderC.setValue(existing.getGender());
        TextField colorF = styledField(""); colorF.setText(existing.getColor());
        ComboBox<String> vacC = styledCombo(List.of("Fully Vaccinated", "Partially Vaccinated", "Not Vaccinated", "Unknown"));
        vacC.setValue(existing.getVaccinationStatus().isBlank() ? "Unknown" : existing.getVaccinationStatus());
        ComboBox<String> healthC = styledCombo(List.of("Healthy", "Under Treatment", "Special Needs", "Recovering"));
        healthC.setValue(existing.getHealthCondition().isBlank() ? "Healthy" : existing.getHealthCondition());
        TextField locF = styledField(""); locF.setText(existing.getLocation());
        TextField cityF = styledField(""); cityF.setText(existing.getCity());
        TextField contactF = styledField(""); contactF.setText(existing.getContactNumber());
        TextArea reasonA = styledArea("", 2); reasonA.setText(existing.getAdoptionReason());
        TextArea persA = styledArea("", 2); persA.setText(existing.getPersonality());

        List<String> keptUrls = new ArrayList<>(existing.getImages());
        List<File> addedFiles = new ArrayList<>();
        int[] primaryIdx = { Math.max(0, keptUrls.indexOf(existing.getPrimaryImageUrl())) };

        FlowPane preview = new FlowPane(8, 8);
        Runnable renderPreviews = new Runnable() {
            @Override
            public void run() {
                preview.getChildren().clear();
                for (int i = 0; i < keptUrls.size(); i++) {
                    final int idx = i;
                    ImageView iv = loadRemoteImage(keptUrls.get(i), 80, 62);
                    Button prim = new Button(primaryIdx[0] == idx ? "★" : "Primary");
                    prim.setOnAction(e -> { primaryIdx[0] = idx; run(); });
                    Button rem = new Button("✕");
                    rem.setOnAction(e -> {
                        keptUrls.remove(idx);
                        if (primaryIdx[0] >= keptUrls.size() + addedFiles.size()) primaryIdx[0] = 0;
                        run();
                    });
                    VBox box = new VBox(3, iv, new HBox(3, prim, rem));
                    box.setAlignment(Pos.CENTER);
                    preview.getChildren().add(box);
                }
                for (int j = 0; j < addedFiles.size(); j++) {
                    final int idx = keptUrls.size() + j;
                    final int fj = j;
                    ImageView iv = new ImageView(new Image(addedFiles.get(j).toURI().toString(), 80, 62, true, true));
                    Button prim = new Button(primaryIdx[0] == idx ? "★" : "Primary");
                    prim.setOnAction(e -> { primaryIdx[0] = idx; run(); });
                    Button rem = new Button("✕");
                    rem.setOnAction(e -> { addedFiles.remove(fj); run(); });
                    VBox box = new VBox(3, iv, new HBox(3, prim, rem));
                    box.setAlignment(Pos.CENTER);
                    preview.getChildren().add(box);
                }
            }
        };
        renderPreviews.run();

        Button addImgBtn = new Button("+ Add Photo");
        addImgBtn.setStyle(outlineButtonStyle());
        addImgBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.jpg", "*.jpeg", "*.png", "*.webp"));
            List<File> picked = fc.showOpenMultipleDialog(modal);
            if (picked != null) {
                for (File f : picked) {
                    if (CloudinaryService.validateImageFile(f) == null) addedFiles.add(f);
                }
                renderPreviews.run();
            }
        });

        Label statusLbl = new Label("");
        Button saveBtn = new Button("Save Changes");
        saveBtn.setStyle(primaryButtonStyle());
        saveBtn.setOnAction(e -> {
            existing.setPetName(nameF.getText());
            existing.setBreed(breedF.getText());
            existing.setAge(ageF.getText());
            existing.setGender(genderC.getValue());
            existing.setColor(colorF.getText());
            existing.setVaccinationStatus(vacC.getValue());
            existing.setHealthCondition(healthC.getValue());
            existing.setLocation(locF.getText());
            existing.setCity(cityF.getText());
            existing.setContactNumber(contactF.getText());
            existing.setAdoptionReason(reasonA.getText());
            existing.setPersonality(persA.getText());
            saveBtn.setDisable(true);
            controller.updateOwnerListing(existing, keptUrls, addedFiles, primaryIdx[0],
                    m -> Platform.runLater(() -> statusLbl.setText(m)))
                    .whenComplete((v, ex) -> Platform.runLater(() -> {
                        saveBtn.setDisable(false);
                        if (ex != null) showAlert(Alert.AlertType.ERROR, "Update Failed", FirebaseAuthService.extractUserMessage(ex));
                        else { modal.close(); refreshAllData(true); }
                    }));
        });

        GridPane gp = formGrid();
        gp.addRow(0, lbl("Pet Name"), nameF, lbl("Breed"), breedF);
        gp.addRow(1, lbl("Age"), ageF, lbl("Gender"), genderC);
        gp.addRow(2, lbl("Color"), colorF, lbl("Vaccination"), vacC);
        gp.addRow(3, lbl("Health"), healthC, lbl("Contact"), contactF);
        gp.addRow(4, lbl("Location"), locF, lbl("City"), cityF);

        VBox content = new VBox(10, gp, lbl("Adoption Reason"), reasonA, lbl("Personality"), persA,
                new HBox(10, lbl("Photos"), addImgBtn), preview, new HBox(10, saveBtn, statusLbl));
        content.setPadding(new Insets(16));
        ScrollPane sc = new ScrollPane(content);
        sc.setFitToWidth(true);
        modal.setScene(new Scene(sc, 680, 620));
        modal.showAndWait();
    }

    private void showListingDetailsModal(AdoptionListing p) {
        Stage modal = new Stage();
        modal.initModality(Modality.APPLICATION_MODAL);
        modal.setTitle(p.getPetName() + " — " + p.getPetId());

        FlowPane gallery = new FlowPane(8, 8);
        if (isDemoPet(p)) {
            ImageView demoIv = loadLocalResourceImage(LOCAL_DEMO_IMAGES.get(p.getPetId()), 260, 190);
            demoIv.setPreserveRatio(true);
            gallery.getChildren().add(demoIv);
        }
        for (String url : p.getImages()) {
            ImageView iv = loadRemoteImage(url, 180, 140);
            iv.setPreserveRatio(true);
            gallery.getChildren().add(iv);
        }
        String details = "Listing ID: " + p.getPetId() + "\n"
                + "Status: " + p.getStatusDisplayLabel() + "\n"
                + "Owner: " + p.getOwnerName() + " | Contact: " + p.getContactNumber()
                + " (" + p.getPreferredContactMethod() + ")\n"
                + "Type / Breed: " + p.getPetType() + " • " + p.getBreed() + "\n"
                + "Age / Gender / Color / Weight: " + p.getAge() + " • " + p.getGender()
                + " • " + p.getColor() + (p.getWeight().isBlank() ? "" : " • " + p.getWeight()) + "\n"
                + "Vaccination: " + p.getVaccinationStatus() + " | Health: " + p.getHealthCondition()
                + " | Neutered/Spayed: " + p.getNeuteredSpayed() + "\n"
                + "Friendly w/ Children: " + p.getFriendlyWithChildren()
                + " | Friendly w/ Animals: " + p.getFriendlyWithAnimals() + "\n"
                + "Location: " + p.getDisplayLocation() + "\n\n"
                + "Reason for Rehoming:\n" + p.getAdoptionReason() + "\n\n"
                + "Personality:\n" + p.getPersonality() + "\n\n"
                + "Special Care:\n" + (p.getSpecialCare().isBlank() ? "None" : p.getSpecialCare());
        TextArea info = new TextArea(details);
        info.setEditable(false);
        info.setWrapText(true);
        info.setPrefRowCount(12);

        VBox box = new VBox(12, gallery, info);
        box.setPadding(new Insets(16));
        modal.setScene(new Scene(new ScrollPane(box), 640, 560));
        modal.showAndWait();
    }

    private void showRequestDetailsModal(AdoptionRequest r) {
        if (r == null) return;
        String msg = "Request ID: " + r.getRequestId()
                + "\nPet: " + r.getPetName() + " (" + r.getPetId() + ")"
                + "\nStatus: " + r.getStatusDisplayLabel()
                + "\nApplicant: " + r.getApplicantName()
                + "\nContact: " + r.getApplicantContact()
                + "\nEmail: " + r.getApplicantEmail()
                + "\nAddress: " + r.getApplicantAddress() + ", " + r.getCity()
                + "\nHousing Type: " + r.getHousingType()
                + "\nPrevious Pet Experience: " + r.getPreviousPetExperience()
                + "\nHome Verification Ready: " + (r.isHomeVerificationReady() ? "Yes" : "No")
                + "\n\nAdoption Reason:\n" + r.getAdoptionReason()
                + (r.getOwnerRemarks().isBlank() ? "" : "\n\nOwner Remarks:\n" + r.getOwnerRemarks())
                + (r.getAdminNotes().isBlank() ? "" : "\n\nAdmin Notes:\n" + r.getAdminNotes());
        showAlert(Alert.AlertType.INFORMATION, "Adoption Request Details", msg);
    }

    // ================= SMALL UI HELPERS =================

    private VBox whyAdoptCard() {
        Label heading = new Label("♥ Why Adopt?");
        heading.setStyle("-fx-font-size:17px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");
        Label points = new Label(
                "✓  Save a life — give an animal a second chance.\n"
                        + "✓  Find a loyal friend — enjoy unconditional love.\n"
                        + "✓  Create a safer, kinder community.");
        points.setWrapText(true);
        points.setStyle("-fx-font-size:12px;-fx-text-fill:#45675B;");
        VBox card = new VBox(10, heading, points);
        card.setPadding(new Insets(14));
        card.setMinWidth(235);
        card.setStyle("-fx-background-color:white;-fx-background-radius:15px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:15px;");
        return card;
    }

    private VBox guidelinesCard() {
        Label heading = new Label("Adoption Guidelines");
        heading.setStyle("-fx-font-size:17px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";");
        Label points = new Label(
                "✓  Be ready for long-term care & vet checkups.\n"
                        + "✓  Meet the pet & owner before finalizing.\n"
                        + "✓  Home verification may be required.\n"
                        + "✓  Admin reviews every listing & completion.");
        points.setWrapText(true);
        points.setStyle("-fx-font-size:12px;-fx-text-fill:#45675B;");
        VBox card = new VBox(10, heading, points);
        card.setPadding(new Insets(14));
        card.setMinWidth(260);
        card.setStyle("-fx-background-color:white;-fx-background-radius:15px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:15px;");
        return card;
    }

    private ImageView loadLocalResourceImage(String resourcePath, double w, double h) {
        ImageView iv = new ImageView();
        iv.setFitWidth(w);
        iv.setFitHeight(h);
        if (resourcePath != null && !resourcePath.isBlank()) {
            Image cached = imageCache.get(resourcePath);
            if (cached == null) {
                try (var stream = getClass().getResourceAsStream(resourcePath)) {
                    if (stream != null) {
                        Image loaded = new Image(stream);
                        if (!loaded.isError()) {
                            imageCache.put(resourcePath, loaded);
                            cached = loaded;
                        }
                    }
                } catch (Exception ignored) { }
            }
            if (cached != null) iv.setImage(cached);
        }
        return iv;
    }

    private ImageView loadRemoteImage(String url, double w, double h) {
        ImageView iv = new ImageView();
        iv.setFitWidth(w);
        iv.setFitHeight(h);
        if (url != null && AdoptionListing.isValidHttpsUrl(url)) {
            Image img = imageCache.computeIfAbsent(url, u -> new Image(u, w * 2, h * 2, true, true, true));
            iv.setImage(img);
        }
        return iv;
    }

    private Label statusChip(String status, String text) {
        String bg = "#E2E8F0", fg = "#334155";
        switch (status) {
            case AdoptionListing.STATUS_PENDING_APPROVAL -> { bg = "#FEF3C7"; fg = "#92400E"; }
            case AdoptionListing.STATUS_INFO_REQUESTED -> { bg = "#DBEAFE"; fg = "#1D4ED8"; }
            case AdoptionListing.STATUS_APPROVED, AdoptionListing.STATUS_AVAILABLE -> { bg = "#DCFCE7"; fg = "#166534"; }
            case AdoptionListing.STATUS_ADOPTION_PENDING -> { bg = "#E0E7FF"; fg = "#3730A3"; }
            case AdoptionListing.STATUS_ADOPTED -> { bg = "#CCFBF1"; fg = "#115E59"; }
            case AdoptionListing.STATUS_REJECTED -> { bg = "#FEE2E2"; fg = "#991B1B"; }
            default -> { }
        }
        Label chip = new Label(text);
        chip.setStyle("-fx-background-color:" + bg + ";-fx-text-fill:" + fg + ";-fx-font-weight:bold;"
                + "-fx-font-size:11px;-fx-padding:5px 10px;-fx-background-radius:10px;");
        return chip;
    }

    private <T> TableColumn<T, String> col(String title, double width, java.util.function.Function<T, String> getter) {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setPrefWidth(width);
        c.setCellValueFactory(v -> new SimpleStringProperty(v.getValue() == null ? "" : getter.apply(v.getValue())));
        return c;
    }

    private GridPane formGrid() {
        GridPane gp = new GridPane();
        gp.setHgap(12);
        gp.setVgap(10);
        ColumnConstraints l1 = new ColumnConstraints(); l1.setMinWidth(120);
        ColumnConstraints f1 = new ColumnConstraints(); f1.setHgrow(Priority.ALWAYS);
        ColumnConstraints l2 = new ColumnConstraints(); l2.setMinWidth(120);
        ColumnConstraints f2 = new ColumnConstraints(); f2.setHgrow(Priority.ALWAYS);
        gp.getColumnConstraints().addAll(l1, f1, l2, f2);
        return gp;
    }

    private Label sectionHeading(String s) {
        Label l = new Label(s);
        l.setStyle("-fx-font-size:15px;-fx-font-weight:bold;-fx-text-fill:" + DARK + ";-fx-padding:6 0 2 0;");
        return l;
    }

    private Label lbl(String s) {
        Label l = new Label(s);
        l.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#315F50;");
        return l;
    }

    private TextField styledField(String prompt) {
        TextField tf = new TextField();
        tf.setPromptText(prompt);
        tf.setPrefHeight(36);
        tf.setStyle(inputStyle());
        return tf;
    }

    private TextArea styledArea(String prompt, int rows) {
        TextArea ta = new TextArea();
        ta.setPromptText(prompt);
        ta.setPrefRowCount(rows);
        ta.setWrapText(true);
        ta.setStyle(inputStyle());
        return ta;
    }

    private ComboBox<String> styledCombo(List<String> items) {
        ComboBox<String> cb = new ComboBox<>();
        cb.getItems().addAll(items);
        if (!items.isEmpty()) cb.setValue(items.get(0));
        cb.setPrefHeight(38);
        cb.setMaxWidth(Double.MAX_VALUE);
        cb.setStyle(inputStyle());
        return cb;
    }

    private Text text(String value, double size, boolean bold, String color) {
        Text t = new Text(value);
        t.setFont(Font.font("System", bold ? FontWeight.BOLD : FontWeight.NORMAL, size));
        t.setFill(Color.web(color));
        return t;
    }

    private String inputStyle() {
        return "-fx-font-size:12px;-fx-background-color:white;-fx-border-color:" + BORDER
                + ";-fx-border-radius:8px;-fx-background-radius:8px;-fx-padding:6px 8px;";
    }

    private String primaryButtonStyle() {
        return "-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-background-radius:8px;-fx-cursor:hand;-fx-padding:9px 14px;";
    }

    private String outlineButtonStyle() {
        return "-fx-background-color:white;-fx-text-fill:" + GREEN + ";-fx-font-weight:bold;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:8px;-fx-background-radius:8px;"
                + "-fx-cursor:hand;-fx-padding:8px 12px;";
    }

    private void copyToClipboard(String text, String confirm) {
        ClipboardContent cc = new ClipboardContent();
        cc.putString(text == null ? "" : text);
        Clipboard.getSystemClipboard().setContent(cc);
        showAlert(Alert.AlertType.INFORMATION, "Copied", confirm);
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert a = new Alert(type);
        a.setTitle("JeevMitra Adoption");
        a.setHeaderText(title);
        a.setContentText(message);
        a.showAndWait();
    }

    private static String trimName(String name) {
        return name.length() > 16 ? name.substring(0, 14) + ".." : name;
    }

    private static String formatDate(String iso) {
        if (iso == null || iso.isBlank()) return "—";
        try { return DATE_FMT.format(Instant.parse(iso)); }
        catch (Exception ignored) { return iso.length() >= 10 ? iso.substring(0, 10) : iso; }
    }
}
