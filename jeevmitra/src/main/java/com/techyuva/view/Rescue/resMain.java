package com.techyuva.view.Rescue;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.SessionManager;
import com.techyuva.controller.LocationController;
import com.techyuva.controller.rescuecontroller.DoctorCoordinationController;
import com.techyuva.controller.rescuecontroller.RescueReportController;
import com.techyuva.dao.ClinicDirectoryDao;
import com.techyuva.dao.ClinicDirectoryDao.ClinicInfo;
import com.techyuva.model.UserProfile;
import com.techyuva.model.rescuemodel.DoctorCoordinationRequest;
import com.techyuva.model.rescuemodel.DoctorCoordinationRequest.DoctorDirectoryEntry;
import com.techyuva.model.rescuemodel.RescueReport;
import com.techyuva.view.Login.LoginPage;
import com.techyuva.view.Login.NavigationManager;

import javafx.animation.FadeTransition;
import javafx.animation.ScaleTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.awt.Desktop;
import java.io.File;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.prefs.Preferences;

public class resMain extends Application {

    public static String currentUser;
    public static Stage primaryStage;
    Scene sc;

    public resMain(Scene sc) {
        this.sc = sc;
    }

    private static final String GREEN = "#21865A";
    private static final String DARK = "#064E3B";
    private static final String BG = "#F1F8F5";
    private static final String PREF_NOTIFICATIONS = "jeevmitra.rescue.notifications";
    private static final DateTimeFormatter DISPLAY_DT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a").withZone(ZoneId.systemDefault());

    private BorderPane root;
    private ScrollPane scrollPane;
    private VBox sidebar;

    private final Map<String, Button> navButtons = new LinkedHashMap<>();

    // Shared controllers & DAOs (no duplicates)
    private final RescueReportController rescueReportController = new RescueReportController();
    private final DoctorCoordinationController doctorController = new DoctorCoordinationController();
    private final ClinicDirectoryDao clinicDao = new ClinicDirectoryDao();
    private final LocationController locationController = new LocationController();
    private final FirestoreUserService userService = new FirestoreUserService();

    // Live shared state
    private final ObservableList<RescueReport> liveReports = FXCollections.observableArrayList();
    private final ObservableList<RescueReport> priorityReports = FXCollections.observableArrayList();
    private final ObservableList<DoctorDirectoryEntry> approvedDoctors = FXCollections.observableArrayList();
    private final ObservableList<DoctorCoordinationRequest> doctorRequests = FXCollections.observableArrayList();

    private final Label liveStatusBanner = new Label("Loading rescue reports...");
    private final Label dashTotalLabel = new Label("0");
    private final Label dashPendingLabel = new Label("0");
    private final Label dashActiveLabel = new Label("0");
    private final Label dashRescuedLabel = new Label("0");
    private final Label dashDogCountLabel = new Label("Rescue Dogs (0)");
    private final Label dashCatCountLabel = new Label("Rescue Cats (0)");
    private final Label dashDoctorCountLabel = new Label("Loading approved veterinarians...");
    private String currentPageName = "Dashboard";

    // ================= IMAGES =================

    private ImageView createImageView(String fileName, double width, double height) {
        String path = "/assets/images/" + fileName;
        var resource = getClass().getResource(path);
        if (resource == null) {
            return new ImageView();
        }
        ImageView view = new ImageView(new Image(resource.toExternalForm()));
        view.setFitWidth(width);
        view.setFitHeight(height);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        return view;
    }

    private Background createBackground(String fileName) {
        String path = "/assets/images/" + fileName;
        var resource = getClass().getResource(path);
        if (resource == null) {
            return Background.EMPTY;
        }
        Image image = new Image(resource.toExternalForm());
        BackgroundSize size = new BackgroundSize(100, 100, true, true, false, true);
        return new Background(new BackgroundImage(
                image, BackgroundRepeat.NO_REPEAT, BackgroundRepeat.NO_REPEAT,
                BackgroundPosition.CENTER, size));
    }

    // ================= LIFECYCLE =================

    @Override
    public void start(Stage stage) {
        primaryStage = stage;
        showDashboard();
    }

    public void showDashboard() {
        if (!ensureAuthenticated()) {
            return;
        }

        root = new BorderPane();
        root.setStyle("-fx-background-color:" + BG + ";");

        sidebar = createSidebar();

        scrollPane = new ScrollPane();
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setPannable(false);
        scrollPane.setMinWidth(0);
        scrollPane.setStyle("-fx-background:" + BG + ";-fx-background-color:" + BG + ";-fx-border-color:transparent;");

        root.setLeft(sidebar);
        root.setCenter(scrollPane);

        showPage("Dashboard");

        Scene dashboardScene = com.techyuva.view.Login.NavigationManager.createSizedScene(root);
        primaryStage.setTitle("JeevMitra - Rescue Team Dashboard");
        primaryStage.setScene(dashboardScene);
        com.techyuva.view.Login.NavigationManager.fitStageToScreen(primaryStage);
        primaryStage.setOnCloseRequest(e -> stopAutoRefresh());
        primaryStage.show();

        refreshLiveReports();
        loadDoctorsQuietly();
        rescueReportController.startAutoRefresh(30, this::refreshLiveReports);
    }

    public void stopAutoRefresh() {
        rescueReportController.stopAutoRefresh();
    }

    private boolean ensureAuthenticated() {
        if (SessionManager.getInstance().isAuthenticated()) {
            return true;
        }
        clearInMemoryRescueState();
        rescueReportController.logoutToLogin(primaryStage);
        return false;
    }

    private void clearInMemoryRescueState() {
        liveReports.clear();
        priorityReports.clear();
        approvedDoctors.clear();
        doctorRequests.clear();
        currentUser = null;
        dashTotalLabel.setText("0");
        dashPendingLabel.setText("0");
        dashActiveLabel.setText("0");
        dashRescuedLabel.setText("0");
        dashDogCountLabel.setText("Rescue Dogs (0)");
        dashCatCountLabel.setText("Rescue Cats (0)");
    }

    private void refreshLiveReports() {
        if (!SessionManager.getInstance().isAuthenticated()) {
            Platform.runLater(() -> liveStatusBanner.setText("Please sign in to load live rescue reports."));
            return;
        }
        rescueReportController.loadAllReports()
                .whenComplete((list, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        liveStatusBanner.setText("Sync error: " + FirebaseAuthService.extractUserMessage(error));
                        return;
                    }
                    liveReports.setAll(list);
                    priorityReports.setAll(list.stream()
                            .sorted(Comparator
                                    .comparingInt(resMain::statusRank)
                                    .thenComparingInt(resMain::priorityRank)
                                    .thenComparing(r -> r.getCreatedAt() == null ? "" : r.getCreatedAt(),
                                            Comparator.reverseOrder()))
                            .toList());
                    updateLiveDashboardStats(list);
                    liveStatusBanner.setText("Live synced • " + list.size()
                            + " rescue report(s) — auto-syncing every 7s.");
                }));
    }

    private void loadDoctorsQuietly() {
        if (!SessionManager.getInstance().isAuthenticated()) return;
        doctorController.loadApprovedDoctors().whenComplete((list, err) -> Platform.runLater(() -> {
            if (err != null) {
                dashDoctorCountLabel.setText("Approved veterinarians: publish updated firestore.rules to enable directory.");
                return;
            }
            approvedDoctors.setAll(list);
            dashDoctorCountLabel.setText("Approved veterinarians available: " + list.size());
        }));
    }

    private void updateLiveDashboardStats(List<RescueReport> list) {
        long pending = list.stream().filter(r -> RescueReport.STATUS_PENDING.equals(r.getStatus())).count();
        long active = list.stream().filter(r -> RescueReport.STATUS_ACCEPTED.equals(r.getStatus())
                || RescueReport.STATUS_IN_PROGRESS.equals(r.getStatus())).count();
        long rescued = list.stream().filter(r -> RescueReport.STATUS_RESCUED.equals(r.getStatus())).count();
        long dogs = list.stream().filter(r -> matchesAnimalCategory(r, "dog")).count();
        long cats = list.stream().filter(r -> matchesAnimalCategory(r, "cat")).count();

        dashTotalLabel.setText(String.valueOf(list.size()));
        dashPendingLabel.setText(String.valueOf(pending));
        dashActiveLabel.setText(String.valueOf(active));
        dashRescuedLabel.setText(String.valueOf(rescued));
        dashDogCountLabel.setText("Rescue Dogs (" + dogs + ")");
        dashCatCountLabel.setText("Rescue Cats (" + cats + ")");
    }

    private void logout() {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Logout");
        confirm.setHeaderText("Logout from Rescue Team Dashboard?");
        confirm.setContentText("Your session will be cleared and you will return to the login selection screen.");
        confirm.showAndWait().ifPresent(res -> {
            if (res == ButtonType.OK) {
                clearInMemoryRescueState();
                rescueReportController.logoutToLogin(primaryStage);
            }
        });
    }

    // ================= SIDEBAR =================

    private VBox createSidebar() {
        VBox side = new VBox(6);
        side.setPadding(new Insets(12, 10, 10, 10));
        side.setPrefWidth(240);
        side.setMinWidth(240);
        side.setMaxWidth(240);
        side.setFillWidth(true);
        side.setStyle("-fx-background-color:#093b2b;-fx-border-color:#092614;");

        // Centered full-width top branding section: JeevMitra -> Tagline -> 68x68 Avatar -> Admin badge
        VBox sidebarHeader = new VBox();
        sidebarHeader.setAlignment(Pos.CENTER);
        sidebarHeader.setMaxWidth(Double.MAX_VALUE);
        sidebarHeader.setSpacing(8);
        sidebarHeader.setPadding(new Insets(6, 0, 2, 0));

        Label appName = new Label("JeevMitra");
        appName.setMaxWidth(Double.MAX_VALUE);
        appName.setAlignment(Pos.CENTER);
        appName.setStyle("-fx-font-size:22px;-fx-font-weight:bold;-fx-text-fill:#FFFFFF;");

        Label tagline = new Label("Care • Rescue • Protect");
        tagline.setMaxWidth(Double.MAX_VALUE);
        tagline.setAlignment(Pos.CENTER);
        tagline.setStyle("-fx-text-fill:#D8F3E8;-fx-font-size:11px;");

        StackPane avatarPane = buildRescueSidebarAvatar();

        Label rescueBadge = new Label("Rescue");
        rescueBadge.setAlignment(Pos.CENTER);
        rescueBadge.setCursor(Cursor.HAND);
        rescueBadge.setTooltip(new Tooltip("Open Settings / Profile"));
        rescueBadge.setStyle("-fx-background-color:#0F4C5C;-fx-text-fill:#FFFFFF;"
                + "-fx-border-color:rgba(216,243,232,0.45);-fx-border-width:1;"
                + "-fx-font-size:11.5px;-fx-font-weight:bold;-fx-padding:4 16;"
                + "-fx-background-radius:999;-fx-border-radius:999;");
        attachRescueHoverScale(rescueBadge, 1.05);
        rescueBadge.setOnMouseClicked(e -> showPage("Settings"));

        sidebarHeader.getChildren().addAll(appName, tagline, avatarPane, rescueBadge);
        VBox.setVgrow(sidebarHeader, Priority.NEVER);

        // ~24px total vertical spacing between Rescue badge and first navigation item (18px spacer + 6px VBox spacing)
        Region menuTopSpacer = new Region();
        menuTopSpacer.setPrefHeight(18);
        menuTopSpacer.setMinHeight(18);
        menuTopSpacer.setMaxHeight(18);

        String[] pages = {
                "Dashboard", "Rescue Reports", "Case Assignment", "Status Tracking",
                "Doctor Coordination", "Nearby Clinics", "AI First-Aid", "Settings"
        };
        String[] icons = { "▦", "▤", "♟", "⌖", "✚", "●", "✳", "⚙" };

        VBox menuList = new VBox(3);
        for (int i = 0; i < pages.length; i++) {
            String pageName = pages[i];
            Button button = new Button(icons[i] + "   " + pageName);
            button.setMaxWidth(Double.MAX_VALUE);
            button.setPrefHeight(36);
            button.setAlignment(Pos.CENTER_LEFT);
            styleNav(button, false);
            button.setOnAction(e -> showPage(pageName));
            navButtons.put(pageName, button);
            menuList.getChildren().add(button);
        }

        ScrollPane menuScroll = new ScrollPane(menuList);
        menuScroll.setFitToWidth(true);
        menuScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        menuScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        menuScroll.setStyle("-fx-background:transparent;-fx-background-color:transparent;-fx-border-color:transparent;-fx-padding:0;");
        com.techyuva.view.User.Sidebar.makeVerticalScrollBarSlim(menuScroll);
        VBox.setVgrow(menuScroll, Priority.ALWAYS);

        // Logout pinned outside ScrollPane (always visible)
        Button logoutBtn = new Button("⎋   Logout");
        logoutBtn.setMaxWidth(Double.MAX_VALUE);
        logoutBtn.setPrefHeight(38);
        logoutBtn.setAlignment(Pos.CENTER_LEFT);
        logoutBtn.setStyle("-fx-background-color:#B93838;-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:9px;-fx-padding:8px 10px;-fx-cursor:hand;");
        logoutBtn.setOnAction(e -> logout());

        Label footer = new Label("🐕 Together for a kinder world");
        footer.setWrapText(true);
        footer.setTextFill(Color.WHITE);
        footer.setStyle("-fx-font-size:11px;");
        footer.setPadding(new Insets(2, 5, 0, 5));

        side.getChildren().addAll(sidebarHeader, menuTopSpacer, menuScroll, logoutBtn, footer);
        return side;
    }

    private static final Path RESCUE_AVATAR_DIR =
            Path.of(System.getProperty("user.home"), ".jeevmitra");

    /** Builds the clickable circular 68x68 sidebar avatar with local persistence and teal fallback. */
    private StackPane buildRescueSidebarAvatar() {
        StackPane container = new StackPane();
        container.setPrefSize(68, 68);
        container.setMinSize(68, 68);
        container.setMaxSize(68, 68);
        container.setAlignment(Pos.CENTER);
        container.setCursor(Cursor.HAND);
        Tooltip.install(container, new Tooltip("Click to change Rescue Team profile photo"));

        Circle borderRing = new Circle(34);
        borderRing.setFill(Color.TRANSPARENT);
        borderRing.setStroke(Color.WHITE);
        borderRing.setStrokeWidth(2);

        ImageView avatarView = new ImageView();
        avatarView.setFitWidth(68);
        avatarView.setFitHeight(68);
        avatarView.setPreserveRatio(false);
        avatarView.setSmooth(true);
        avatarView.setClip(new Circle(34, 34, 34));

        // 1. Load previously saved local avatar if present
        Image initial = loadSavedRescueAvatar();
        if (initial == null) {
            // 2. Fall back to existing default resource image
            try {
                var res = getClass().getResource("/assets/imagaes/Admin.jpeg");
                if (res != null) {
                    Image candidate = new Image(res.toExternalForm());
                    if (!candidate.isError()) initial = candidate;
                }
            } catch (Exception ignored) { }
        }

        if (initial != null) {
            applyCenterCroppedAvatar(avatarView, initial);
            container.getChildren().addAll(avatarView, borderRing);
        } else {
            // 3. Mandatory visible teal fallback avatar with initials
            Circle bg = new Circle(34, Color.web("#0D9488"));
            bg.setStroke(Color.WHITE);
            bg.setStrokeWidth(2);
            Label initials = new Label("JM");
            initials.setStyle("-fx-text-fill:#FFFFFF;-fx-font-size:22px;-fx-font-weight:bold;");
            container.getChildren().addAll(bg, initials);
        }

        // Smooth hover scale + subtle border glow
        attachRescueHoverScale(container, 1.05);
        container.addEventHandler(MouseEvent.MOUSE_ENTERED,
                e -> borderRing.setStroke(Color.web("#5EEAD4")));
        container.addEventHandler(MouseEvent.MOUSE_EXITED,
                e -> borderRing.setStroke(Color.WHITE));

        container.setOnMouseClicked(e -> chooseAndSaveRescueAvatar(container, avatarView, borderRing));
        return container;
    }

    private void chooseAndSaveRescueAvatar(StackPane container, ImageView avatarView, Circle borderRing) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Choose Rescue Team Profile Photo");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Image Files (*.png, *.jpg, *.jpeg)", "*.png", "*.jpg", "*.jpeg"));
        File selected = chooser.showOpenDialog(primaryStage);
        if (selected == null) {
            return; // User cancelled; keep current avatar unchanged
        }

        Image loaded;
        try {
            loaded = new Image(selected.toURI().toString());
            if (loaded.isError() || loaded.getWidth() <= 0 || loaded.getHeight() <= 0) {
                throw new IllegalArgumentException("Unsupported or corrupted image file.");
            }
        } catch (Exception ex) {
            Alert errAlert = new Alert(Alert.AlertType.ERROR);
            errAlert.setTitle("Invalid Image");
            errAlert.setHeaderText("Could not load selected photo");
            errAlert.setContentText("Please choose a valid PNG, JPG, or JPEG image file. Your current photo was kept unchanged.");
            errAlert.showAndWait();
            return;
        }

        applyCenterCroppedAvatar(avatarView, loaded);
        container.getChildren().setAll(avatarView, borderRing);
        persistRescueAvatar(selected);
    }

    private void applyCenterCroppedAvatar(ImageView iv, Image img) {
        double iw = img.getWidth();
        double ih = img.getHeight();
        if (iw > 0 && ih > 0) {
            double side = Math.min(iw, ih);
            double x = (iw - side) / 2.0;
            double y = (ih - side) / 2.0;
            iv.setViewport(new Rectangle2D(x, y, side, side));
        } else {
            iv.setViewport(null);
        }
        iv.setImage(img);
    }

    private Image loadSavedRescueAvatar() {
        for (String ext : new String[]{"png", "jpg", "jpeg"}) {
            Path p = RESCUE_AVATAR_DIR.resolve("rescue-profile." + ext);
            if (Files.isRegularFile(p)) {
                try {
                    Image img = new Image(p.toUri().toString());
                    if (!img.isError() && img.getWidth() > 0 && img.getHeight() > 0) {
                        return img;
                    }
                } catch (Exception ignored) { }
            }
        }
        return null;
    }

    private void persistRescueAvatar(File source) {
        String name = source.getName().toLowerCase(Locale.ROOT);
        String ext = name.endsWith(".jpg") ? "jpg" : (name.endsWith(".jpeg") ? "jpeg" : "png");
        try {
            Files.createDirectories(RESCUE_AVATAR_DIR);
            for (String oldExt : new String[]{"png", "jpg", "jpeg"}) {
                Files.deleteIfExists(RESCUE_AVATAR_DIR.resolve("rescue-profile." + oldExt));
            }
            Path dest = RESCUE_AVATAR_DIR.resolve("rescue-profile." + ext);
            Files.copy(source.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ex) {
            System.err.println("[RescueSidebar] Could not persist profile avatar: " + ex.getMessage());
        }
    }

    private void styleNav(Button button, boolean active) {
        button.setStyle("-fx-background-color:" + (active ? GREEN : "transparent") + ";"
                + "-fx-text-fill:white;-fx-font-size:13px;-fx-font-weight:bold;"
                + "-fx-background-radius:9px;-fx-padding:8px 10px;-fx-cursor:hand;");
    }

    // ================= PAGE NAVIGATION =================

    private void showPage(String pageName) {
        if (!ensureAuthenticated()) {
            return;
        }
        currentPageName = pageName;
        for (Map.Entry<String, Button> entry : navButtons.entrySet()) {
            styleNav(entry.getValue(), entry.getKey().equals(pageName));
        }

        // Slightly narrower sidebar strictly on Status Tracking for extra table width
        double sideW = "Status Tracking".equals(pageName) ? 205 : 240;
        if (sidebar != null) {
            sidebar.setPrefWidth(sideW);
            sidebar.setMinWidth(sideW);
            sidebar.setMaxWidth(sideW);
        }

        VBox page = switch (pageName) {
            case "Rescue Reports" -> rescueReportsPage();
            case "Case Assignment" -> caseAssignmentPage();
            case "Status Tracking" -> statusTrackingPage();
            case "Doctor Coordination" -> doctorPage();
            case "AI First-Aid" -> firstAidPage();
            case "Nearby Clinics" -> clinicsPage();
            case "Settings" -> settingsPage();
            default -> dashboardPage();
        };

        scrollPane.setContent(page);
        scrollPane.setVvalue(0);
    }

    // ================= 1. DASHBOARD =================

    private VBox dashboardPage() {
        VBox page = new VBox(18);
        page.setPadding(new Insets(24, 26, 28, 26));
        page.setFillWidth(true);
        page.setStyle("-fx-background-color:#F3FAF5;");

        // 1. Clean Header Card (paw icon & visible live-sync bar removed; auto-sync preserved!)
        Label heading = new Label("Rescue Team Dashboard");
        heading.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        heading.setWrapText(true);
        Label sub = new Label("Helping animals in need, one rescue at a time.");
        sub.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");
        sub.setWrapText(true);
        VBox titleBlock = new VBox(5, heading, sub);
        titleBlock.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titleBlock, Priority.ALWAYS);

        Button refreshBtn = new Button("↻  Refresh Live Data");
        refreshBtn.setPrefHeight(40);
        refreshBtn.setMinWidth(164);
        String refNormal = "-fx-background-color:#16815F;-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 18;-fx-cursor:hand;";
        String refHover = "-fx-background-color:#10543F;-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 18;-fx-cursor:hand;";
        refreshBtn.setStyle(refNormal);
        refreshBtn.setEffect(new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.20)));
        refreshBtn.setOnMouseEntered(e -> refreshBtn.setStyle(refHover));
        refreshBtn.setOnMouseExited(e -> refreshBtn.setStyle(refNormal));
        attachRescueHoverScale(refreshBtn, 1.035);
        refreshBtn.setOnAction(e -> {
            liveStatusBanner.setText("Refreshing live rescue reports...");
            refreshLiveReports();
            loadDoctorsQuietly();
        });

        HBox headerCard = new HBox(18, titleBlock, refreshBtn);
        headerCard.setAlignment(Pos.CENTER_LEFT);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        headerCard.setMaxWidth(Double.MAX_VALUE);
        headerCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        headerCard.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08)));

        // 2. Modern Equal-Width Stat Cards (with top accent bars & hover lift)
        GridPane stats = new GridPane();
        stats.setHgap(14);
        stats.setVgap(12);
        stats.setMaxWidth(Double.MAX_VALUE);
        String[][] statDefs = {
                { "Total Reports", "#0284C7" },
                { "Pending Cases", "#D97706" },
                { "Accepted / In Progress", "#4F46E5" },
                { "Rescued", "#16815F" }
        };
        Label[] statLabels = { dashTotalLabel, dashPendingLabel, dashActiveLabel, dashRescuedLabel };

        for (int i = 0; i < statDefs.length; i++) {
            VBox stat = buildRescueStatCard(statDefs[i][0], statLabels[i], statDefs[i][1],
                    () -> showPage("Rescue Reports"));
            stats.add(stat, i, 0);
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(25);
            cc.setHgrow(Priority.ALWAYS);
            cc.setFillWidth(true);
            stats.getColumnConstraints().add(cc);
        }

        // 3. Animals Needing Our Care Section
        VBox animalPhotos = rescueModernCard("Animals Needing Our Care");
        Label careSub = new Label("Select a category to view live Firestore rescue reports matching dogs or cats.");
        careSub.setWrapText(true);
        careSub.setStyle("-fx-font-size:12.5px;-fx-text-fill:#718078;");
        VBox dogBox = clickableAnimalCard("dog.png", dashDogCountLabel, "#16815F",
                () -> showAnimalCategoryDialog("dog", "Rescue Dogs"));
        VBox catBox = clickableAnimalCard("cat.png", dashCatCountLabel, "#0F4C5C",
                () -> showAnimalCategoryDialog("cat", "Rescue Cats"));
        HBox animalRow = new HBox(16, dogBox, catBox);
        animalRow.setAlignment(Pos.CENTER_LEFT);
        animalPhotos.getChildren().addAll(careSub, animalRow);

        // 4. Priority Rescue Cases Table (rich #0F4C5C header + badges + modern actions)
        VBox cases = rescueModernCard("Priority Rescue Cases");
        cases.setMinWidth(0);
        cases.setMaxWidth(Double.MAX_VALUE);
        TableView<RescueReport> priorityTable = buildPriorityTable();
        priorityTable.setPrefHeight(310);
        priorityTable.setMinHeight(250);
        priorityTable.setMinWidth(0);
        priorityTable.setMaxWidth(Double.MAX_VALUE);
        VBox.setVgrow(priorityTable, Priority.ALWAYS);
        cases.getChildren().add(priorityTable);

        // 5. Right-Side Rescue Status Tracking Card
        VBox tracking = rescueModernCard("Rescue Status Tracking");
        tracking.setPrefWidth(265);
        tracking.setMinWidth(240);
        VBox trackingRows = new VBox(10,
                trackingStatusRow("#D97706", "PENDING", "Awaiting acceptance"),
                trackingStatusRow("#2563EB", "ACCEPTED", "Assigned to team"),
                trackingStatusRow("#0F766E", "IN_PROGRESS", "Rescue underway"),
                trackingStatusRow("#16815F", "RESCUED", "Completed safely"));
        Region trackSpacer = new Region();
        VBox.setVgrow(trackSpacer, Priority.ALWAYS);
        Button viewTrackingBtn = modernRescueBtn("View All Tracking", "#16815F", "#10543F");
        viewTrackingBtn.setOnAction(e -> showPage("Status Tracking"));
        tracking.getChildren().addAll(trackingRows, trackSpacer, viewTrackingBtn);

        HBox middle = new HBox(16, cases, tracking);
        HBox.setHgrow(cases, Priority.ALWAYS);

        // 6. Bottom Information Cards (equal height & aligned full-width buttons)
        VBox aid = rescueModernCard("First-Aid Guidance");
        Label aidDesc1 = rescueBodyText("Keep the animal calm and avoid unsafe handling during rescue.");
        Label aidDesc2 = rescueBodyText("Use injury-specific safety steps while arranging transport.");
        Label aidNote = new Label("Note: General reference only — not an AI diagnostic model.");
        aidNote.setWrapText(true);
        aidNote.setStyle("-fx-font-size:11.5px;-fx-text-fill:#718078;-fx-font-style:italic;");
        Region aidSpacer = new Region();
        VBox.setVgrow(aidSpacer, Priority.ALWAYS);
        Button aidBtn = modernRescueBtn("Open First-Aid Guide", "#0F4C5C", "#0B3A46");
        aidBtn.setOnAction(e -> showPage("AI First-Aid"));
        aid.getChildren().addAll(aidDesc1, aidDesc2, aidNote, aidSpacer, aidBtn);

        VBox doctors = rescueModernCard("Doctor Coordination");
        dashDoctorCountLabel.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;"
                + "-fx-background-color:#E5F4E9;-fx-padding:5 10;-fx-background-radius:8;");
        dashDoctorCountLabel.setWrapText(true);
        Label docDesc = rescueBodyText("Submit real medical assistance requests linked to rescue case IDs.");
        Region docSpacer = new Region();
        VBox.setVgrow(docSpacer, Priority.ALWAYS);
        Button doctorBtn = modernRescueBtn("Coordinate with Doctor", "#16815F", "#10543F");
        doctorBtn.setOnAction(e -> showPage("Doctor Coordination"));
        doctors.getChildren().addAll(dashDoctorCountLabel, docDesc, docSpacer, doctorBtn);

        VBox clinics = rescueModernCard("Nearby Veterinary Clinics");
        Label clinicDesc1 = rescueBodyText("Powered by live OpenStreetMap veterinary directory (no sample data).");
        Label clinicDesc2 = rescueBodyText("Search any city/area or use your device location for directions.");
        Region clinicSpacer = new Region();
        VBox.setVgrow(clinicSpacer, Priority.ALWAYS);
        Button clinicsBtn = modernRescueBtn("Search Real Clinics", "#0F4C5C", "#0B3A46");
        clinicsBtn.setOnAction(e -> showPage("Nearby Clinics"));
        clinics.getChildren().addAll(clinicDesc1, clinicDesc2, clinicSpacer, clinicsBtn);

        GridPane bottom = new GridPane();
        bottom.setHgap(16);
        bottom.setVgap(14);
        bottom.setMaxWidth(Double.MAX_VALUE);
        bottom.add(aid, 0, 0);
        bottom.add(doctors, 1, 0);
        bottom.add(clinics, 2, 0);
        for (int i = 0; i < 3; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(33.3333);
            cc.setHgrow(Priority.ALWAYS);
            cc.setFillWidth(true);
            bottom.getColumnConstraints().add(cc);
        }
        GridPane.setHgrow(aid, Priority.ALWAYS);
        GridPane.setHgrow(doctors, Priority.ALWAYS);
        GridPane.setHgrow(clinics, Priority.ALWAYS);

        page.getChildren().addAll(headerCard, stats, animalPhotos, middle, bottom);
        return page;
    }

    private VBox buildRescueStatCard(String titleText, Label numberLabel, String accentHex, Runnable onClick) {
        Region accent = new Region();
        accent.setPrefHeight(4);
        accent.setMinHeight(4);
        accent.setMaxHeight(4);
        accent.setMaxWidth(Double.MAX_VALUE);
        accent.setStyle("-fx-background-color:" + accentHex + ";-fx-background-radius:16 16 0 0;");

        Label title = new Label(titleText);
        title.setWrapText(true);
        title.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#718078;");
        numberLabel.setStyle("-fx-font-size:29px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        VBox body = new VBox(6, title, numberLabel);
        body.setPadding(new Insets(14, 16, 16, 16));
        body.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(accent, body);
        card.setMinWidth(0);
        card.setPrefHeight(106);
        card.setMinHeight(106);
        card.setMaxWidth(Double.MAX_VALUE);
        card.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:15;-fx-background-radius:15;-fx-cursor:hand;");
        DropShadow normalShadow = new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.07));
        DropShadow hoverShadow = new DropShadow(18, 0, 6, Color.rgb(16, 84, 63, 0.14));
        card.setEffect(normalShadow);
        card.setOnMouseEntered(e -> { card.setEffect(hoverShadow); });
        card.setOnMouseExited(e -> { card.setEffect(normalShadow); });
        attachRescueHoverScale(card, 1.022);
        card.setOnMouseClicked(e -> { if (onClick != null) onClick.run(); });
        GridPane.setHgrow(card, Priority.ALWAYS);
        GridPane.setFillWidth(card, true);
        return card;
    }

    private VBox rescueModernCard(String title) {
        VBox box = new VBox(12);
        box.setPadding(new Insets(18, 20, 18, 20));
        box.setMaxWidth(Double.MAX_VALUE);
        box.setStyle("-fx-background-color:#FFFFFF;-fx-background-radius:16px;"
                + "-fx-border-color:#D4E9DC;-fx-border-width:1.2;-fx-border-radius:16px;");
        box.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));
        Label heading = new Label(title);
        heading.setStyle("-fx-font-size:17.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        heading.setWrapText(true);
        box.getChildren().add(heading);
        return box;
    }

    private Label rescueBodyText(String text) {
        Label l = new Label(text);
        l.setWrapText(true);
        l.setStyle("-fx-font-size:12.5px;-fx-text-fill:#26352E;");
        return l;
    }

    private HBox trackingStatusRow(String dotHex, String status, String desc) {
        Circle dot = new Circle(5, Color.web(dotHex));
        Label statusLbl = new Label(status);
        statusLbl.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#26352E;");
        Label descLbl = new Label(desc);
        descLbl.setWrapText(true);
        descLbl.setStyle("-fx-font-size:11.5px;-fx-text-fill:#718078;");
        VBox textCol = new VBox(1, statusLbl, descLbl);
        HBox row = new HBox(10, dot, textCol);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(8, 11, 8, 11));
        row.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#E0EFE5;"
                + "-fx-border-radius:10;-fx-background-radius:10;");
        return row;
    }

    private Button modernRescueBtn(String text, String normalHex, String hoverHex) {
        Button b = new Button(text);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setPrefHeight(38);
        String normal = "-fx-background-color:" + normalHex + ";-fx-text-fill:white;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 14;-fx-cursor:hand;";
        String hover = "-fx-background-color:" + hoverHex + ";-fx-text-fill:white;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 14;-fx-cursor:hand;";
        b.setStyle(normal);
        b.setOnMouseEntered(e -> b.setStyle(hover));
        b.setOnMouseExited(e -> b.setStyle(normal));
        attachRescueHoverScale(b, 1.025);
        return b;
    }

    private VBox clickableAnimalCard(String imgFile, Label caption, String accentHex, Runnable onClick) {
        ImageView iv = createImageView(imgFile, 88, 74);
        caption.setStyle("-fx-background-color:" + accentHex + ";-fx-text-fill:#FFFFFF;"
                + "-fx-font-size:12.5px;-fx-font-weight:bold;-fx-padding:6 16;-fx-background-radius:999;");
        VBox box = new VBox(10, iv, caption);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(14, 22, 14, 22));
        String normal = "-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:14px;-fx-background-radius:14px;-fx-cursor:hand;";
        String hover = "-fx-background-color:#E5F4E9;-fx-border-color:" + accentHex + ";-fx-border-width:1.4;"
                + "-fx-border-radius:14px;-fx-background-radius:14px;-fx-cursor:hand;";
        DropShadow normalShadow = new DropShadow(8, 0, 2, Color.rgb(16, 84, 63, 0.06));
        DropShadow hoverShadow = new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.14));
        box.setStyle(normal);
        box.setEffect(normalShadow);
        box.setOnMouseEntered(e -> { box.setStyle(hover); box.setEffect(hoverShadow); });
        box.setOnMouseExited(e -> { box.setStyle(normal); box.setEffect(normalShadow); });
        attachRescueHoverScale(box, 1.025);
        box.setOnMouseClicked(e -> onClick.run());
        return box;
    }

    private void attachRescueHoverScale(Node node, double scale) {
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

    private TableView<RescueReport> buildPriorityTable() {
        String myUid = SessionManager.getInstance().getCurrentUser();
        TableView<RescueReport> tv = new TableView<>(priorityReports);
        // Use UNCONSTRAINED resize policy so TableView displays its native horizontal
        // scrollbar whenever total column width exceeds the card, preserving vertical scrolling
        // without nested ScrollPane conflicts.
        tv.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        tv.setFixedCellSize(50);
        tv.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:12;-fx-background-radius:12;-fx-table-cell-border-color:#EAF3EC;"
                + "-fx-font-size:12.5px;");
        Label placeholder = new Label("No rescue cases in Firestore yet.");
        placeholder.setStyle("-fx-text-fill:#718078;-fx-font-size:13px;");
        tv.setPlaceholder(placeholder);

        tv.setRowFactory(table -> {
            TableRow<RescueReport> row = new TableRow<>() {
                @Override
                protected void updateItem(RescueReport item, boolean empty) {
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

        TableColumn<RescueReport, String> idCol = new TableColumn<>("Case ID");
        idCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getReportId())));
        idCol.setPrefWidth(108);
        idCol.setMinWidth(100);

        TableColumn<RescueReport, String> animalCol = new TableColumn<>("Animal / Injury");
        animalCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getInjuryType())));
        animalCol.setPrefWidth(138);
        animalCol.setMinWidth(120);

        TableColumn<RescueReport, String> locCol = new TableColumn<>("Location");
        locCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getLocation())));
        locCol.setPrefWidth(155);
        locCol.setMinWidth(130);
        locCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String loc, boolean empty) {
                super.updateItem(loc, empty);
                if (empty || loc == null || loc.isBlank()) {
                    setGraphic(null);
                    setText(null);
                } else {
                    Label lbl = new Label(loc);
                    lbl.setWrapText(false);
                    lbl.setMaxWidth(Double.MAX_VALUE);
                    lbl.setTooltip(new Tooltip(loc));
                    lbl.setStyle("-fx-background-color:#F1F6F3;-fx-text-fill:#26352E;"
                            + "-fx-font-size:11.5px;-fx-padding:4 8;-fx-background-radius:7;");
                    setText(null);
                    setGraphic(lbl);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<RescueReport, String> prioCol = new TableColumn<>("Priority");
        prioCol.setCellValueFactory(d -> new SimpleStringProperty(computePriority(d.getValue())));
        prioCol.setPrefWidth(92);
        prioCol.setMinWidth(84);
        prioCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || item.isBlank()) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Label pill = new Label(item);
                    String style = switch (item) {
                        case "Critical" -> "-fx-background-color:#DC2626;-fx-text-fill:#FFFFFF;";
                        case "High" -> "-fx-background-color:#EA580C;-fx-text-fill:#FFFFFF;";
                        case "Medium" -> "-fx-background-color:#FEF3C7;-fx-text-fill:#92400E;";
                        default -> "-fx-background-color:#DCFCE7;-fx-text-fill:#166534;";
                    };
                    pill.setStyle(style + "-fx-font-size:10.5px;-fx-font-weight:bold;"
                            + "-fx-padding:4 11;-fx-background-radius:999;");
                    setText(null);
                    setGraphic(pill);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<RescueReport, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getStatus())));
        statusCol.setPrefWidth(116);
        statusCol.setMinWidth(104);
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null || status.isBlank()) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String up = status.trim().toUpperCase(Locale.ROOT);
                    Label pill = new Label(status);
                    String style = switch (up) {
                        case "RESCUED" -> "-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;";
                        case "ACCEPTED", "IN_PROGRESS" -> "-fx-background-color:#2563EB;-fx-text-fill:#FFFFFF;";
                        case "PENDING" -> "-fx-background-color:#FEF3C7;-fx-text-fill:#92400E;";
                        case "REJECTED" -> "-fx-background-color:#DC2626;-fx-text-fill:#FFFFFF;";
                        default -> "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;";
                    };
                    pill.setStyle(style + "-fx-font-size:10.5px;-fx-font-weight:bold;"
                            + "-fx-padding:4 10;-fx-background-radius:999;");
                    setText(null);
                    setGraphic(pill);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<RescueReport, String> teamCol = new TableColumn<>("Assigned Team");
        teamCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().isUnassigned() ? "Unassigned" : shortenUid(d.getValue().getAssignedTo(), myUid)));
        teamCol.setPrefWidth(112);
        teamCol.setMinWidth(100);

        TableColumn<RescueReport, Void> actCol = new TableColumn<>("Actions");
        actCol.setPrefWidth(272);
        actCol.setMinWidth(262);
        actCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = makeMiniBtn("View", "#0F4C5C");
            private final Button acceptBtn = makeMiniBtn("Accept", "#16815F");
            private final Button updateBtn = makeMiniBtn("Update", "#2563EB");
            private final Button rejectBtn = makeMiniBtn("Reject", "#DC2626");
            private final HBox box = new HBox(6, viewBtn, acceptBtn, updateBtn, rejectBtn);

            {
                box.setAlignment(Pos.CENTER_LEFT);
                viewBtn.setOnAction(e -> {
                    RescueReport r = rowItem();
                    if (r != null) showReportDetailsDialog(r);
                });
                acceptBtn.setOnAction(e -> {
                    RescueReport r = rowItem();
                    if (r != null) handleAccept(r);
                });
                updateBtn.setOnAction(e -> {
                    RescueReport r = rowItem();
                    if (r != null) showPage("Status Tracking");
                });
                rejectBtn.setOnAction(e -> {
                    RescueReport r = rowItem();
                    if (r != null) handleRescueStatusChange(r, RescueReport.STATUS_REJECTED);
                });
            }

            private RescueReport rowItem() {
                int i = getIndex();
                return (i >= 0 && i < getTableView().getItems().size()) ? getTableView().getItems().get(i) : null;
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                RescueReport r = empty ? null : rowItem();
                if (r == null) {
                    setGraphic(null);
                    return;
                }
                boolean mine = myUid != null && myUid.equals(r.getAssignedTo());
                boolean pendingUnassigned = r.isPending() && r.isUnassigned();
                acceptBtn.setDisable(!pendingUnassigned);
                updateBtn.setDisable(!(mine && (RescueReport.STATUS_ACCEPTED.equals(r.getStatus())
                        || RescueReport.STATUS_IN_PROGRESS.equals(r.getStatus()))));
                rejectBtn.setDisable(!(pendingUnassigned
                        || (mine && (RescueReport.STATUS_ACCEPTED.equals(r.getStatus())
                        || RescueReport.STATUS_IN_PROGRESS.equals(r.getStatus())))));
                setGraphic(box);
            }
        });

        tv.getColumns().addAll(idCol, animalCol, locCol, prioCol, statusCol, teamCol, actCol);
        installPriorityHeaderStyling(tv, "#0F4C5C");
        return tv;
    }

    /** Applies rich teal header bar & crisp white bold labels strictly to the Priority Rescue Cases table. */
    private void installPriorityHeaderStyling(TableView<?> table, String bgHex) {
        Runnable applyStyles = () -> applyPriorityHeaderStyles(table, bgHex);
        table.skinProperty().addListener((o, ov, nv) -> Platform.runLater(applyStyles));
        table.sceneProperty().addListener((o, ov, nv) -> {
            if (nv != null) Platform.runLater(applyStyles);
        });
        table.widthProperty().addListener((o, ov, nv) -> Platform.runLater(applyStyles));
        Platform.runLater(applyStyles);
    }

    private void applyPriorityHeaderStyles(TableView<?> table, String bgHex) {
        Node headerBg = table.lookup(".column-header-background");
        if (headerBg == null) return;

        headerBg.setStyle("-fx-background-color:" + bgHex + ";-fx-background-insets:0;"
                + "-fx-background-radius:11 11 0 0;-fx-padding:0;");

        for (Node nested : headerBg.lookupAll(".nested-column-header")) {
            nested.setStyle("-fx-background-color:" + bgHex + ";-fx-background-insets:0;"
                    + "-fx-background-radius:11 11 0 0;-fx-padding:0;");
        }

        Node filler = headerBg.lookup(".filler");
        if (filler != null) {
            filler.setStyle("-fx-background-color:" + bgHex + ";-fx-background-insets:0;"
                    + "-fx-background-radius:0 11 0 0;-fx-border-color:transparent;");
        }

        Node menuBtn = headerBg.lookup(".show-hide-columns-button");
        if (menuBtn != null) {
            menuBtn.setStyle("-fx-background-color:" + bgHex + ";-fx-background-insets:0;"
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
            header.setStyle("-fx-background-color:" + bgHex + ";-fx-background-insets:0;"
                    + "-fx-background-radius:" + radius + ";"
                    + divider + "-fx-padding:10 10 10 10;");
            for (Node lbl : header.lookupAll(".label")) {
                lbl.setStyle("-fx-text-fill:#FFFFFF;-fx-font-weight:bold;"
                        + "-fx-font-size:12.5px;-fx-alignment:CENTER_LEFT;");
            }
        }
    }

    private void showAnimalCategoryDialog(String keyword, String title) {
        List<RescueReport> matching = liveReports.stream()
                .filter(r -> matchesAnimalCategory(r, keyword))
                .toList();

        Stage modal = new Stage();
        modal.initModality(Modality.APPLICATION_MODAL);
        if (primaryStage != null) modal.initOwner(primaryStage);
        modal.setTitle(title + " — Live Rescue Reports");

        VBox content = new VBox(12);
        content.setPadding(new Insets(18));
        content.setStyle("-fx-background-color:" + BG + ";");

        Label hdr = label(title + " (" + matching.size() + " matching report(s))");
        hdr.setFont(Font.font("Arial", 18));
        content.getChildren().add(hdr);

        if (matching.isEmpty()) {
            content.getChildren().add(info("No rescue reports currently mention \"" + keyword
                    + "\". Reports submitted by users mentioning \"" + keyword + "\" appear here automatically."));
        } else {
            for (RescueReport r : matching) {
                HBox card = new HBox(12);
                card.setPadding(new Insets(12));
                card.setAlignment(Pos.CENTER_LEFT);
                card.setStyle("-fx-background-color:white;-fx-background-radius:10px;-fx-border-color:#DCEAE5;-fx-border-radius:10px;");

                if (r.getPhotoPath() != null && !r.getPhotoPath().isBlank()) {
                    ImageView iv = new ImageView(new Image(r.getPhotoPath(), 80, 65, true, true, true));
                    iv.setFitWidth(80);
                    iv.setFitHeight(65);
                    iv.setPreserveRatio(true);
                    card.getChildren().add(iv);
                }

                VBox meta = new VBox(4,
                        label(r.getReportId() + " — " + safeStr(r.getInjuryType()) + " [" + computePriority(r) + "]"),
                        info("📍 " + safeStr(r.getLocation()) + "  •  Status: " + safeStr(r.getStatus())),
                        info(safeStr(r.getDescription())));
                HBox.setHgrow(meta, Priority.ALWAYS);

                Button viewBtn = makeMiniBtn("Details", "#2876C7");
                viewBtn.setOnAction(e -> showReportDetailsDialog(r));

                Button acceptBtn = makeMiniBtn("Accept", "#16804A");
                acceptBtn.setDisable(!(r.isPending() && r.isUnassigned()));
                acceptBtn.setOnAction(e -> {
                    modal.close();
                    handleAccept(r);
                });

                VBox btns = new VBox(6, viewBtn, acceptBtn);
                btns.setAlignment(Pos.CENTER);
                card.getChildren().addAll(meta, btns);
                content.getChildren().add(card);
            }
        }

        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        modal.setScene(new Scene(sp, 640, 480));
        modal.showAndWait();
    }

    // ================= 2. RESCUE REPORTS =================

    private VBox rescueReportsPage() {
        VBox page = new VBox(18);
        page.setPadding(new Insets(24, 26, 28, 26));
        page.setFillWidth(true);
        page.setStyle("-fx-background-color:#F3FAF5;");

        // 1. Clean Header Card (NO paw icon)
        Label heading = new Label("Rescue Reports");
        heading.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        heading.setWrapText(true);
        Label sub = new Label("Live injured animal reports from Firebase Firestore. Accept pending cases to start rescue.");
        sub.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");
        sub.setWrapText(true);
        VBox titleBlock = new VBox(5, heading, sub);
        titleBlock.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titleBlock, Priority.ALWAYS);

        HBox headerCard = new HBox(titleBlock);
        headerCard.setAlignment(Pos.CENTER_LEFT);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        headerCard.setMaxWidth(Double.MAX_VALUE);
        headerCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        headerCard.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08)));

        String myUid = SessionManager.getInstance().getCurrentUser();

        // 2. Submitted Animal Rescue Reports Card (modern filter bar + subtle right-aligned live sync)
        Label sectionHeading = new Label("Submitted Animal Rescue Reports");
        sectionHeading.setStyle("-fx-font-size:17.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        liveStatusBanner.setStyle("-fx-font-size:11.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;"
                + "-fx-background-color:#E5F4E9;-fx-border-color:#C5E4D0;-fx-border-radius:999;"
                + "-fx-background-radius:999;-fx-padding:4 11;");
        Region secSpacer = new Region();
        HBox.setHgrow(secSpacer, Priority.ALWAYS);
        HBox sectionHeaderRow = new HBox(12, sectionHeading, secSpacer, liveStatusBanner);
        sectionHeaderRow.setAlignment(Pos.CENTER_LEFT);

        ComboBox<String> filterBox = new ComboBox<>();
        filterBox.getItems().addAll(
                "All Reports", RescueReport.STATUS_PENDING, "My Assigned Cases",
                RescueReport.STATUS_ACCEPTED, RescueReport.STATUS_IN_PROGRESS,
                RescueReport.STATUS_RESCUED, RescueReport.STATUS_REJECTED);
        filterBox.setValue("All Reports");
        filterBox.setPrefHeight(38);
        filterBox.setPrefWidth(190);
        filterBox.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-font-size:12.5px;");

        Button refreshBtn = new Button("↻  Refresh Now");
        refreshBtn.setPrefHeight(38);
        refreshBtn.setMinWidth(134);
        String refNormal = "-fx-background-color:#16815F;-fx-text-fill:white;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 16;-fx-cursor:hand;";
        String refHover = "-fx-background-color:#10543F;-fx-text-fill:white;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 16;-fx-cursor:hand;";
        refreshBtn.setStyle(refNormal);
        refreshBtn.setEffect(new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.20)));
        refreshBtn.setOnMouseEntered(e -> refreshBtn.setStyle(refHover));
        refreshBtn.setOnMouseExited(e -> refreshBtn.setStyle(refNormal));
        attachRescueHoverScale(refreshBtn, 1.035);
        refreshBtn.setOnAction(e -> refreshLiveReports());

        HBox toolbar = new HBox(12, filterBox, refreshBtn);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(10, 12, 10, 12));
        toolbar.setStyle("-fx-background-color:#F8FCFA;-fx-border-color:#E0EFE5;"
                + "-fx-border-radius:12;-fx-background-radius:12;");

        FilteredList<RescueReport> filtered = new FilteredList<>(liveReports, r -> true);
        filterBox.setOnAction(e -> {
            String sel = filterBox.getValue();
            filtered.setPredicate(r -> {
                if (sel == null || "All Reports".equals(sel)) return true;
                if ("My Assigned Cases".equals(sel)) return myUid != null && myUid.equals(r.getAssignedTo());
                return sel.equalsIgnoreCase(r.getStatus());
            });
        });

        TableView<RescueReport> tableView = buildLiveReportsTable(filtered, myUid);
        tableView.setPrefHeight(500);
        tableView.setMinHeight(320);

        VBox listCard = new VBox(14, sectionHeaderRow, toolbar, tableView);
        listCard.setPadding(new Insets(18, 20, 18, 20));
        listCard.setMinWidth(0);
        listCard.setMaxWidth(Double.MAX_VALUE);
        listCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        listCard.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));
        VBox.setVgrow(tableView, Priority.ALWAYS);

        page.getChildren().addAll(headerCard, listCard);
        refreshLiveReports();
        return page;
    }

    private TableView<RescueReport> buildLiveReportsTable(ObservableList<RescueReport> items, String myUid) {
        TableView<RescueReport> tableView = new TableView<>(items);
        tableView.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        tableView.setFixedCellSize(70);
        tableView.setMinWidth(0);
        tableView.setMaxWidth(Double.MAX_VALUE);
        tableView.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:12;-fx-background-radius:12;-fx-table-cell-border-color:#EAF3EC;"
                + "-fx-font-size:12.5px;");
        Label placeholder = new Label("No rescue reports available.");
        placeholder.setStyle("-fx-text-fill:#718078;-fx-font-size:13px;");
        tableView.setPlaceholder(placeholder);

        tableView.setRowFactory(tv -> {
            TableRow<RescueReport> row = new TableRow<>() {
                @Override
                protected void updateItem(RescueReport item, boolean empty) {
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

        TableColumn<RescueReport, String> idCol = new TableColumn<>("Report ID");
        idCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getReportId())));
        idCol.setPrefWidth(96);
        idCol.setMinWidth(88);

        TableColumn<RescueReport, String> photoCol = new TableColumn<>("Photo");
        photoCol.setPrefWidth(82);
        photoCol.setMinWidth(78);
        photoCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getPhotoPath())));
        photoCol.setCellFactory(col -> new TableCell<>() {
            private final ImageView iv = new ImageView();
            private final StackPane frame = new StackPane(iv);
            {
                iv.setFitWidth(62);
                iv.setFitHeight(46);
                iv.setPreserveRatio(true);
                iv.setSmooth(true);
                Rectangle clip = new Rectangle(62, 46);
                clip.setArcWidth(10);
                clip.setArcHeight(10);
                iv.setClip(clip);
                frame.setPrefSize(66, 50);
                frame.setMinSize(66, 50);
                frame.setMaxSize(66, 50);
                frame.setAlignment(Pos.CENTER);
                frame.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;"
                        + "-fx-border-radius:10;-fx-background-radius:10;");
            }
            @Override
            protected void updateItem(String url, boolean empty) {
                super.updateItem(url, empty);
                if (empty || url == null || url.isBlank()) {
                    setGraphic(null);
                } else {
                    iv.setImage(new Image(url, 62, 46, true, true, true));
                    setGraphic(frame);
                    setAlignment(Pos.CENTER);
                }
            }
        });

        TableColumn<RescueReport, String> injuryCol = new TableColumn<>("Injury Type");
        injuryCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getInjuryType())));
        injuryCol.setPrefWidth(108);
        injuryCol.setMinWidth(98);

        TableColumn<RescueReport, String> descCol = new TableColumn<>("Description");
        descCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getDescription())));
        descCol.setPrefWidth(160);
        descCol.setMinWidth(135);
        descCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String text, boolean empty) {
                super.updateItem(text, empty);
                if (empty || text == null || text.isBlank()) {
                    setGraphic(null);
                    setText(null);
                } else {
                    Label lbl = new Label(text);
                    lbl.setWrapText(true);
                    lbl.setMaxWidth(Double.MAX_VALUE);
                    lbl.setTooltip(new Tooltip(text));
                    lbl.setStyle("-fx-text-fill:#26352E;-fx-font-size:12px;");
                    setText(null);
                    setGraphic(lbl);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<RescueReport, String> locCol = new TableColumn<>("Location");
        locCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getLocation())));
        locCol.setPrefWidth(126);
        locCol.setMinWidth(112);
        locCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String loc, boolean empty) {
                super.updateItem(loc, empty);
                if (empty || loc == null || loc.isBlank()) {
                    setGraphic(null);
                    setText(null);
                } else {
                    Label lbl = new Label(loc);
                    lbl.setWrapText(true);
                    lbl.setMaxWidth(Double.MAX_VALUE);
                    lbl.setTooltip(new Tooltip(loc));
                    lbl.setStyle("-fx-background-color:#F1F6F3;-fx-text-fill:#26352E;"
                            + "-fx-font-size:11.5px;-fx-padding:4 7;-fx-background-radius:7;");
                    setText(null);
                    setGraphic(lbl);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<RescueReport, String> updatedCol = new TableColumn<>("Updated");
        updatedCol.setCellValueFactory(d -> new SimpleStringProperty(formatDisplayTime(
                d.getValue().getUpdatedAt() != null ? d.getValue().getUpdatedAt() : d.getValue().getCreatedAt())));
        updatedCol.setPrefWidth(108);
        updatedCol.setMinWidth(98);

        TableColumn<RescueReport, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getStatus())));
        statusCol.setPrefWidth(108);
        statusCol.setMinWidth(98);
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null || status.isBlank()) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String up = status.trim().toUpperCase(Locale.ROOT);
                    Label pill = new Label(status);
                    String style = switch (up) {
                        case "RESCUED", "COMPLETED" -> "-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;";
                        case "ACCEPTED", "IN_PROGRESS", "DISPATCHED" -> "-fx-background-color:#2563EB;-fx-text-fill:#FFFFFF;";
                        case "PENDING" -> "-fx-background-color:#FEF3C7;-fx-text-fill:#92400E;";
                        case "REJECTED" -> "-fx-background-color:#DC2626;-fx-text-fill:#FFFFFF;";
                        default -> "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;";
                    };
                    pill.setStyle(style + "-fx-font-size:10.5px;-fx-font-weight:bold;"
                            + "-fx-padding:4 10;-fx-background-radius:999;");
                    setText(null);
                    setGraphic(pill);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<RescueReport, Void> actionsCol = new TableColumn<>("Actions");
        actionsCol.setPrefWidth(405);
        actionsCol.setMinWidth(385);
        actionsCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = compactReportBtn("View", "#0F4C5C");
            private final Button acceptBtn = compactReportBtn("Accept", "#16815F");
            private final Button startBtn = compactReportBtn("In Progress", "#2563EB");
            private final Button rescuedBtn = compactReportBtn("Rescued", "#0F766E");
            private final Button completeBtn = compactReportBtn("Complete", "#15803D");
            private final Button rejectBtn = compactReportBtn("Reject", "#DC2626");
            private final HBox box = new HBox(5, viewBtn, acceptBtn, startBtn, rescuedBtn, completeBtn, rejectBtn);
            {
                box.setAlignment(Pos.CENTER_LEFT);
                viewBtn.setOnAction(e -> { RescueReport r = row(); if (r != null) showReportDetailsDialog(r); });
                acceptBtn.setOnAction(e -> { RescueReport r = row(); if (r != null) handleAccept(r); });
                startBtn.setOnAction(e -> { RescueReport r = row(); if (r != null) handleRescueStatusChange(r, RescueReport.STATUS_IN_PROGRESS); });
                rescuedBtn.setOnAction(e -> { RescueReport r = row(); if (r != null) handleRescueStatusChangeWithRemarks(r, RescueReport.STATUS_RESCUED); });
                completeBtn.setOnAction(e -> { RescueReport r = row(); if (r != null) handleRescueStatusChangeWithRemarks(r, RescueReport.STATUS_COMPLETED); });
                rejectBtn.setOnAction(e -> { RescueReport r = row(); if (r != null) handleRescueStatusChange(r, RescueReport.STATUS_REJECTED); });
            }
            private RescueReport row() {
                int i = getIndex();
                return (i >= 0 && i < getTableView().getItems().size()) ? getTableView().getItems().get(i) : null;
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                RescueReport r = empty ? null : row();
                if (r == null) { setGraphic(null); return; }
                boolean isMine = myUid != null && myUid.equals(r.getAssignedTo());
                boolean pendingUnassigned = r.isPending() && r.isUnassigned();
                boolean canProgress = isMine && (RescueReport.STATUS_ACCEPTED.equals(r.getStatus())
                        || RescueReport.STATUS_DISPATCHED.equals(r.getStatus()));
                boolean canFinish = canProgress || (isMine && RescueReport.STATUS_IN_PROGRESS.equals(r.getStatus()));
                acceptBtn.setDisable(!pendingUnassigned);
                startBtn.setDisable(!canProgress);
                rescuedBtn.setDisable(!canFinish);
                completeBtn.setDisable(!(canFinish || (isMine && RescueReport.STATUS_RESCUED.equals(r.getStatus()))));
                rejectBtn.setDisable(!(pendingUnassigned || canFinish));
                setGraphic(box);
            }
        });

        tableView.getColumns().addAll(idCol, photoCol, injuryCol, descCol, locCol, updatedCol, statusCol, actionsCol);
        installPriorityHeaderStyling(tableView, "#0F4C5C");
        return tableView;
    }

    private Button compactReportBtn(String text, String colorHex) {
        Button b = new Button(text);
        b.setPrefHeight(27);
        b.setStyle("-fx-background-color:" + colorHex + ";-fx-text-fill:white;"
                + "-fx-font-size:11px;-fx-font-weight:bold;-fx-background-radius:7px;"
                + "-fx-padding:4 8;-fx-cursor:hand;");
        attachRescueHoverScale(b, 1.03);
        return b;
    }

    private void handleAccept(RescueReport report) {
        liveStatusBanner.setText("Accepting " + report.getReportId() + " atomically...");
        rescueReportController.acceptReport(report)
                .whenComplete((updated, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        alert("Could not accept report: " + FirebaseAuthService.extractUserMessage(error));
                        refreshLiveReports();
                        return;
                    }
                    alert("Rescue report " + updated.getReportId() + " accepted and assigned to your account!");
                    refreshLiveReports();
                }));
    }

    private void handleRescueStatusChangeWithRemarks(RescueReport report, String targetStatus) {
        TextInputDialog dlg = new TextInputDialog(report.getRescueRemarks() == null ? "" : report.getRescueRemarks());
        dlg.setTitle("Update Rescue Status — " + targetStatus);
        dlg.setHeaderText("Mark " + report.getReportId() + " as " + targetStatus);
        dlg.setContentText("Rescue remarks / outcome notes (optional):");
        dlg.showAndWait().ifPresent(remarks -> {
            liveStatusBanner.setText("Updating " + report.getReportId() + " to " + targetStatus + "...");
            rescueReportController.updateStatusWithRemarksByRescue(report, targetStatus, remarks)
                    .whenComplete((updated, error) -> Platform.runLater(() -> {
                        if (error != null) {
                            alert("Status update failed: " + FirebaseAuthService.extractUserMessage(error));
                            refreshLiveReports();
                            return;
                        }
                        alert("Report " + updated.getReportId() + " updated to " + updated.getStatus() + ".");
                        refreshLiveReports();
                    }));
        });
    }

    private void handleRescueStatusChange(RescueReport report, String targetStatus) {
        liveStatusBanner.setText("Updating " + report.getReportId() + " to " + targetStatus + "...");
        rescueReportController.updateStatusWithRemarksByRescue(report, targetStatus, null)
                .whenComplete((updated, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        alert("Status update failed: " + FirebaseAuthService.extractUserMessage(error));
                        refreshLiveReports();
                        return;
                    }
                    alert("Report " + updated.getReportId() + " updated to " + updated.getStatus() + ".");
                    refreshLiveReports();
                }));
    }

    private void showReportDetailsDialog(RescueReport report) {
        Alert dialog = new Alert(Alert.AlertType.INFORMATION);
        dialog.setTitle("Rescue Report Details");
        dialog.setHeaderText("Report " + safeStr(report.getReportId()) + " (" + safeStr(report.getStatus()) + ")");

        VBox box = new VBox(12);
        box.setPadding(new Insets(10, 0, 0, 0));
        if (report.getPhotoPath() != null && !report.getPhotoPath().isBlank()) {
            ImageView img = new ImageView(new Image(report.getPhotoPath(), 360, 230, true, true, true));
            img.setFitWidth(360);
            img.setFitHeight(230);
            img.setPreserveRatio(true);
            box.getChildren().add(img);
        }
        String coordsLine = (report.getLatitude() != null && report.getLongitude() != null)
                ? String.format(Locale.US, "\nGPS: %.5f, %.5f", report.getLatitude(), report.getLongitude())
                : "";
        Label details = new Label(
                "Report ID: " + safeStr(report.getReportId())
                        + "\nPriority: " + computePriority(report)
                        + (report.getAnimalType() != null ? "\nAnimal Type: " + report.getAnimalType() : "")
                        + "\nInjury Type: " + safeStr(report.getInjuryType())
                        + "\nLocation: " + safeStr(report.getLocation())
                        + coordsLine
                        + "\nReporter: " + safeStr(report.getUserName()) + " (UID: " + safeStr(report.getUserId()) + ")"
                        + (report.getContactNumber() != null ? "\nContact: " + report.getContactNumber() : "")
                        + "\nSubmitted: " + formatDisplayTime(report.getCreatedAt())
                        + "\nLast Updated: " + formatDisplayTime(report.getUpdatedAt())
                        + "\nStatus: " + safeStr(report.getStatus())
                        + "\nAssigned To: " + (report.isUnassigned() ? "Unassigned" : report.getAssignedTo())
                        + "\n\nDescription:\n" + safeStr(report.getDescription())
                        + (report.getAdditionalNotes() != null ? "\n\nAdditional Info:\n" + report.getAdditionalNotes() : "")
                        + (report.getRescueRemarks() != null ? "\n\nRescue Team Remarks:\n" + report.getRescueRemarks() : ""));
        details.setWrapText(true);
        details.setMaxWidth(420);
        box.getChildren().add(details);

        if (report.getLatitude() != null && report.getLongitude() != null) {
            Button mapBtn = makeMiniBtn("Open Location on Map", GREEN);
            String mapUrl = String.format(Locale.US,
                    "https://www.google.com/maps/dir/?api=1&destination=%.6f,%.6f",
                    report.getLatitude(), report.getLongitude());
            mapBtn.setOnAction(e -> openExternalUrl(mapUrl));
            box.getChildren().add(mapBtn);
        }

        dialog.getDialogPane().setContent(box);
        dialog.showAndWait();
    }

    // ================= 3. CASE ASSIGNMENT (LIVE ATOMIC SELF-ASSIGN) =================

    private VBox caseAssignmentPage() {
        VBox page = new VBox(18);
        page.setPadding(new Insets(24, 26, 28, 26));
        page.setFillWidth(true);
        page.setStyle("-fx-background-color:#F3FAF5;");

        // 1. Clean Header Card (NO paw icon)
        Label heading = new Label("Case Assignment");
        heading.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        heading.setWrapText(true);
        Label sub = new Label("Accept unassigned PENDING cases atomically. Firestore prevents duplicate assignments.");
        sub.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");
        sub.setWrapText(true);
        VBox titleBlock = new VBox(5, heading, sub);
        titleBlock.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titleBlock, Priority.ALWAYS);

        HBox headerCard = new HBox(titleBlock);
        headerCard.setAlignment(Pos.CENTER_LEFT);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        headerCard.setMaxWidth(Double.MAX_VALUE);
        headerCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        headerCard.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08)));

        String myUid = SessionManager.getInstance().getCurrentUser();

        // 2. Section A: Available Unassigned Pending Cases
        Label availTitle = new Label("Available Unassigned Pending Cases");
        availTitle.setStyle("-fx-font-size:17.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        Button refreshBtn = new Button("↻  Refresh Available Cases");
        refreshBtn.setPrefHeight(36);
        refreshBtn.setMinWidth(Region.USE_PREF_SIZE);
        refreshBtn.setMaxWidth(Region.USE_PREF_SIZE);
        String refNormal = "-fx-background-color:#16815F;-fx-text-fill:white;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 16;-fx-cursor:hand;";
        String refHover = "-fx-background-color:#10543F;-fx-text-fill:white;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 16;-fx-cursor:hand;";
        refreshBtn.setStyle(refNormal);
        refreshBtn.setEffect(new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.20)));
        refreshBtn.setOnMouseEntered(e -> refreshBtn.setStyle(refHover));
        refreshBtn.setOnMouseExited(e -> refreshBtn.setStyle(refNormal));
        attachRescueHoverScale(refreshBtn, 1.03);
        refreshBtn.setOnAction(e -> refreshLiveReports());

        Region availSpacer = new Region();
        HBox.setHgrow(availSpacer, Priority.ALWAYS);
        HBox availHeaderRow = new HBox(12, availTitle, availSpacer, refreshBtn);
        availHeaderRow.setAlignment(Pos.CENTER_LEFT);

        Label precondNote = new Label("Uses Firestore updateTime preconditions so two team members cannot claim the same case simultaneously.");
        precondNote.setWrapText(true);
        precondNote.setStyle("-fx-font-size:12px;-fx-text-fill:#718078;");

        FilteredList<RescueReport> available = new FilteredList<>(
                liveReports, r -> r.isPending() && r.isUnassigned());
        TableView<RescueReport> availTable = new TableView<>(available);
        styleAssignmentTable(availTable, "No unassigned pending cases right now.");
        availTable.setPrefHeight(270);

        TableColumn<RescueReport, String> idCol = new TableColumn<>("Case ID");
        idCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getReportId())));
        idCol.setPrefWidth(125);
        idCol.setMinWidth(105);

        TableColumn<RescueReport, String> injCol = new TableColumn<>("Injury Type");
        injCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getInjuryType())));
        injCol.setPrefWidth(155);
        injCol.setMinWidth(120);

        TableColumn<RescueReport, String> locCol = new TableColumn<>("Location");
        locCol.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getLocation())));
        locCol.setPrefWidth(220);
        locCol.setMinWidth(150);
        locCol.setCellFactory(col -> assignmentLocationCell());

        TableColumn<RescueReport, String> prioCol = new TableColumn<>("Priority");
        prioCol.setCellValueFactory(d -> new SimpleStringProperty(computePriority(d.getValue())));
        prioCol.setPrefWidth(112);
        prioCol.setMinWidth(95);
        prioCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || item.isBlank()) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Label pill = new Label(item);
                    String style = switch (item) {
                        case "Critical" -> "-fx-background-color:#FEE2E2;-fx-text-fill:#991B1B;";
                        case "High" -> "-fx-background-color:#FFEDD5;-fx-text-fill:#9A3412;";
                        case "Medium" -> "-fx-background-color:#FEF3C7;-fx-text-fill:#92400E;";
                        default -> "-fx-background-color:#DCFCE7;-fx-text-fill:#166534;";
                    };
                    pill.setStyle(style + "-fx-font-size:10.5px;-fx-font-weight:bold;"
                            + "-fx-padding:4 11;-fx-background-radius:999;");
                    setText(null);
                    setGraphic(pill);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<RescueReport, Void> assignCol = new TableColumn<>("Action");
        assignCol.setPrefWidth(195);
        assignCol.setMinWidth(175);
        assignCol.setCellFactory(col -> new TableCell<>() {
            private final Button btn = makeMiniBtn("Assign to Me (Atomic)", "#16815F");
            private final HBox box = new HBox(btn);
            {
                box.setAlignment(Pos.CENTER_LEFT);
                btn.setStyle("-fx-background-color:#16815F;-fx-text-fill:white;"
                        + "-fx-font-size:11.5px;-fx-font-weight:bold;-fx-background-radius:8px;"
                        + "-fx-padding:5 12;-fx-cursor:hand;");
                btn.setOnAction(e -> {
                    int idx = getIndex();
                    if (idx >= 0 && idx < getTableView().getItems().size()) {
                        handleAccept(getTableView().getItems().get(idx));
                    }
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : box);
            }
        });
        availTable.getColumns().addAll(idCol, injCol, locCol, prioCol, assignCol);
        installPriorityHeaderStyling(availTable, "#0F4C5C");

        VBox unassignedCard = new VBox(12, availHeaderRow, precondNote, availTable);
        unassignedCard.setPadding(new Insets(18, 20, 18, 20));
        unassignedCard.setMaxWidth(Double.MAX_VALUE);
        unassignedCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        unassignedCard.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));

        // 3. Section B: Currently Assigned Cases
        Label assignedTitle = new Label("Currently Assigned Cases");
        assignedTitle.setStyle("-fx-font-size:17.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        FilteredList<RescueReport> assigned = new FilteredList<>(liveReports, r -> !r.isUnassigned());
        TableView<RescueReport> assignedTable = new TableView<>(assigned);
        styleAssignmentTable(assignedTable, "No cases assigned yet.");
        assignedTable.setPrefHeight(260);

        TableColumn<RescueReport, String> aId = new TableColumn<>("Case ID");
        aId.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getReportId())));
        aId.setPrefWidth(125);
        aId.setMinWidth(105);

        TableColumn<RescueReport, String> aInj = new TableColumn<>("Injury Type");
        aInj.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getInjuryType())));
        aInj.setPrefWidth(155);
        aInj.setMinWidth(120);

        TableColumn<RescueReport, String> aLoc = new TableColumn<>("Location");
        aLoc.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getLocation())));
        aLoc.setPrefWidth(220);
        aLoc.setMinWidth(150);
        aLoc.setCellFactory(col -> assignmentLocationCell());

        TableColumn<RescueReport, String> aStatus = new TableColumn<>("Status");
        aStatus.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getStatus())));
        aStatus.setPrefWidth(130);
        aStatus.setMinWidth(110);
        aStatus.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null || status.isBlank()) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String up = status.trim().toUpperCase(Locale.ROOT);
                    Label pill = new Label(status);
                    String style = switch (up) {
                        case "ACCEPTED" -> "-fx-background-color:#2563EB;-fx-text-fill:#FFFFFF;";
                        case "IN_PROGRESS", "DISPATCHED" -> "-fx-background-color:#4F46E5;-fx-text-fill:#FFFFFF;";
                        case "RESCUED", "COMPLETED" -> "-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;";
                        case "PENDING" -> "-fx-background-color:#FEF3C7;-fx-text-fill:#92400E;";
                        case "REJECTED" -> "-fx-background-color:#DC2626;-fx-text-fill:#FFFFFF;";
                        default -> "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;";
                    };
                    pill.setStyle(style + "-fx-font-size:10.5px;-fx-font-weight:bold;"
                            + "-fx-padding:4 11;-fx-background-radius:999;");
                    setText(null);
                    setGraphic(pill);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<RescueReport, String> aWho = new TableColumn<>("Assigned Member");
        aWho.setCellValueFactory(d -> new SimpleStringProperty(shortenUid(d.getValue().getAssignedTo(), myUid)));
        aWho.setPrefWidth(175);
        aWho.setMinWidth(140);

        assignedTable.getColumns().addAll(aId, aInj, aLoc, aStatus, aWho);
        installPriorityHeaderStyling(assignedTable, "#0F4C5C");

        VBox assignedCard = new VBox(12, assignedTitle, assignedTable);
        assignedCard.setPadding(new Insets(18, 20, 18, 20));
        assignedCard.setMaxWidth(Double.MAX_VALUE);
        assignedCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        assignedCard.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));

        page.getChildren().addAll(headerCard, unassignedCard, assignedCard);
        refreshLiveReports();
        return page;
    }

    private void styleAssignmentTable(TableView<RescueReport> table, String emptyMessage) {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setFixedCellSize(48);
        table.setMinWidth(0);
        table.setMaxWidth(Double.MAX_VALUE);
        table.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:12;-fx-background-radius:12;-fx-table-cell-border-color:#EAF3EC;"
                + "-fx-font-size:12.5px;");

        Label emptyLbl = new Label(emptyMessage);
        emptyLbl.setWrapText(true);
        emptyLbl.setStyle("-fx-font-size:13.5px;-fx-text-fill:#718078;-fx-padding:24 16;");
        StackPane emptyPane = new StackPane(emptyLbl);
        emptyPane.setAlignment(Pos.CENTER);
        table.setPlaceholder(emptyPane);

        table.setRowFactory(tv -> {
            TableRow<RescueReport> row = new TableRow<>() {
                @Override
                protected void updateItem(RescueReport item, boolean empty) {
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
    }

    private TableCell<RescueReport, String> assignmentLocationCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String loc, boolean empty) {
                super.updateItem(loc, empty);
                if (empty || loc == null || loc.isBlank()) {
                    setGraphic(null);
                    setText(null);
                } else {
                    Label lbl = new Label(loc);
                    lbl.setMaxWidth(Double.MAX_VALUE);
                    lbl.setTooltip(new Tooltip(loc));
                    lbl.setStyle("-fx-background-color:#F1F6F3;-fx-text-fill:#26352E;"
                            + "-fx-font-size:11.5px;-fx-padding:4 8;-fx-background-radius:7;");
                    setText(null);
                    setGraphic(lbl);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        };
    }

    // ================= 4. STATUS TRACKING =================

    private VBox statusTrackingPage() {
        VBox page = new VBox(18);
        page.setPadding(new Insets(24, 24, 28, 24));
        page.setFillWidth(true);
        page.setStyle("-fx-background-color:#F3FAF5;");

        // 1. Clean Header Card (NO paw icon)
        Label heading = new Label("Status Tracking");
        heading.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        heading.setWrapText(true);
        Label sub = new Label("Track and update status for your accepted rescue cases.");
        sub.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");
        sub.setWrapText(true);
        VBox titleBlock = new VBox(5, heading, sub);
        titleBlock.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titleBlock, Priority.ALWAYS);

        HBox headerCard = new HBox(titleBlock);
        headerCard.setAlignment(Pos.CENTER_LEFT);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        headerCard.setMaxWidth(Double.MAX_VALUE);
        headerCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        headerCard.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08)));

        String myUid = SessionManager.getInstance().getCurrentUser();

        // Reactive local FilteredList (zero Firestore queries when switching status tabs!)
        final String[] activeStatusFilter = { "ALL" };
        FilteredList<RescueReport> myCases = new FilteredList<>(liveReports, r ->
                myUid != null && myUid.equals(r.getAssignedTo()));

        TableView<RescueReport> myCasesTable = buildLiveReportsTable(myCases, myUid);
        myCasesTable.setPrefHeight(420);
        myCasesTable.setMinHeight(280);

        Label emptyLbl = new Label("You have no assigned rescue cases yet. Accept a PENDING report from Rescue Reports or Case Assignment.");
        emptyLbl.setWrapText(true);
        emptyLbl.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;-fx-padding:22 16;");
        StackPane emptyPane = new StackPane(emptyLbl);
        emptyPane.setAlignment(Pos.CENTER);
        myCasesTable.setPlaceholder(emptyPane);

        // 2. Interactive Status Filter Tabs Card
        Button allBtn = statusFilterButton("ALL");
        Button pendBtn = statusFilterButton("PENDING");
        Button accBtn = statusFilterButton("ACCEPTED");
        Button progBtn = statusFilterButton("IN_PROGRESS");
        Button rescBtn = statusFilterButton("RESCUED");

        Map<String, Button> filterBtns = new LinkedHashMap<>();
        filterBtns.put("ALL", allBtn);
        filterBtns.put("PENDING", pendBtn);
        filterBtns.put("ACCEPTED", accBtn);
        filterBtns.put("IN_PROGRESS", progBtn);
        filterBtns.put("RESCUED", rescBtn);

        Runnable applyFilter = () -> {
            String sel = activeStatusFilter[0];
            myCases.setPredicate(r -> {
                if (myUid == null || !myUid.equals(r.getAssignedTo())) return false;
                if ("ALL".equals(sel)) return true;
                return sel.equalsIgnoreCase(r.getStatus());
            });
            emptyLbl.setText("ALL".equals(sel)
                    ? "You have no assigned rescue cases yet. Accept a PENDING report from Rescue Reports or Case Assignment."
                    : "No " + sel + " cases found for your account.");
            filterBtns.forEach((key, btn) -> styleStatusFilterButton(btn, key, key.equals(sel)));
        };

        filterBtns.forEach((key, btn) -> {
            attachRescueHoverScale(btn, 1.04);
            btn.setOnAction(e -> {
                if (!"ALL".equals(key) && key.equals(activeStatusFilter[0])) {
                    activeStatusFilter[0] = "ALL";
                } else {
                    activeStatusFilter[0] = key;
                }
                applyFilter.run();
            });
        });
        applyFilter.run();

        Label arrow1 = flowArrow();
        Label arrow2 = flowArrow();
        Label arrow3 = flowArrow();
        HBox filterBar = new HBox(10, allBtn, pendBtn, arrow1, accBtn, arrow2, progBtn, arrow3, rescBtn);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.setPadding(new Insets(12, 16, 12, 16));
        filterBar.setStyle("-fx-background-color:#FFFFFF;-fx-background-radius:14px;"
                + "-fx-border-color:#D4E9DC;-fx-border-width:1.2;-fx-border-radius:14px;");
        filterBar.setEffect(new DropShadow(10, 0, 2, Color.rgb(16, 84, 63, 0.06)));

        // 3. My Active Rescue Cases Card (compact right-aligned Refresh button + TableView)
        Label sectionHeading = new Label("My Active Rescue Cases");
        sectionHeading.setStyle("-fx-font-size:17.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        Button refreshBtn = new Button("↻  Refresh My Cases");
        refreshBtn.setPrefHeight(36);
        refreshBtn.setMinWidth(Region.USE_PREF_SIZE);
        refreshBtn.setMaxWidth(Region.USE_PREF_SIZE);
        String refNormal = "-fx-background-color:#16815F;-fx-text-fill:white;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 16;-fx-cursor:hand;";
        String refHover = "-fx-background-color:#10543F;-fx-text-fill:white;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 16;-fx-cursor:hand;";
        refreshBtn.setStyle(refNormal);
        refreshBtn.setEffect(new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.20)));
        refreshBtn.setOnMouseEntered(e -> refreshBtn.setStyle(refHover));
        refreshBtn.setOnMouseExited(e -> refreshBtn.setStyle(refNormal));
        attachRescueHoverScale(refreshBtn, 1.03);
        refreshBtn.setOnAction(e -> refreshLiveReports());

        Region secSpacer = new Region();
        HBox.setHgrow(secSpacer, Priority.ALWAYS);
        HBox sectionHeaderRow = new HBox(12, sectionHeading, secSpacer, refreshBtn);
        sectionHeaderRow.setAlignment(Pos.CENTER_LEFT);

        VBox form = new VBox(14, sectionHeaderRow, myCasesTable);
        form.setPadding(new Insets(18, 20, 18, 20));
        form.setMinWidth(0);
        form.setMaxWidth(Double.MAX_VALUE);
        form.setStyle("-fx-background-color:#FFFFFF;-fx-background-radius:16px;"
                + "-fx-border-color:#D4E9DC;-fx-border-width:1.2;-fx-border-radius:16px;");
        form.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));
        VBox.setVgrow(myCasesTable, Priority.ALWAYS);

        page.getChildren().addAll(headerCard, filterBar, form);
        refreshLiveReports();
        return page;
    }

    private Button statusFilterButton(String label) {
        Button b = new Button(label);
        b.setPrefHeight(34);
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setMaxWidth(Region.USE_PREF_SIZE);
        b.setFocusTraversable(false);
        return b;
    }

    private void styleStatusFilterButton(Button b, String key, boolean active) {
        if (active) {
            String bg = switch (key) {
                case "PENDING" -> "#D97706";
                case "ACCEPTED" -> "#0F766E";
                case "IN_PROGRESS" -> "#2563EB";
                case "RESCUED" -> "#16815F";
                default -> "#0F4C5C";
            };
            b.setStyle("-fx-background-color:" + bg + ";-fx-text-fill:#FFFFFF;"
                    + "-fx-border-color:" + bg + ";-fx-border-width:1.5;"
                    + "-fx-font-size:12px;-fx-font-weight:bold;-fx-padding:0 16;"
                    + "-fx-background-radius:999;-fx-border-radius:999;-fx-cursor:hand;");
            b.setEffect(new DropShadow(9, 0, 2, Color.rgb(16, 84, 63, 0.24)));
        } else {
            b.setStyle("-fx-background-color:#F3FAF5;-fx-text-fill:#26352E;"
                    + "-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                    + "-fx-font-size:12px;-fx-font-weight:bold;-fx-padding:0 15;"
                    + "-fx-background-radius:999;-fx-border-radius:999;-fx-cursor:hand;");
            b.setEffect(null);
        }
    }

    private Label flowArrow() {
        Label l = new Label("→");
        l.setStyle("-fx-text-fill:#718078;-fx-font-size:14px;-fx-font-weight:bold;");
        return l;
    }

    // ================= 5. DOCTOR COORDINATION (REAL FIRESTORE) =================

    private VBox doctorPage() {
        VBox page = new VBox(14);
        page.setPadding(new Insets(18, 24, 24, 24));
        page.setFillWidth(true);
        page.setStyle("-fx-background-color:#F3FAF5;");

        // 1. Clean compact heading (NO paw icon, NO excessive top spacing)
        Label heading = new Label("Doctor Coordination");
        heading.setStyle("-fx-font-size:24px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        Label statusLabel = new Label("Loading approved veterinarians and your coordination requests...");
        statusLabel.setWrapText(true);
        statusLabel.setStyle("-fx-font-size:11.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;"
                + "-fx-background-color:#E5F4E9;-fx-border-color:#D4E9DC;-fx-border-radius:999;"
                + "-fx-background-radius:999;-fx-padding:4 12;");

        Region hdrSpacer = new Region();
        HBox.setHgrow(hdrSpacer, Priority.ALWAYS);
        HBox topHeader = new HBox(12, heading, hdrSpacer, statusLabel);
        topHeader.setAlignment(Pos.CENTER_LEFT);

        // 2. Request Veterinary Assistance Form Card (2-column balanced GridPane)
        Label formTitle = new Label("Request Veterinary Assistance");
        formTitle.setStyle("-fx-font-size:17.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        ComboBox<String> caseCombo = new ComboBox<>();
        caseCombo.setEditable(true);
        caseCombo.setPromptText("Select active rescue case ID or type one");
        caseCombo.setPrefHeight(38);
        caseCombo.setMaxWidth(Double.MAX_VALUE);
        styleCoordControl(caseCombo);
        for (RescueReport r : liveReports) {
            caseCombo.getItems().add(r.getReportId());
        }

        ComboBox<String> priorityCombo = new ComboBox<>();
        priorityCombo.getItems().addAll("Critical", "High", "Medium");
        priorityCombo.setValue("High");
        priorityCombo.setPrefHeight(38);
        priorityCombo.setMaxWidth(Double.MAX_VALUE);
        styleCoordControl(priorityCombo);

        ComboBox<DoctorDirectoryEntry> doctorCombo = new ComboBox<>(approvedDoctors);
        doctorCombo.setPromptText("Select approved veterinarian");
        doctorCombo.setPrefHeight(38);
        doctorCombo.setMaxWidth(Double.MAX_VALUE);
        styleCoordControl(doctorCombo);

        // Compact Doctor Information Card (populated strictly from actual selected doctor)
        Label docCardTitle = new Label("Selected Veterinarian");
        docCardTitle.setStyle("-fx-font-size:11px;-fx-font-weight:bold;-fx-text-fill:#718078;");
        Label docNameVal = coordInfoValue("Not selected yet");
        Label docSpecVal = coordInfoValue("—");
        Label docClinicVal = coordInfoValue("—");
        Label docPhoneVal = coordInfoValue("—");

        GridPane docMetaGrid = new GridPane();
        docMetaGrid.setHgap(14);
        docMetaGrid.setVgap(5);
        ColumnConstraints dm1 = new ColumnConstraints();
        dm1.setPercentWidth(50);
        ColumnConstraints dm2 = new ColumnConstraints();
        dm2.setPercentWidth(50);
        docMetaGrid.getColumnConstraints().addAll(dm1, dm2);
        docMetaGrid.add(coordMetaPair("Doctor", docNameVal), 0, 0);
        docMetaGrid.add(coordMetaPair("Specialization", docSpecVal), 1, 0);
        docMetaGrid.add(coordMetaPair("Clinic", docClinicVal), 0, 1);
        docMetaGrid.add(coordMetaPair("Phone", docPhoneVal), 1, 1);

        VBox doctorInfoCard = new VBox(6, docCardTitle, docMetaGrid);
        doctorInfoCard.setPadding(new Insets(10, 14, 10, 14));
        doctorInfoCard.setMaxWidth(Double.MAX_VALUE);
        doctorInfoCard.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;"
                + "-fx-border-width:1.1;-fx-border-radius:12;-fx-background-radius:12;");

        doctorCombo.setOnAction(e -> {
            DoctorDirectoryEntry d = doctorCombo.getValue();
            if (d != null) {
                docNameVal.setText(isBlank(d.fullName()) ? "—" : d.fullName());
                docSpecVal.setText(isBlank(d.specialization()) ? "General Vet" : d.specialization());
                docClinicVal.setText(isBlank(d.clinicName()) ? "N/A" : d.clinicName());
                docPhoneVal.setText(isBlank(d.mobileNumber()) ? "N/A" : d.mobileNumber());
            } else {
                docNameVal.setText("Not selected yet");
                docSpecVal.setText("—");
                docClinicVal.setText("—");
                docPhoneVal.setText("—");
            }
        });

        TextArea symptoms = new TextArea();
        symptoms.setPromptText("Describe the animal's condition, bleeding, trauma, or urgency...");
        symptoms.setWrapText(true);
        symptoms.setPrefRowCount(3);
        symptoms.setPrefHeight(96);
        String taNormal = "-fx-control-inner-background:#F3FAF5;-fx-background-color:#F3FAF5;"
                + "-fx-border-color:#D4E9DC;-fx-border-width:1.2;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-padding:6;-fx-font-size:13px;-fx-text-fill:#26352E;";
        String taFocus = "-fx-control-inner-background:#FFFFFF;-fx-background-color:#FFFFFF;"
                + "-fx-border-color:#16815F;-fx-border-width:1.5;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-padding:6;-fx-font-size:13px;-fx-text-fill:#26352E;";
        symptoms.setStyle(taNormal);
        symptoms.focusedProperty().addListener((o, ov, focused) ->
                symptoms.setStyle(focused ? taFocus : taNormal));

        GridPane formGrid = new GridPane();
        formGrid.setHgap(18);
        formGrid.setVgap(14);
        ColumnConstraints fc1 = new ColumnConstraints();
        fc1.setPercentWidth(50);
        fc1.setHgrow(Priority.ALWAYS);
        ColumnConstraints fc2 = new ColumnConstraints();
        fc2.setPercentWidth(50);
        fc2.setHgrow(Priority.ALWAYS);
        formGrid.getColumnConstraints().addAll(fc1, fc2);

        // ROW 1: Rescue Case ID | Priority
        formGrid.add(coordFieldBox("Rescue Case ID", caseCombo), 0, 0);
        formGrid.add(coordFieldBox("Priority", priorityCombo), 1, 0);

        // ROW 2: Approved Veterinarian | Compact Doctor Information Card
        formGrid.add(coordFieldBox("Approved Veterinarian", doctorCombo), 0, 1);
        formGrid.add(doctorInfoCard, 1, 1);
        GridPane.setValignment(doctorInfoCard, javafx.geometry.VPos.BOTTOM);

        // ROW 3: Symptoms TextArea (full width)
        VBox sympBox = coordFieldBox("Animal Condition / Symptoms", symptoms);
        formGrid.add(sympBox, 0, 2, 2, 1);

        Button sendBtn = new Button("Send Medical Assistance Request");
        sendBtn.setPrefHeight(40);
        sendBtn.setMinWidth(Region.USE_PREF_SIZE);
        sendBtn.setMaxWidth(Region.USE_PREF_SIZE);
        String sendNormal = "-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 22;-fx-cursor:hand;";
        String sendHover = "-fx-background-color:#10543F;-fx-text-fill:#FFFFFF;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 22;-fx-cursor:hand;";
        sendBtn.setStyle(sendNormal);
        sendBtn.setEffect(new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.22)));
        sendBtn.setOnMouseEntered(e -> sendBtn.setStyle(sendHover));
        sendBtn.setOnMouseExited(e -> sendBtn.setStyle(sendNormal));
        attachRescueHoverScale(sendBtn, 1.03);

        sendBtn.setOnAction(e -> {
            String caseIdVal = caseCombo.getEditor().getText();
            if (isBlank(caseIdVal)) caseIdVal = caseCombo.getValue();
            sendBtn.setDisable(true);
            statusLabel.setText("Saving doctor request to Firestore...");
            doctorController.submitRequest(caseIdVal, doctorCombo.getValue(), priorityCombo.getValue(), symptoms.getText())
                    .whenComplete((saved, err) -> Platform.runLater(() -> {
                        sendBtn.setDisable(false);
                        if (err != null) {
                            statusLabel.setText("Request failed: " + FirebaseAuthService.extractUserMessage(err));
                            alert("Could not submit doctor request: " + FirebaseAuthService.extractUserMessage(err));
                            return;
                        }
                        symptoms.clear();
                        statusLabel.setText("Saved request " + saved.getRequestId() + " for case " + saved.getCaseId() + ".");
                        reloadDoctorCoordination(statusLabel);
                    }));
        });

        HBox sendRow = new HBox(sendBtn);
        sendRow.setAlignment(Pos.CENTER_RIGHT);

        VBox form = new VBox(14, formTitle, formGrid, sendRow);
        form.setPadding(new Insets(18, 22, 18, 22));
        form.setMaxWidth(Double.MAX_VALUE);
        form.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        form.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));

        // 3. My Doctor Coordination Requests Card
        Label reqTitle = new Label("My Doctor Coordination Requests");
        reqTitle.setStyle("-fx-font-size:17.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        Button refreshReq = new Button("↻  Refresh Doctors & Requests");
        refreshReq.setPrefHeight(36);
        refreshReq.setMinWidth(Region.USE_PREF_SIZE);
        refreshReq.setMaxWidth(Region.USE_PREF_SIZE);
        String rrNormal = "-fx-background-color:#FFFFFF;-fx-text-fill:#10543F;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:10px;-fx-background-radius:10px;-fx-padding:0 15;-fx-cursor:hand;";
        String rrHover = "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-border-color:#16815F;-fx-border-width:1.2;"
                + "-fx-border-radius:10px;-fx-background-radius:10px;-fx-padding:0 15;-fx-cursor:hand;";
        refreshReq.setStyle(rrNormal);
        refreshReq.setOnMouseEntered(e -> refreshReq.setStyle(rrHover));
        refreshReq.setOnMouseExited(e -> refreshReq.setStyle(rrNormal));
        attachRescueHoverScale(refreshReq, 1.03);
        refreshReq.setOnAction(e -> reloadDoctorCoordination(statusLabel));

        Region reqSpacer = new Region();
        HBox.setHgrow(reqSpacer, Priority.ALWAYS);
        HBox reqHeaderRow = new HBox(12, reqTitle, reqSpacer, refreshReq);
        reqHeaderRow.setAlignment(Pos.CENTER_LEFT);

        TableView<DoctorCoordinationRequest> reqTable = new TableView<>(doctorRequests);
        reqTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        reqTable.setFixedCellSize(48);
        reqTable.setPrefHeight(260);
        reqTable.setMinWidth(0);
        reqTable.setMaxWidth(Double.MAX_VALUE);
        reqTable.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:12;-fx-background-radius:12;-fx-table-cell-border-color:#EAF3EC;"
                + "-fx-font-size:12.5px;");

        Label emptyReq = new Label("No doctor coordination requests submitted yet.");
        emptyReq.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;-fx-padding:22 16;");
        reqTable.setPlaceholder(emptyReq);

        reqTable.setRowFactory(tv -> {
            TableRow<DoctorCoordinationRequest> row = new TableRow<>() {
                @Override
                protected void updateItem(DoctorCoordinationRequest item, boolean empty) {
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

        TableColumn<DoctorCoordinationRequest, String> rId = new TableColumn<>("Request ID");
        rId.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getRequestId())));
        rId.setPrefWidth(130);
        rId.setMinWidth(110);

        TableColumn<DoctorCoordinationRequest, String> rCase = new TableColumn<>("Case ID");
        rCase.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getCaseId())));
        rCase.setPrefWidth(130);
        rCase.setMinWidth(105);

        TableColumn<DoctorCoordinationRequest, String> rDoc = new TableColumn<>("Veterinarian");
        rDoc.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getDoctorName())));
        rDoc.setPrefWidth(175);
        rDoc.setMinWidth(135);

        TableColumn<DoctorCoordinationRequest, String> rPrio = new TableColumn<>("Priority");
        rPrio.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getPriority())));
        rPrio.setPrefWidth(110);
        rPrio.setMinWidth(95);
        rPrio.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String prio, boolean empty) {
                super.updateItem(prio, empty);
                if (empty || prio == null || prio.isBlank()) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String up = prio.trim().toUpperCase(Locale.ROOT);
                    Label pill = new Label(prio);
                    String style = switch (up) {
                        case "CRITICAL" -> "-fx-background-color:#FEE2E2;-fx-text-fill:#991B1B;";
                        case "HIGH" -> "-fx-background-color:#FFEDD5;-fx-text-fill:#9A3412;";
                        case "MEDIUM" -> "-fx-background-color:#FEF3C7;-fx-text-fill:#92400E;";
                        default -> "-fx-background-color:#DCFCE7;-fx-text-fill:#166534;";
                    };
                    pill.setStyle(style + "-fx-font-size:10.5px;-fx-font-weight:bold;"
                            + "-fx-padding:4 11;-fx-background-radius:999;");
                    setText(null);
                    setGraphic(pill);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<DoctorCoordinationRequest, String> rStatus = new TableColumn<>("Status");
        rStatus.setCellValueFactory(d -> new SimpleStringProperty(safeStr(d.getValue().getStatus())));
        rStatus.setPrefWidth(125);
        rStatus.setMinWidth(105);
        rStatus.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null || status.isBlank()) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String up = status.trim().toUpperCase(Locale.ROOT);
                    Label pill = new Label(status);
                    String style = switch (up) {
                        case "COMPLETED", "APPROVED", "ACCEPTED" -> "-fx-background-color:#DCFCE7;-fx-text-fill:#166534;";
                        case "PENDING" -> "-fx-background-color:#FEF3C7;-fx-text-fill:#92400E;";
                        case "REJECTED", "CANCELLED" -> "-fx-background-color:#FEE2E2;-fx-text-fill:#991B1B;";
                        default -> "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;";
                    };
                    pill.setStyle(style + "-fx-font-size:10.5px;-fx-font-weight:bold;"
                            + "-fx-padding:4 11;-fx-background-radius:999;");
                    setText(null);
                    setGraphic(pill);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<DoctorCoordinationRequest, String> rDate = new TableColumn<>("Submitted");
        rDate.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDisplayCreatedAt()));
        rDate.setPrefWidth(155);
        rDate.setMinWidth(130);

        reqTable.getColumns().addAll(rId, rCase, rDoc, rPrio, rStatus, rDate);
        installPriorityHeaderStyling(reqTable, "#0F4C5C");

        VBox requestsCard = new VBox(12, reqHeaderRow, reqTable);
        requestsCard.setPadding(new Insets(18, 22, 18, 22));
        requestsCard.setMaxWidth(Double.MAX_VALUE);
        requestsCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        requestsCard.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));

        page.getChildren().addAll(topHeader, form, requestsCard);
        reloadDoctorCoordination(statusLabel);
        return page;
    }

    private void styleCoordControl(Control ctrl) {
        String normal = "-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:10;-fx-background-radius:10;-fx-font-size:13px;";
        String focused = "-fx-background-color:#FFFFFF;-fx-border-color:#16815F;-fx-border-width:1.5;"
                + "-fx-border-radius:10;-fx-background-radius:10;-fx-font-size:13px;";
        ctrl.setStyle(normal);
        ctrl.focusedProperty().addListener((o, ov, isFocused) ->
                ctrl.setStyle(isFocused ? focused : normal));
    }

    private VBox coordFieldBox(String labelText, Node input) {
        Label lbl = new Label(labelText);
        lbl.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#26352E;");
        return new VBox(6, lbl, input);
    }

    private VBox coordMetaPair(String key, Label val) {
        Label k = new Label(key.toUpperCase(Locale.ROOT));
        k.setStyle("-fx-font-size:9.5px;-fx-font-weight:bold;-fx-text-fill:#718078;");
        return new VBox(1, k, val);
    }

    private Label coordInfoValue(String text) {
        Label l = new Label(text);
        l.setWrapText(true);
        l.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#26352E;");
        return l;
    }

    private void reloadDoctorCoordination(Label statusLabel) {
        doctorController.loadApprovedDoctors().whenComplete((docs, err) -> Platform.runLater(() -> {
            if (err != null) {
                statusLabel.setText("Veterinarian directory note: " + FirebaseAuthService.extractUserMessage(err));
            } else {
                approvedDoctors.setAll(docs);
                dashDoctorCountLabel.setText("Approved veterinarians available: " + docs.size());
                if (docs.isEmpty()) {
                    statusLabel.setText("No approved veterinarians found in Firestore yet.");
                } else {
                    statusLabel.setText("Loaded " + docs.size() + " approved veterinarian(s).");
                }
            }
        }));
        doctorController.loadMyRequests().whenComplete((reqs, err) -> Platform.runLater(() -> {
            if (err == null) {
                doctorRequests.setAll(reqs);
            }
        }));
    }

    // ================= 6. AI FIRST-AID (HONEST REFERENCE GUIDE) =================

    private VBox firstAidPage() {
        VBox page = new VBox(18);
        page.setPadding(new Insets(22, 26, 26, 26));
        page.setFillWidth(true);
        page.setStyle("-fx-background-color:#F3FAF5;");

        // 1. Clean Header Card (NO paw icon, NO Important Notice warning banner)
        Label heading = new Label("Animal First-Aid Guidance");
        heading.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        heading.setWrapText(true);
        Label sub = new Label("Emergency stabilization reference for field rescuers.");
        sub.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");
        sub.setWrapText(true);
        VBox titleBlock = new VBox(5, heading, sub);
        titleBlock.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titleBlock, Priority.ALWAYS);

        HBox headerCard = new HBox(titleBlock);
        headerCard.setAlignment(Pos.CENTER_LEFT);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        headerCard.setMaxWidth(Double.MAX_VALUE);
        headerCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        headerCard.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08)));

        // Exact existing guidance content preserved verbatim
        Map<String, String> guides = new LinkedHashMap<>();
        guides.put("Fracture / Bleeding",
                "SAFE STEPS:\n• Keep the animal calm, quiet, and warm.\n• Apply gentle pressure to active bleeding using a clean cloth.\n• Immobilize the animal on a flat board or blanket for transport.\n\nDO NOT:\n• Do not try to straighten broken bones.\n• Do not give human painkillers (paracetamol/ibuprofen are toxic to pets).");
        guides.put("Accident / Hit & Run",
                "SAFE STEPS:\n• Secure traffic area first so rescuers stay safe.\n• Slide the animal carefully onto a rigid sheet keeping spine level.\n• Check breathing and keep airways clear.\n\nDO NOT:\n• Do not lift by legs or neck.\n• Do not force water into the mouth.");
        guides.put("Poisoning",
                "SAFE STEPS:\n• Move the animal away from the suspected toxin immediately.\n• Take a photo of any container/plant/substance for the vet.\n• Transport to the nearest veterinary clinic urgently.\n\nDO NOT:\n• Do not induce vomiting unless instructed by a veterinarian.");
        guides.put("Burns",
                "SAFE STEPS:\n• Cool the affected area gently with cool (not ice-cold) running water for 10–15 minutes.\n• Cover loosely with a clean non-stick damp cloth.\n\nDO NOT:\n• Do not apply butter, toothpaste, oil, or harsh antiseptics.\n• Do not pop blisters.");
        guides.put("Trapped / Stuck",
                "SAFE STEPS:\n• Approach slowly and speak softly; frightened animals may bite.\n• Use thick gloves/towel when freeing safely.\n• Call fire/rescue specialists if high/electrical hazard exists.\n\nDO NOT:\n• Do not pull forcefully against tight metal or wire.");
        guides.put("Weakness / Skin Infection",
                "SAFE STEPS:\n• Move to shade and offer small sips of clean water if alert.\n• Isolate from healthy animals until a vet checks contagious conditions.\n\nDO NOT:\n• Do not apply unprescribed steroids or human creams.");

        // 2. Main White Card with Category Pills + Side-by-Side SAFE STEPS / DO NOT Cards
        Label catTitle = new Label("Select Injury Category");
        catTitle.setStyle("-fx-font-size:16.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        Label selectedHeading = new Label();
        selectedHeading.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        selectedHeading.setWrapText(true);

        VBox safeBulletsBox = new VBox(8);
        VBox doNotBulletsBox = new VBox(8);

        HBox safeCard = buildGuidanceSideCard("SAFE STEPS", "#16815F", "#F3FAF5", "#D4E9DC", safeBulletsBox);
        HBox doNotCard = buildGuidanceSideCard("DO NOT", "#DC2626", "#FEF2F2", "#FECACA", doNotBulletsBox);

        GridPane guidanceGrid = new GridPane();
        guidanceGrid.setHgap(16);
        guidanceGrid.setVgap(14);
        guidanceGrid.setMaxWidth(Double.MAX_VALUE);
        ColumnConstraints gc1 = new ColumnConstraints();
        gc1.setPercentWidth(50);
        gc1.setHgrow(Priority.ALWAYS);
        ColumnConstraints gc2 = new ColumnConstraints();
        gc2.setPercentWidth(50);
        gc2.setHgrow(Priority.ALWAYS);
        guidanceGrid.getColumnConstraints().addAll(gc1, gc2);
        guidanceGrid.add(safeCard, 0, 0);
        guidanceGrid.add(doNotCard, 1, 0);
        GridPane.setHgrow(safeCard, Priority.ALWAYS);
        GridPane.setHgrow(doNotCard, Priority.ALWAYS);

        FlowPane chips = new FlowPane(10, 10);
        chips.setAlignment(Pos.CENTER_LEFT);
        Map<String, Button> chipButtons = new LinkedHashMap<>();

        java.util.function.Consumer<String> selectCategory = catName -> {
            String raw = guides.getOrDefault(catName, "");
            selectedHeading.setText(catName);

            String[] split = raw.split("\\n\\nDO NOT:\\n", 2);
            String safeText = split[0].replaceFirst("^SAFE STEPS:\\n", "");
            String doNotText = split.length > 1 ? split[1] : "";

            populateGuidanceBullets(safeBulletsBox, safeText, "#16815F");
            populateGuidanceBullets(doNotBulletsBox, doNotText, "#DC2626");

            chipButtons.forEach((k, btn) -> styleFirstAidChip(btn, k.equals(catName)));

            guidanceGrid.setOpacity(0.35);
            FadeTransition ft = new FadeTransition(Duration.millis(180), guidanceGrid);
            ft.setFromValue(0.35);
            ft.setToValue(1.0);
            ft.play();
        };

        for (String catName : guides.keySet()) {
            Button b = new Button(catName);
            b.setPrefHeight(36);
            b.setMinWidth(Region.USE_PREF_SIZE);
            b.setMaxWidth(Region.USE_PREF_SIZE);
            b.setFocusTraversable(false);
            attachRescueHoverScale(b, 1.03);
            b.setOnAction(e -> selectCategory.accept(catName));
            chipButtons.put(catName, b);
            chips.getChildren().add(b);
        }

        // Initial selection
        selectCategory.accept("Fracture / Bleeding");

        Region divider = new Region();
        divider.setPrefHeight(1);
        divider.setMaxHeight(1);
        divider.setStyle("-fx-background-color:#E5F1E9;");

        Button docBtn = new Button("Contact a Veterinarian (Doctor Coordination)");
        docBtn.setPrefHeight(40);
        docBtn.setMinWidth(Region.USE_PREF_SIZE);
        docBtn.setMaxWidth(Region.USE_PREF_SIZE);
        String docNormal = "-fx-background-color:#0F4C5C;-fx-text-fill:#FFFFFF;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 24;-fx-cursor:hand;";
        String docHover = "-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 24;-fx-cursor:hand;";
        docBtn.setStyle(docNormal);
        docBtn.setEffect(new DropShadow(10, 0, 3, Color.rgb(15, 76, 92, 0.24)));
        docBtn.setOnMouseEntered(e -> docBtn.setStyle(docHover));
        docBtn.setOnMouseExited(e -> docBtn.setStyle(docNormal));
        attachRescueHoverScale(docBtn, 1.03);
        docBtn.setOnAction(e -> showPage("Doctor Coordination"));

        HBox docBtnRow = new HBox(docBtn);
        docBtnRow.setAlignment(Pos.CENTER_RIGHT);
        docBtnRow.setPadding(new Insets(4, 0, 0, 0));

        VBox guideCard = new VBox(16, catTitle, chips, divider, selectedHeading, guidanceGrid, docBtnRow);
        guideCard.setPadding(new Insets(20, 24, 20, 24));
        guideCard.setMaxWidth(Double.MAX_VALUE);
        guideCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        guideCard.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));

        page.getChildren().addAll(headerCard, guideCard);
        return page;
    }

    private HBox buildGuidanceSideCard(
            String titleText, String accentHex, String bgHex, String borderHex, VBox bulletsBox
    ) {
        Region strip = new Region();
        strip.setPrefWidth(5);
        strip.setMinWidth(5);
        strip.setMaxWidth(5);
        strip.setStyle("-fx-background-color:" + accentHex + ";-fx-background-radius:12 0 0 12;");

        Label heading = new Label(titleText);
        heading.setStyle("-fx-font-size:14.5px;-fx-font-weight:bold;-fx-text-fill:" + accentHex + ";");

        VBox inner = new VBox(12, heading, bulletsBox);
        inner.setPadding(new Insets(16, 18, 18, 18));
        HBox.setHgrow(inner, Priority.ALWAYS);

        HBox card = new HBox(strip, inner);
        card.setMaxWidth(Double.MAX_VALUE);
        card.setMaxHeight(Double.MAX_VALUE);
        card.setStyle("-fx-background-color:" + bgHex + ";-fx-border-color:" + borderHex
                + ";-fx-border-width:1.2;-fx-border-radius:14px;-fx-background-radius:14px;");
        return card;
    }

    private void populateGuidanceBullets(VBox container, String rawLines, String bulletColor) {
        container.getChildren().clear();
        if (rawLines == null || rawLines.isBlank()) return;
        for (String line : rawLines.split("\\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (trimmed.startsWith("•")) {
                trimmed = trimmed.substring(1).trim();
            }
            Label dot = new Label("•");
            dot.setStyle("-fx-font-size:15px;-fx-font-weight:bold;-fx-text-fill:" + bulletColor + ";");
            Label text = new Label(trimmed);
            text.setWrapText(true);
            text.setStyle("-fx-font-size:13px;-fx-text-fill:#26352E;");
            HBox.setHgrow(text, Priority.ALWAYS);
            HBox row = new HBox(8, dot, text);
            row.setAlignment(Pos.TOP_LEFT);
            container.getChildren().add(row);
        }
    }

    private void styleFirstAidChip(Button b, boolean selected) {
        if (selected) {
            b.setStyle("-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;"
                    + "-fx-border-color:#16815F;-fx-border-width:1.2;"
                    + "-fx-font-size:12.5px;-fx-font-weight:bold;-fx-padding:0 16;"
                    + "-fx-background-radius:999;-fx-border-radius:999;-fx-cursor:hand;");
            b.setEffect(new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.24)));
        } else {
            b.setStyle("-fx-background-color:#F3FAF5;-fx-text-fill:#26352E;"
                    + "-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                    + "-fx-font-size:12.5px;-fx-font-weight:bold;-fx-padding:0 16;"
                    + "-fx-background-radius:999;-fx-border-radius:999;-fx-cursor:hand;");
            b.setEffect(null);
        }
    }

    // ================= 7. NEARBY CLINICS (REAL OPENSTREETMAP DATA) =================

    private VBox clinicsPage() {
        VBox page = new VBox(18);
        page.setPadding(new Insets(22, 26, 26, 26));
        page.setFillWidth(true);
        page.setStyle("-fx-background-color:#F3FAF5;");

        // A. Clean Header Card (NO paw icon)
        Label heading = new Label("Nearby Veterinary Clinics");
        heading.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        heading.setWrapText(true);
        Label sub = new Label("Find real veterinary clinics near you live from OpenStreetMap.");
        sub.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");
        sub.setWrapText(true);
        VBox titleBlock = new VBox(5, heading, sub);
        titleBlock.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titleBlock, Priority.ALWAYS);

        HBox headerCard = new HBox(titleBlock);
        headerCard.setAlignment(Pos.CENTER_LEFT);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        headerCard.setMaxWidth(Double.MAX_VALUE);
        headerCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        headerCard.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08)));

        // B. Modern Search Card
        Label searchTitle = new Label("Find Real Veterinary Clinics");
        searchTitle.setStyle("-fx-font-size:17.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        TextField areaInput = new TextField();
        areaInput.setPromptText("Enter city, area, or pincode...");
        areaInput.setPrefHeight(40);
        areaInput.setMaxWidth(Double.MAX_VALUE);
        String tfNormal = "-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:10;-fx-background-radius:10;-fx-padding:0 14;"
                + "-fx-font-size:13px;-fx-text-fill:#26352E;";
        String tfFocus = "-fx-background-color:#FFFFFF;-fx-border-color:#16815F;-fx-border-width:1.5;"
                + "-fx-border-radius:10;-fx-background-radius:10;-fx-padding:0 14;"
                + "-fx-font-size:13px;-fx-text-fill:#26352E;";
        areaInput.setStyle(tfNormal);
        areaInput.focusedProperty().addListener((o, ov, focused) ->
                areaInput.setStyle(focused ? tfFocus : tfNormal));

        Button searchBtn = new Button("Search Clinics");
        searchBtn.setPrefHeight(40);
        searchBtn.setMinWidth(Region.USE_PREF_SIZE);
        searchBtn.setMaxWidth(Region.USE_PREF_SIZE);
        String sNormal = "-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 20;-fx-cursor:hand;";
        String sHover = "-fx-background-color:#10543F;-fx-text-fill:#FFFFFF;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 20;-fx-cursor:hand;";
        searchBtn.setStyle(sNormal);
        searchBtn.setEffect(new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.22)));
        searchBtn.setOnMouseEntered(e -> searchBtn.setStyle(sHover));
        searchBtn.setOnMouseExited(e -> searchBtn.setStyle(sNormal));
        attachRescueHoverScale(searchBtn, 1.03);

        Button myLocBtn = new Button("⌖  Use My Location");
        myLocBtn.setPrefHeight(40);
        myLocBtn.setMinWidth(Region.USE_PREF_SIZE);
        myLocBtn.setMaxWidth(Region.USE_PREF_SIZE);
        String lNormal = "-fx-background-color:#0F4C5C;-fx-text-fill:#FFFFFF;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 18;-fx-cursor:hand;";
        String lHover = "-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 18;-fx-cursor:hand;";
        myLocBtn.setStyle(lNormal);
        myLocBtn.setEffect(new DropShadow(10, 0, 3, Color.rgb(15, 76, 92, 0.22)));
        myLocBtn.setOnMouseEntered(e -> myLocBtn.setStyle(lHover));
        myLocBtn.setOnMouseExited(e -> myLocBtn.setStyle(lNormal));
        attachRescueHoverScale(myLocBtn, 1.03);

        Label statusLabel = new Label("Enter a city or area, or click 'Use My Location' to find real veterinary clinics within 8 km.");
        statusLabel.setWrapText(true);
        statusLabel.setStyle("-fx-font-size:12.5px;-fx-text-fill:#718078;-fx-font-weight:bold;");

        VBox resultsBox = new VBox(12);
        resultsBox.getChildren().add(buildClinicsEmptyState());

        searchBtn.setOnAction(e -> {
            String q = areaInput.getText();
            statusLabel.setText("Searching OpenStreetMap for veterinary clinics near \"" + q + "\"...");
            resultsBox.getChildren().clear();
            clinicDao.searchByArea(q).whenComplete((clinics, err) -> Platform.runLater(() -> {
                if (err != null) {
                    statusLabel.setText("Search error: " + FirebaseAuthService.extractUserMessage(err));
                    return;
                }
                renderClinics(clinics, resultsBox, statusLabel, q);
            }));
        });
        areaInput.setOnAction(e -> searchBtn.fire());

        myLocBtn.setOnAction(e -> {
            statusLabel.setText("Detecting device location...");
            resultsBox.getChildren().clear();
            locationController.detectCurrentLocation().whenComplete((res, err) -> Platform.runLater(() -> {
                if (err != null || !res.success()) {
                    String msg = res != null ? res.message() : "Location unavailable. Please search manually by city/area.";
                    statusLabel.setText(msg);
                    return;
                }
                double lat = res.locationInfo().getLatitude();
                double lon = res.locationInfo().getLongitude();
                String place = res.locationInfo().getFormattedAddress();
                areaInput.setText(place);
                statusLabel.setText("Found location (" + place + "). Searching nearby clinics...");
                clinicDao.searchNearCoordinates(lat, lon).whenComplete((clinics, cErr) -> Platform.runLater(() -> {
                    if (cErr != null) {
                        statusLabel.setText("Clinic search failed: " + FirebaseAuthService.extractUserMessage(cErr));
                        return;
                    }
                    renderClinics(clinics, resultsBox, statusLabel, place);
                }));
            }));
        });

        HBox controls = new HBox(10, areaInput, searchBtn, myLocBtn);
        HBox.setHgrow(areaInput, Priority.ALWAYS);
        controls.setAlignment(Pos.CENTER_LEFT);

        VBox cardBox = new VBox(14, searchTitle, controls, statusLabel, resultsBox);
        cardBox.setPadding(new Insets(20, 22, 20, 22));
        cardBox.setMaxWidth(Double.MAX_VALUE);
        cardBox.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        cardBox.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));

        page.getChildren().addAll(headerCard, cardBox);
        return page;
    }

    private VBox buildClinicsEmptyState() {
        Label icon = new Label("⌖");
        icon.setStyle("-fx-font-size:26px;-fx-text-fill:#16815F;-fx-font-weight:bold;");
        StackPane circle = new StackPane(icon);
        circle.setPrefSize(56, 56);
        circle.setMinSize(56, 56);
        circle.setMaxSize(56, 56);
        circle.setStyle("-fx-background-color:#E5F4E9;-fx-background-radius:999;");

        Label title = new Label("Find veterinary clinics near you");
        title.setStyle("-fx-font-size:16px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        Label sub = new Label("Search by city, area, or pincode, or use your current location to discover nearby veterinary clinics.");
        sub.setWrapText(true);
        sub.setMaxWidth(480);
        sub.setAlignment(Pos.CENTER);
        sub.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;-fx-text-alignment:center;");

        VBox box = new VBox(10, circle, title, sub);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(34, 24, 34, 24));
        box.setMaxWidth(Double.MAX_VALUE);
        box.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-width:1.1;"
                + "-fx-border-style:dashed;-fx-border-radius:14px;-fx-background-radius:14px;");
        return box;
    }

    private void renderClinics(List<ClinicInfo> clinics, VBox resultsBox, Label statusLabel, String areaLabel) {
        resultsBox.getChildren().clear();
        if (clinics == null || clinics.isEmpty()) {
            statusLabel.setText("No veterinary clinics listed in OpenStreetMap within 8 km of \"" + areaLabel + "\".");
            return;
        }
        statusLabel.setText("Found " + clinics.size() + " real veterinary clinic(s) near \"" + areaLabel + "\".");
        for (ClinicInfo c : clinics) {
            Label name = new Label(safeStr(c.name()));
            name.setWrapText(true);
            name.setStyle("-fx-font-size:15.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

            Label addr = new Label(safeStr(c.address()));
            addr.setWrapText(true);
            addr.setStyle("-fx-font-size:12.5px;-fx-text-fill:#26352E;");

            VBox infoCol = new VBox(4, name, addr);
            String ph = safeStr(c.phone());
            if (!ph.isBlank() && !"N/A".equalsIgnoreCase(ph) && !"Not listed".equalsIgnoreCase(ph)) {
                Label phone = new Label("Phone: " + ph);
                phone.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#718078;");
                infoCol.getChildren().add(phone);
            }
            HBox.setHgrow(infoCol, Priority.ALWAYS);

            Button dirBtn = new Button("🗺  Open Directions");
            dirBtn.setPrefHeight(34);
            dirBtn.setMinWidth(Region.USE_PREF_SIZE);
            dirBtn.setMaxWidth(Region.USE_PREF_SIZE);
            String dNormal = "-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;-fx-font-size:12px;"
                    + "-fx-font-weight:bold;-fx-background-radius:9px;-fx-padding:0 14;-fx-cursor:hand;";
            String dHover = "-fx-background-color:#10543F;-fx-text-fill:#FFFFFF;-fx-font-size:12px;"
                    + "-fx-font-weight:bold;-fx-background-radius:9px;-fx-padding:0 14;-fx-cursor:hand;";
            dirBtn.setStyle(dNormal);
            dirBtn.setOnMouseEntered(e -> dirBtn.setStyle(dHover));
            dirBtn.setOnMouseExited(e -> dirBtn.setStyle(dNormal));
            attachRescueHoverScale(dirBtn, 1.03);
            dirBtn.setOnAction(e -> openExternalUrl(c.directionsUrl()));

            HBox item = new HBox(16, infoCol, dirBtn);
            item.setAlignment(Pos.CENTER_LEFT);
            item.setPadding(new Insets(14, 18, 14, 18));
            String normalStyle = "-fx-background-color:#FFFFFF;-fx-background-radius:14px;"
                    + "-fx-border-color:#D4E9DC;-fx-border-width:1.2;-fx-border-radius:14px;";
            String hoverStyle = "-fx-background-color:#F3FAF5;-fx-background-radius:14px;"
                    + "-fx-border-color:#16815F;-fx-border-width:1.3;-fx-border-radius:14px;";
            DropShadow normalShadow = new DropShadow(10, 0, 2, Color.rgb(16, 84, 63, 0.06));
            DropShadow hoverShadow = new DropShadow(16, 0, 4, Color.rgb(16, 84, 63, 0.13));
            item.setStyle(normalStyle);
            item.setEffect(normalShadow);
            item.setOnMouseEntered(e -> { item.setStyle(hoverStyle); item.setEffect(hoverShadow); });
            item.setOnMouseExited(e -> { item.setStyle(normalStyle); item.setEffect(normalShadow); });

            resultsBox.getChildren().add(item);
        }
    }

    // ================= 8. SETTINGS (REAL FIRESTORE PROFILE + PREFS) =================

    private VBox settingsPage() {
        VBox page = new VBox(18);
        page.setPadding(new Insets(22, 26, 26, 26));
        page.setFillWidth(true);
        page.setStyle("-fx-background-color:#F3FAF5;");

        // A. Clean Header Card (NO paw icon)
        Label heading = new Label("Settings");
        heading.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        Label sub = new Label("View and update your Rescue Team profile and preferences.");
        sub.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");
        sub.setWrapText(true);
        VBox titleBlock = new VBox(5, heading, sub);
        titleBlock.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titleBlock, Priority.ALWAYS);

        HBox headerCard = new HBox(titleBlock);
        headerCard.setAlignment(Pos.CENTER_LEFT);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        headerCard.setMaxWidth(Double.MAX_VALUE);
        headerCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        headerCard.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08)));

        SessionManager session = SessionManager.getInstance();
        UserProfile profile = session.getCurrentProfile();
        Preferences prefs = Preferences.userNodeForPackage(resMain.class);

        // B. Account Information Strip
        String emailText = safeStr(session.getEmail());
        String roleText = safeStr(session.getRole()).isBlank() ? "RESCUE" : safeStr(session.getRole()).toUpperCase(Locale.ROOT);
        String uidText = safeStr(session.getCurrentUser());

        Label emailLbl = new Label("Email: " + (emailText.isBlank() ? "—" : emailText));
        emailLbl.setStyle("-fx-font-size:12.5px;-fx-text-fill:#26352E;-fx-font-weight:bold;");
        Label uidLbl = new Label("UID: " + (uidText.isBlank() ? "—" : uidText));
        uidLbl.setStyle("-fx-font-size:12px;-fx-text-fill:#718078;");
        VBox accountMeta = new VBox(2, emailLbl, uidLbl);

        Label roleBadge = new Label("ROLE: " + roleText);
        roleBadge.setStyle("-fx-background-color:#0F4C5C;-fx-text-fill:#FFFFFF;-fx-font-size:11px;"
                + "-fx-font-weight:bold;-fx-padding:5 13;-fx-background-radius:999;");

        Region stripSpacer = new Region();
        HBox.setHgrow(stripSpacer, Priority.ALWAYS);
        HBox accountStrip = new HBox(12, accountMeta, stripSpacer, roleBadge);
        accountStrip.setAlignment(Pos.CENTER_LEFT);
        accountStrip.setPadding(new Insets(12, 16, 12, 16));
        accountStrip.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;"
                + "-fx-border-width:1.1;-fx-border-radius:12px;-fx-background-radius:12px;");

        // C. Two-Column Profile Form Card
        Label formTitle = new Label("Rescue Team Profile & Preferences");
        formTitle.setStyle("-fx-font-size:17.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        TextField nameField = settingsStyledField("Full name");
        nameField.setText(profile != null ? safeStr(profile.getDisplayName()) : safeStr(session.getDisplayName()));

        TextField mobileField = settingsStyledField("Mobile number");
        mobileField.setText(profile != null ? safeStr(profile.getMobileNumber()) : "");

        TextField addressField = settingsStyledField("City / Base address");
        addressField.setText(profile != null ? safeStr(profile.getAddress()) : "");

        ComboBox<String> notifications = new ComboBox<>();
        notifications.getItems().addAll("Enabled", "Disabled");
        notifications.setValue(prefs.getBoolean(PREF_NOTIFICATIONS, true) ? "Enabled" : "Disabled");
        notifications.setPrefHeight(40);
        notifications.setMaxWidth(Double.MAX_VALUE);
        String notifNormal = "-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:10;-fx-background-radius:10;-fx-font-size:13px;";
        String notifFocus = "-fx-background-color:#FFFFFF;-fx-border-color:#16815F;-fx-border-width:1.5;"
                + "-fx-border-radius:10;-fx-background-radius:10;-fx-font-size:13px;";
        notifications.setStyle(notifNormal);
        notifications.focusedProperty().addListener((o, ov, isFocused) ->
                notifications.setStyle(isFocused ? notifFocus : notifNormal));

        GridPane formGrid = new GridPane();
        formGrid.setHgap(18);
        formGrid.setVgap(14);
        ColumnConstraints sc1 = new ColumnConstraints();
        sc1.setPercentWidth(50);
        sc1.setHgrow(Priority.ALWAYS);
        ColumnConstraints sc2 = new ColumnConstraints();
        sc2.setPercentWidth(50);
        sc2.setHgrow(Priority.ALWAYS);
        formGrid.getColumnConstraints().addAll(sc1, sc2);

        // ROW 1: Full Name / Team Name | Mobile Number
        formGrid.add(coordFieldBox("Full Name / Team Name", nameField), 0, 0);
        formGrid.add(coordFieldBox("Mobile Number", mobileField), 1, 0);

        // ROW 2: City / Address | Desktop Notifications
        formGrid.add(coordFieldBox("City / Address", addressField), 0, 1);
        formGrid.add(coordFieldBox("Desktop Notifications", notifications), 1, 1);

        Label feedback = new Label("");
        feedback.setWrapText(true);
        feedback.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        // E. Save Profile & Preferences Button
        Button saveBtn = new Button("Save Profile & Preferences");
        saveBtn.setPrefHeight(40);
        saveBtn.setMinWidth(Region.USE_PREF_SIZE);
        saveBtn.setMaxWidth(Region.USE_PREF_SIZE);
        String saveNormal = "-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 22;-fx-cursor:hand;";
        String saveHover = "-fx-background-color:#10543F;-fx-text-fill:#FFFFFF;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 22;-fx-cursor:hand;";
        saveBtn.setStyle(saveNormal);
        saveBtn.setEffect(new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.22)));
        saveBtn.setOnMouseEntered(e -> saveBtn.setStyle(saveHover));
        saveBtn.setOnMouseExited(e -> saveBtn.setStyle(saveNormal));
        attachRescueHoverScale(saveBtn, 1.03);

        saveBtn.setOnAction(e -> {
            String fullName = nameField.getText();
            if (isBlank(fullName)) {
                alert("Full name cannot be empty.");
                return;
            }
            saveBtn.setDisable(true);
            feedback.setText("Saving profile to Firebase...");
            prefs.putBoolean(PREF_NOTIFICATIONS, "Enabled".equals(notifications.getValue()));

            userService.updateUserProfile(
                    session.getCurrentUser(),
                    fullName.trim(),
                    mobileField.getText().trim(),
                    addressField.getText().trim(),
                    null,
                    session.getIdToken()
            ).whenComplete((updated, err) -> Platform.runLater(() -> {
                saveBtn.setDisable(false);
                if (err != null) {
                    feedback.setText("Save failed: " + FirebaseAuthService.extractUserMessage(err));
                    alert("Could not save profile: " + FirebaseAuthService.extractUserMessage(err));
                    return;
                }
                session.updateCurrentProfile(updated);
                feedback.setText("Profile saved to Firestore and local notification preference updated.");
                alert("Settings saved successfully!");
            }));
        });

        Region fbSpacer = new Region();
        HBox.setHgrow(fbSpacer, Priority.ALWAYS);
        HBox actionRow = new HBox(12, feedback, fbSpacer, saveBtn);
        actionRow.setAlignment(Pos.CENTER_LEFT);
        actionRow.setPadding(new Insets(4, 0, 0, 0));

        VBox form = new VBox(16, formTitle, accountStrip, formGrid, actionRow);
        form.setPadding(new Insets(20, 24, 22, 24));
        form.setMaxWidth(Double.MAX_VALUE);
        form.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        form.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));

        page.getChildren().addAll(headerCard, form);
        return page;
    }

    private TextField settingsStyledField(String hint) {
        TextField f = new TextField();
        f.setPromptText(hint);
        f.setPrefHeight(40);
        f.setMaxWidth(Double.MAX_VALUE);
        String normal = "-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:10;-fx-background-radius:10;-fx-padding:0 12;"
                + "-fx-font-size:13px;-fx-text-fill:#26352E;";
        String focused = "-fx-background-color:#FFFFFF;-fx-border-color:#16815F;-fx-border-width:1.5;"
                + "-fx-border-radius:10;-fx-background-radius:10;-fx-padding:0 12;"
                + "-fx-font-size:13px;-fx-text-fill:#26352E;";
        f.setStyle(normal);
        f.focusedProperty().addListener((o, ov, isFocused) ->
                f.setStyle(isFocused ? focused : normal));
        return f;
    }

    // ================= UI & DOMAIN HELPERS =================

    private VBox newPage(String title, String subtitle) {
        VBox page = new VBox(16);
        page.setPadding(new Insets(22));
        page.setFillWidth(true);
        page.setStyle("-fx-background-color:" + BG + ";");

        Label heading = new Label("🐾  " + title);
        heading.setFont(Font.font("Arial", 27));
        heading.setTextFill(Color.web(DARK));
        heading.setWrapText(true);

        Label sub = new Label(subtitle);
        sub.setFont(Font.font("Arial", 13));
        sub.setTextFill(Color.web("#668078"));
        sub.setWrapText(true);

        page.getChildren().addAll(heading, sub);
        return page;
    }

    private VBox card(String title) {
        VBox box = new VBox(12);
        box.setPadding(new Insets(18));
        box.setMaxWidth(Double.MAX_VALUE);
        box.setStyle("-fx-background-color:white;-fx-background-radius:14px;"
                + "-fx-border-color:#DCEAE5;-fx-border-radius:14px;");
        Label heading = new Label(title);
        heading.setFont(Font.font("Arial", 18));
        heading.setTextFill(Color.web(DARK));
        heading.setWrapText(true);
        box.getChildren().add(heading);
        return box;
    }

    private Label label(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Arial", 13));
        l.setStyle("-fx-font-weight:bold;-fx-text-fill:#245B4B;");
        return l;
    }

    private TextField field(String hint) {
        TextField f = new TextField();
        f.setPromptText(hint);
        f.setPrefHeight(40);
        f.setMaxWidth(Double.MAX_VALUE);
        f.setStyle("-fx-background-color:white;-fx-border-color:#DCEAE5;"
                + "-fx-border-radius:8px;-fx-background-radius:8px;-fx-padding:9px;");
        return f;
    }

    private Button actionButton(String text) {
        Button b = new Button(text);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setStyle("-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-background-radius:8px;-fx-padding:10px;-fx-cursor:hand;");
        return b;
    }

    private Button makeMiniBtn(String text, String colorHex) {
        Button b = new Button(text);
        b.setPrefHeight(29);
        b.setStyle("-fx-background-color:" + colorHex + ";-fx-text-fill:white;"
                + "-fx-font-size:11px;-fx-font-weight:bold;-fx-background-radius:8px;-fx-padding:0 10;-fx-cursor:hand;");
        attachRescueHoverScale(b, 1.03);
        return b;
    }

    private Label info(String text) {
        Label l = new Label(text);
        l.setWrapText(true);
        l.setTextFill(Color.web("#365D50"));
        l.setPadding(new Insets(4, 2, 4, 2));
        return l;
    }

    private void alert(String message) {
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setTitle("JeevMitra - Rescue Team");
        a.setHeaderText(null);
        a.setContentText(message);
        a.showAndWait();
    }

    private void openExternalUrl(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            } else {
                alert("Open this link in your browser:\n" + url);
            }
        } catch (Exception ex) {
            alert("Could not open browser. Link:\n" + url);
        }
    }

    private static boolean matchesAnimalCategory(RescueReport r, String keyword) {
        String hay = (safeStr(r.getInjuryType()) + " " + safeStr(r.getDescription())).toLowerCase(Locale.ROOT);
        if ("dog".equals(keyword)) {
            return hay.contains("dog") || hay.contains("puppy") || hay.contains("canine");
        }
        if ("cat".equals(keyword)) {
            return hay.contains("cat") || hay.contains("kitten") || hay.contains("feline");
        }
        return hay.contains(keyword);
    }

    public static String computePriority(RescueReport r) {
        String injury = safeStr(r.getInjuryType()).toLowerCase(Locale.ROOT);
        String desc = safeStr(r.getDescription()).toLowerCase(Locale.ROOT);
        String text = injury + " " + desc;
        if (text.contains("accident") || text.contains("hit") || text.contains("bleeding")
                || text.contains("fracture") || text.contains("poison") || text.contains("burn")) {
            return "Critical";
        }
        if (text.contains("trapped") || text.contains("stuck") || text.contains("unable")) {
            return "High";
        }
        return "Medium";
    }

    private static int priorityRank(RescueReport r) {
        return switch (computePriority(r)) {
            case "Critical" -> 0;
            case "High" -> 1;
            default -> 2;
        };
    }

    private static int statusRank(RescueReport r) {
        return switch (safeStr(r.getStatus())) {
            case RescueReport.STATUS_PENDING -> 0;
            case RescueReport.STATUS_ACCEPTED -> 1;
            case RescueReport.STATUS_IN_PROGRESS -> 2;
            case RescueReport.STATUS_RESCUED -> 3;
            default -> 4;
        };
    }

    private static String shortenUid(String uid, String myUid) {
        if (isBlank(uid)) return "Unassigned";
        if (myUid != null && myUid.equals(uid)) return "You (" + uid.substring(0, Math.min(6, uid.length())) + ")";
        return uid.length() > 10 ? uid.substring(0, 8) + "…" : uid;
    }

    private static String statusColor(String status) {
        return switch (status) {
            case RescueReport.STATUS_RESCUED -> "#16804A";
            case RescueReport.STATUS_IN_PROGRESS -> "#2563EB";
            case RescueReport.STATUS_ACCEPTED -> "#0F766E";
            case RescueReport.STATUS_REJECTED -> "#B91C1C";
            default -> "#B7791F";
        };
    }

    private static String formatDisplayTime(String iso) {
        if (iso == null || iso.isBlank()) return "-";
        try {
            return DISPLAY_DT.format(Instant.parse(iso));
        } catch (Exception ignored) {
            return iso.length() >= 10 ? iso.substring(0, 10) : iso;
        }
    }

    private static String safeStr(String s) {
        return s == null ? "" : s;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
