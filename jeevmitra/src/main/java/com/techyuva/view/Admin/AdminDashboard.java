package com.techyuva.view.Admin;

import com.techyuva.Services.ApprovalService;
import com.techyuva.Services.SessionManager;
import com.techyuva.controller.AppointmentController;
import com.techyuva.controller.rescuecontroller.RescueReportController;
import com.techyuva.dao.admindao.AdminDashboardDao;
import com.techyuva.model.Appointment;
import com.techyuva.model.rescuemodel.RescueReport;
import com.techyuva.view.Login.LoginPage;
import com.techyuva.view.Login.NavigationManager;

import javafx.application.Application;
import javafx.application.Platform;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.stage.Stage;

public class AdminDashboard extends Application {

        private Stage primaryStage;
        private BorderPane mainLayout;
        private ScrollPane contentScroll;
        private ReportsPage activeReportsPage;
        private LostFoundAdminPage activeLostFoundPage;
        private AdoptionAdminPage activeAdoptionAdminPage;

        private final AdminDashboardDao adminDao = new AdminDashboardDao();
        private final RescueReportController rescueReportController = new RescueReportController();
        private final AppointmentController appointmentController = new AppointmentController();
        private final ApprovalService approvalService = new ApprovalService();

        private final Label totalUsersValue = new Label("...");
        private final Label totalRescueValue = new Label("...");
        private final Label totalAppointmentsValue = new Label("...");
        private final Label pendingRequestsValue = new Label("...");
        private final Label syncInfoLabel = new Label("Loading live Firebase statistics...");
        private final VBox recentActivitiesBox = new VBox(10);
        private final AtomicBoolean refreshInFlight = new AtomicBoolean(false);
        private Button refreshStatsBtn;
        private static final DateTimeFormatter ACTIVITY_DATE_FMT =
                DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a").withZone(ZoneId.systemDefault());

        private final String green = "#075747";
        private final String darkGreen = "#034638";
        private final String background = "#F4F7FA";
        private final Map<String, HBox> navItems = new LinkedHashMap<>();
        private final Map<String, Label> navLabels = new LinkedHashMap<>();
        private String activeNavKey = "Admin";

        // @Override
        // public void start(Stage stage) {
        // primaryStage = stage;

        // mainLayout = new BorderPane();
        // mainLayout.setLeft(createSidebar());
        // mainLayout.setCenter(createDashboard());
        // mainLayout.setStyle("-fx-background-color: " + background + ";");

        // Scene scene = new Scene(mainLayout, 1400, 800);

        // primaryStage.setTitle("JeevMitra - Admin Dashboard");
        // primaryStage.setScene(scene);
        // primaryStage.setMaximized(true);
        // primaryStage.show();
        // }

        @Override
        public void start(Stage stage) {
                openDashboard(stage);
        }

        public void openDashboard() {
                // Use the existing application window
                openDashboard(LoginPage.primStage);
        }

        public void openDashboard(Stage stage) {

                primaryStage = stage;
                if (!ensureAuthenticated()) {
                        return;
                }

                mainLayout = new BorderPane();
                mainLayout.setLeft(createSidebar());

                contentScroll = new ScrollPane();
                contentScroll.setFitToWidth(true);
                contentScroll.setFitToHeight(false);
                contentScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
                contentScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
                contentScroll.setPannable(true);
                contentScroll.setMinWidth(0);
                contentScroll.setStyle(
                                "-fx-background: " + background + ";" +
                                                "-fx-background-color: " + background + ";" +
                                                "-fx-border-color: transparent;");
                mainLayout.setCenter(contentScroll);
                mainLayout.setStyle("-fx-background-color: " + background + ";");

                showPage("Admin");

                Scene scene = NavigationManager.createSizedScene(mainLayout);

                primaryStage.setTitle("JeevMitra - Admin Dashboard");
                primaryStage.setScene(scene);
                NavigationManager.fitStageToScreen(primaryStage);
                primaryStage.setOnCloseRequest(e -> stopActivePollers());
                primaryStage.show();
        }

        private boolean ensureAuthenticated() {
                if (SessionManager.getInstance().isAuthenticated()) {
                        return true;
                }
                RescueReportController.logoutToLogin(primaryStage, this::stopActivePollers);
                return false;
        }

        private void stopActivePollers() {
                if (activeReportsPage != null) {
                        activeReportsPage.stopAutoRefresh();
                        activeReportsPage = null;
                }
                if (activeLostFoundPage != null) {
                        activeLostFoundPage.stopAutoRefresh();
                        activeLostFoundPage = null;
                }
                if (activeAdoptionAdminPage != null) {
                        activeAdoptionAdminPage.stopAutoRefresh();
                        activeAdoptionAdminPage = null;
                }
        }

        private VBox createSidebar() {
                VBox sidebar = new VBox(3);
                sidebar.setPadding(new Insets(10, 12, 10, 12));
                sidebar.setPrefWidth(215);
                sidebar.setMinWidth(215);
                sidebar.setMaxWidth(215);
                sidebar.setFillWidth(true);
                sidebar.setStyle("-fx-background-color: " + green + ";");

                // Top centered branding section: JeevMitra -> ADMIN PANEL -> 56x56 Avatar -> Admin badge
                VBox adminSidebarHeader = new VBox();
                adminSidebarHeader.setAlignment(Pos.CENTER);
                adminSidebarHeader.setMaxWidth(Double.MAX_VALUE);
                adminSidebarHeader.setSpacing(5);
                adminSidebarHeader.setPadding(new Insets(2, 0, 2, 0));

                Label appName = new Label("JeevMitra");
                appName.setMaxWidth(Double.MAX_VALUE);
                appName.setAlignment(Pos.CENTER);
                appName.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:#FFFFFF;");

                Label adminLabel = new Label("ADMIN PANEL");
                adminLabel.setMaxWidth(Double.MAX_VALUE);
                adminLabel.setAlignment(Pos.CENTER);
                adminLabel.setStyle("-fx-font-size:10px;-fx-font-weight:bold;-fx-text-fill:#C8E8DF;");

                StackPane avatarPane = buildAdminSidebarAvatar();

                Label adminBadge = new Label("Admin");
                adminBadge.setAlignment(Pos.CENTER);
                adminBadge.setStyle("-fx-background-color:rgba(255,255,255,0.16);"
                                + "-fx-text-fill:#FFFFFF;"
                                + "-fx-border-color:rgba(255,255,255,0.38);-fx-border-width:1;"
                                + "-fx-font-size:11px;-fx-font-weight:bold;-fx-padding:3 14;"
                                + "-fx-background-radius:999;-fx-border-radius:999;");

                adminSidebarHeader.getChildren().addAll(appName, adminLabel, avatarPane, adminBadge);
                VBox.setVgrow(adminSidebarHeader, Priority.NEVER);

                // Subtle divider + compact spacing before nav items
                Region topGap = new Region();
                topGap.setPrefHeight(3);
                topGap.setMinHeight(3);

                Region divider = new Region();
                divider.setPrefHeight(1);
                divider.setMinHeight(1);
                divider.setMaxHeight(1);
                divider.setMaxWidth(Double.MAX_VALUE);
                divider.setStyle("-fx-background-color:rgba(255,255,255,0.18);");

                Region menuTopSpacer = new Region();
                menuTopSpacer.setPrefHeight(4);
                menuTopSpacer.setMinHeight(4);

                navItems.clear();
                navLabels.clear();

                VBox menuList = new VBox(2,
                                menuItem("Admin", "/assets/imagaes/Admin.jpeg"),
                                menuItem("Users", "/assets/imagaes/Users.jpeg"),
                                menuItem("Veterinarians", "/assets/imagaes/Veterian.jpeg"),
                                menuItem("Appointments", "/assets/imagaes/MedicalReports.jpeg"),
                                menuItem("RescueReports", "/assets/imagaes/Reports.jpeg"),
                                menuItem("Adoption", "/assets/imagaes/Reports.jpeg"),
                                menuItem("Lost & Found", "/assets/imagaes/Reports.jpeg"),
                                menuItem("Medical Reports", "/assets/imagaes/MedicalReports.jpeg"),
                                menuItem("Complaints", "/assets/imagaes/Complaint.jpeg"),
                                menuItem("Settings", "/assets/imagaes/Settings.jpeg"));
                menuList.setFillWidth(true);
                updateActiveNav(activeNavKey);

                Region bottomSpacer = new Region();
                VBox.setVgrow(bottomSpacer, Priority.ALWAYS);

                // Logout button anchored neatly at bottom (no ScrollPane / no scrollbar line)
                Button logoutBtn = new Button("⎋   Logout");
                logoutBtn.setMaxWidth(Double.MAX_VALUE);
                logoutBtn.setPrefHeight(36);
                logoutBtn.setMinHeight(36);
                logoutBtn.setAlignment(Pos.CENTER_LEFT);
                logoutBtn.setCursor(Cursor.HAND);
                String logoutNormal = "-fx-background-color:#B93838;-fx-text-fill:#FFFFFF;"
                                + "-fx-font-size:12.5px;-fx-font-weight:bold;"
                                + "-fx-background-radius:9px;-fx-padding:6px 12px;-fx-cursor:hand;";
                String logoutHover = "-fx-background-color:#9F2E2E;-fx-text-fill:#FFFFFF;"
                                + "-fx-font-size:12.5px;-fx-font-weight:bold;"
                                + "-fx-background-radius:9px;-fx-padding:6px 12px;-fx-cursor:hand;";
                logoutBtn.setStyle(logoutNormal);
                logoutBtn.setEffect(new DropShadow(10, 0, 2, Color.rgb(0, 0, 0, 0.24)));
                logoutBtn.setOnMouseEntered(e -> logoutBtn.setStyle(logoutHover));
                logoutBtn.setOnMouseExited(e -> logoutBtn.setStyle(logoutNormal));
                AdminUiStyle.attachHoverScale(logoutBtn, 1.025);
                logoutBtn.setOnAction(e -> logout());

                sidebar.getChildren().addAll(
                                adminSidebarHeader, topGap, divider, menuTopSpacer,
                                menuList, bottomSpacer, logoutBtn);
                return sidebar;
        }

        private StackPane buildAdminSidebarAvatar() {
                StackPane container = new StackPane();
                container.setPrefSize(56, 56);
                container.setMinSize(56, 56);
                container.setMaxSize(56, 56);
                container.setAlignment(Pos.CENTER);

                Circle borderRing = new Circle(28);
                borderRing.setFill(Color.TRANSPARENT);
                borderRing.setStroke(Color.WHITE);
                borderRing.setStrokeWidth(2);

                Image img = loadFirstResourceImage(
                                "/images/admin.png",
                                "/images/admin.jpg",
                                "/images/logo.png",
                                "/assets/imagaes/Admin.jpeg");
                if (img != null) {
                        ImageView avatarView = new ImageView(img);
                        avatarView.setFitWidth(56);
                        avatarView.setFitHeight(56);
                        avatarView.setPreserveRatio(false);
                        avatarView.setSmooth(true);
                        double iw = img.getWidth();
                        double ih = img.getHeight();
                        if (iw > 0 && ih > 0) {
                                double side = Math.min(iw, ih);
                                avatarView.setViewport(new Rectangle2D((iw - side) / 2.0, (ih - side) / 2.0, side, side));
                        }
                        avatarView.setClip(new Circle(28, 28, 28));
                        container.getChildren().addAll(avatarView, borderRing);
                } else {
                        Circle bg = new Circle(28, Color.web(darkGreen));
                        bg.setStroke(Color.WHITE);
                        bg.setStrokeWidth(2);
                        Label initials = new Label("A");
                        initials.setStyle("-fx-text-fill:#FFFFFF;-fx-font-size:20px;-fx-font-weight:bold;");
                        container.getChildren().addAll(bg, initials);
                }

                AdminUiStyle.attachHoverScale(container, 1.04);
                container.addEventHandler(MouseEvent.MOUSE_ENTERED,
                                e -> borderRing.setStroke(Color.web("#C8E8DF")));
                container.addEventHandler(MouseEvent.MOUSE_EXITED,
                                e -> borderRing.setStroke(Color.WHITE));
                return container;
        }

        private Image loadFirstResourceImage(String... resourcePaths) {
                for (String path : resourcePaths) {
                        Image img = loadClasspathImage(path);
                        if (img != null) return img;
                }
                return null;
        }

        private Image loadClasspathImage(String resourcePath) {
                try (java.io.InputStream is = getClass().getResourceAsStream(resourcePath)) {
                        if (is != null) {
                                Image img = new Image(is);
                                if (!img.isError()) return img;
                        }
                } catch (Exception ignored) { }
                return null;
        }

        private HBox menuItem(String name, String imagePath) {
                ImageView imageView = loadImage(imagePath, 18, 18);
                Rectangle clip = new Rectangle(18, 18);
                clip.setArcWidth(5);
                clip.setArcHeight(5);
                imageView.setClip(clip);

                String displayName = name.equals("RescueReports")
                                ? "Rescue Reports"
                                : name;

                Label label = new Label(displayName);
                label.setStyle("-fx-text-fill:#FFFFFF;-fx-font-size:12.5px;-fx-font-weight:normal;");

                HBox item = new HBox(9, imageView, label);
                item.setAlignment(Pos.CENTER_LEFT);
                item.setPrefHeight(32);
                item.setMinHeight(32);
                item.setPadding(new Insets(6, 12, 6, 12));
                item.setMaxWidth(Double.MAX_VALUE);
                item.setCursor(Cursor.HAND);
                styleNavItem(item, label, false);

                item.setOnMouseEntered(e -> {
                        if (!name.equals(activeNavKey)) {
                                item.setStyle("-fx-background-color:rgba(255,255,255,0.12);"
                                                + "-fx-background-radius:9;-fx-cursor:hand;");
                        }
                });

                item.setOnMouseExited(e -> styleNavItem(item, label, name.equals(activeNavKey)));

                item.setOnMouseClicked(e -> {
                        if (name.equals("Logout")) {
                                logout();
                        } else {
                                showPage(name);
                        }
                });

                navItems.put(name, item);
                navLabels.put(name, label);
                return item;
        }

        private void styleNavItem(HBox item, Label label, boolean active) {
                if (active) {
                        item.setStyle("-fx-background-color:rgba(255,255,255,0.22);-fx-background-radius:9;-fx-cursor:hand;");
                        item.setEffect(new DropShadow(8, 0, 2, Color.rgb(0, 0, 0, 0.18)));
                        label.setStyle("-fx-text-fill:#FFFFFF;-fx-font-size:13px;-fx-font-weight:bold;");
                } else {
                        item.setStyle("-fx-background-color:transparent;-fx-background-radius:9;-fx-cursor:hand;");
                        item.setEffect(null);
                        label.setStyle("-fx-text-fill:#FFFFFF;-fx-font-size:13px;-fx-font-weight:normal;");
                }
        }

        private void updateActiveNav(String pageName) {
                String key = "Reports".equals(pageName) ? "RescueReports" : pageName;
                activeNavKey = navItems.containsKey(key) ? key : "Admin";
                for (Map.Entry<String, HBox> entry : navItems.entrySet()) {
                        String k = entry.getKey();
                        styleNavItem(entry.getValue(), navLabels.get(k), k.equals(activeNavKey));
                }
        }

        private void showPage(String pageName) {
                if (!ensureAuthenticated()) {
                        return;
                }
                stopActivePollers();
                javafx.scene.Node pageContent;
                switch (pageName) {
                        case "Admin":
                                pageContent = createDashboard();
                                break;

                        case "Users":
                                pageContent = new UsersPage(() -> showPage("Admin"));
                                break;

                        case "Veterinarians":
                                pageContent = new VeterinariansPage(() -> showPage("Admin"));
                                break;

                        case "Appointments":
                                pageContent = new AppointmentsAdminPage(() -> showPage("Admin"));
                                break;

                        case "Reports":
                        case "RescueReports":
                                activeReportsPage = new ReportsPage(() -> showPage("Admin"));
                                pageContent = activeReportsPage;
                                break;

                        case "Lost & Found":
                                activeLostFoundPage = new LostFoundAdminPage(() -> showPage("Admin"));
                                pageContent = activeLostFoundPage;
                                break;

                        case "Adoption":
                                activeAdoptionAdminPage = new AdoptionAdminPage(() -> showPage("Admin"));
                                pageContent = activeAdoptionAdminPage;
                                break;

                        case "Medical Reports":
                                pageContent = new MedicalReportsPage(() -> showPage("Admin"));
                                break;

                        case "Complaints":
                                pageContent = new ComplaintsPage(() -> showPage("Admin"));
                                break;

                        case "Settings":
                                pageContent = new SettingsPage(() -> showPage("Admin"));
                                break;

                        default:
                                pageContent = createDashboard();
                                break;
                }
                contentScroll.setContent(pageContent);
                contentScroll.setVvalue(0);
                contentScroll.setHvalue(0);
                updateActiveNav(pageName);
        }

        private VBox createDashboard() {
                VBox dashboard = new VBox(16);
                dashboard.setPadding(new Insets(22, 26, 26, 26));
                dashboard.setMinWidth(0);
                dashboard.setMaxWidth(Double.MAX_VALUE);
                dashboard.setStyle("-fx-background-color: " + AdminUiStyle.LIGHT_BG + ";");

                Label heading = new Label("Admin Dashboard");
                heading.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");

                Label subtitle = new Label("Welcome to JeevMitra Animal Welfare Management System");
                subtitle.setStyle("-fx-font-size:13px;-fx-text-fill:" + AdminUiStyle.MUTED_TEXT + ";");

                VBox headingBox = new VBox(4, heading, subtitle);
                HBox.setHgrow(headingBox, Priority.ALWAYS);

                refreshStatsBtn = new Button("↻  Refresh Stats");
                AdminUiStyle.stylePrimaryButton(refreshStatsBtn, AdminUiStyle.PRIMARY_TEAL, AdminUiStyle.DEEP_TEAL);
                refreshStatsBtn.setOnAction(e -> refreshDashboardStats());

                HBox headerCard = new HBox(16, headingBox, refreshStatsBtn);
                headerCard.setAlignment(Pos.CENTER_LEFT);
                headerCard.setPadding(new Insets(18, 22, 18, 22));
                AdminUiStyle.styleWhiteCard(headerCard);

                // 4 equal-width modern statistic cards with colored top accent bars
                GridPane stats = new GridPane();
                stats.setHgap(14);
                stats.setVgap(12);
                stats.setMaxWidth(Double.MAX_VALUE);
                for (int i = 0; i < 4; i++) {
                        ColumnConstraints cc = new ColumnConstraints();
                        cc.setPercentWidth(25);
                        cc.setHgrow(Priority.ALWAYS);
                        stats.getColumnConstraints().add(cc);
                }
                VBox cUsers = AdminUiStyle.statCard("Total Users", totalUsersValue, "#0F766E", () -> showPage("Users"));
                VBox cRescue = AdminUiStyle.statCard("Total Rescue Cases", totalRescueValue, "#2563EB", () -> showPage("RescueReports"));
                VBox cApts = AdminUiStyle.statCard("Total Appointments", totalAppointmentsValue, "#6366F1", () -> showPage("Appointments"));
                VBox cPending = AdminUiStyle.statCard("Pending Requests", pendingRequestsValue, "#F59E0B", () -> showPage("RescueReports"));
                stats.add(cUsers, 0, 0);
                stats.add(cRescue, 1, 0);
                stats.add(cApts, 2, 0);
                stats.add(cPending, 3, 0);
                GridPane.setHgrow(cUsers, Priority.ALWAYS);
                GridPane.setHgrow(cRescue, Priority.ALWAYS);
                GridPane.setHgrow(cApts, Priority.ALWAYS);
                GridPane.setHgrow(cPending, Priority.ALWAYS);

                syncInfoLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.MUTED_TEXT + ";");
                HBox syncBar = new HBox(10, syncInfoLabel);
                syncBar.setAlignment(Pos.CENTER_LEFT);
                syncBar.setPadding(new Insets(0, 2, 0, 2));

                Label recentTitle = new Label("Recent Activities & Requests");
                recentTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");

                Button viewAllBtn = new Button("View All →");
                AdminUiStyle.stylePrimaryButton(viewAllBtn, AdminUiStyle.PRIMARY_TEAL, AdminUiStyle.DEEP_TEAL);
                viewAllBtn.setPrefHeight(34);
                viewAllBtn.setOnAction(e -> showPage("RescueReports"));

                Region recSpacer = new Region();
                HBox.setHgrow(recSpacer, Priority.ALWAYS);
                HBox recentHeader = new HBox(10, recentTitle, recSpacer, viewAllBtn);
                recentHeader.setAlignment(Pos.CENTER_LEFT);

                if (recentActivitiesBox.getChildren().isEmpty()) {
                        recentActivitiesBox.getChildren().add(new Label("Loading recent Firebase activities..."));
                }

                VBox recentCard = new VBox(12, recentHeader, recentActivitiesBox);
                recentCard.setMinWidth(0);
                recentCard.setPadding(new Insets(18, 20, 18, 20));
                AdminUiStyle.styleWhiteCard(recentCard);

                Label quickTitle = new Label("Quick Actions");
                quickTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");

                HBox quickActions = new HBox(
                                10,
                                quickAction("Manage Users", "Users"),
                                quickAction("Rescue Reports", "RescueReports"),
                                quickAction("Appointments", "Appointments"),
                                quickAction("Lost & Found", "Lost & Found"),
                                quickAction("Veterinarians", "Veterinarians"),
                                quickAction("Complaints", "Complaints"));

                VBox quickBox = new VBox(12, quickTitle, quickActions);
                quickBox.setMinWidth(0);
                quickBox.setPadding(new Insets(18, 20, 18, 20));
                AdminUiStyle.styleWhiteCard(quickBox);

                dashboard.getChildren().addAll(
                                headerCard, syncBar, stats, recentCard, quickBox);

                refreshDashboardStats();
                return dashboard;
        }

        private record ActivityItem(String sortKey, String id, String title, String status, String dateLabel, String details, String targetPage) {}

        private void refreshDashboardStats() {
                String token = SessionManager.getInstance().getIdToken();
                if (token == null || token.isBlank()) return;
                if (!refreshInFlight.compareAndSet(false, true)) {
                        return;
                }
                if (refreshStatsBtn != null) {
                        refreshStatsBtn.setDisable(true);
                        refreshStatsBtn.setText("Refreshing...");
                }
                syncInfoLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #64748B;");
                syncInfoLabel.setText("Refreshing live statistics from Firebase...");

                final int[] pendingCount = { 0, 0, 0, 0 };
                final AtomicInteger remaining = new AtomicInteger(5);
                final AtomicInteger errors = new AtomicInteger(0);
                final java.util.List<ActivityItem> items = java.util.Collections.synchronizedList(new java.util.ArrayList<>());

                Runnable checkDone = () -> {
                        if (remaining.decrementAndGet() == 0) {
                                Platform.runLater(() -> {
                                        refreshInFlight.set(false);
                                        if (refreshStatsBtn != null) {
                                                refreshStatsBtn.setDisable(false);
                                                refreshStatsBtn.setText("↻ Refresh Stats");
                                        }
                                        renderRecentActivities(items);
                                        if (errors.get() > 0) {
                                                syncInfoLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #B45309;");
                                                syncInfoLabel.setText("Partially synced (" + errors.get()
                                                                + " source(s) restricted — verify published firestore.rules).");
                                        } else {
                                                syncInfoLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold; -fx-text-fill: #15803D;");
                                                syncInfoLabel.setText("Live Firebase statistics updated at "
                                                                + ACTIVITY_DATE_FMT.format(Instant.now()));
                                        }
                                });
                        }
                };

                adminDao.fetchAllUsers(token).whenComplete((users, err) -> {
                        Platform.runLater(() -> {
                                if (err != null) {
                                        totalUsersValue.setText("—");
                                        errors.incrementAndGet();
                                } else {
                                        totalUsersValue.setText(String.valueOf(users.size()));
                                }
                        });
                        checkDone.run();
                });

                rescueReportController.loadAllReports().whenComplete((reports, err) -> {
                        Platform.runLater(() -> {
                                if (err != null) {
                                        totalRescueValue.setText("—");
                                        errors.incrementAndGet();
                                } else {
                                        totalRescueValue.setText(String.valueOf(reports.size()));
                                        pendingCount[0] = (int) reports.stream()
                                                        .filter(r -> RescueReport.STATUS_PENDING.equals(r.getStatus())).count();
                                        updatePendingTotal(pendingCount);
                                        reports.stream().limit(5).forEach(r -> items.add(new ActivityItem(
                                                        r.getCreatedAt() == null ? "" : r.getCreatedAt(),
                                                        r.getReportId(),
                                                        "Rescue: " + r.getInjuryType() + " • " + r.getLocation(),
                                                        r.getStatus(),
                                                        formatActivityDate(r.getCreatedAt()),
                                                        "Rescue Report " + r.getReportId()
                                                                        + "\nInjury: " + r.getInjuryType()
                                                                        + "\nLocation: " + r.getLocation()
                                                                        + "\nReporter: " + (r.getUserName() == null ? r.getUserId() : r.getUserName())
                                                                        + "\nStatus: " + r.getStatus()
                                                                        + "\nDate: " + formatActivityDate(r.getCreatedAt())
                                                                        + "\n\nDescription:\n" + r.getDescription(),
                                                        "RescueReports")));
                                }
                        });
                        checkDone.run();
                });

                appointmentController.loadAllAppointments().whenComplete((apts, err) -> {
                        Platform.runLater(() -> {
                                if (err != null) {
                                        totalAppointmentsValue.setText("—");
                                        errors.incrementAndGet();
                                } else {
                                        totalAppointmentsValue.setText(String.valueOf(apts.size()));
                                        pendingCount[1] = (int) apts.stream()
                                                        .filter(a -> Appointment.STATUS_PENDING.equals(a.getStatus())).count();
                                        updatePendingTotal(pendingCount);
                                        apts.stream().limit(5).forEach(a -> items.add(new ActivityItem(
                                                        a.getCreatedAt() == null ? "" : a.getCreatedAt(),
                                                        a.getAppointmentId(),
                                                        "Appointment: " + a.getPetName() + " • " + a.getDoctorName(),
                                                        a.getStatus(),
                                                        formatActivityDate(a.getCreatedAt()),
                                                        "Appointment " + a.getAppointmentId()
                                                                        + "\nOwner: " + a.getUserName() + " (" + a.getContactNumber() + ")"
                                                                        + "\nPet: " + a.getAnimalSummary()
                                                                        + "\nDoctor: " + a.getDoctorName()
                                                                        + "\nWhen: " + a.getDate() + " | " + a.getTime()
                                                                        + "\nStatus: " + a.getStatus(),
                                                        "Appointments")));
                                }
                        });
                        checkDone.run();
                });

                approvalService.fetchPendingDoctorRequests(token).whenComplete((reqs, err) -> {
                        Platform.runLater(() -> {
                                if (err != null) {
                                        errors.incrementAndGet();
                                } else {
                                        pendingCount[2] = reqs.size();
                                        updatePendingTotal(pendingCount);
                                        reqs.stream().limit(3).forEach(dr -> items.add(new ActivityItem(
                                                        dr.getCreatedAt() == null ? "" : dr.getCreatedAt(),
                                                        "DOC",
                                                        "Doctor application: " + dr.getFullName(),
                                                        "PENDING",
                                                        formatActivityDate(dr.getCreatedAt()),
                                                        "Doctor Application\nName: " + dr.getFullName()
                                                                        + "\nEmail: " + dr.getEmail()
                                                                        + "\nSpecialization: " + dr.getSpecialization(),
                                                        "Veterinarians")));
                                }
                        });
                        checkDone.run();
                });

                approvalService.fetchPendingRescueRequests(token).whenComplete((reqs, err) -> {
                        Platform.runLater(() -> {
                                if (err != null) {
                                        errors.incrementAndGet();
                                } else {
                                        pendingCount[3] = reqs.size();
                                        updatePendingTotal(pendingCount);
                                        reqs.stream().limit(3).forEach(rr -> items.add(new ActivityItem(
                                                        rr.getCreatedAt() == null ? "" : rr.getCreatedAt(),
                                                        "RES",
                                                        "Rescue team application: " + rr.getFullName(),
                                                        "PENDING",
                                                        formatActivityDate(rr.getCreatedAt()),
                                                        "Rescue Team Application\nName: " + rr.getFullName()
                                                                        + "\nOrganization: " + rr.getOrganizationName()
                                                                        + "\nEmail: " + rr.getEmail(),
                                                        "RescueReports")));
                                }
                        });
                        checkDone.run();
                });
        }

        private void updatePendingTotal(int[] counts) {
                int total = counts[0] + counts[1] + counts[2] + counts[3];
                pendingRequestsValue.setText(String.valueOf(total));
        }

        private void renderRecentActivities(java.util.List<ActivityItem> items) {
                recentActivitiesBox.getChildren().clear();
                if (items.isEmpty()) {
                        recentActivitiesBox.getChildren().add(new Label("No recent activities found in Firebase yet."));
                        return;
                }
                items.sort(Comparator.comparing(ActivityItem::sortKey, Comparator.reverseOrder()));
                int limit = Math.min(10, items.size());
                for (int i = 0; i < limit; i++) {
                        recentActivitiesBox.getChildren().add(activityRow(items.get(i)));
                }
        }

        private HBox activityRow(ActivityItem item) {
                Label idLabel = new Label(item.id());
                idLabel.setMinWidth(105);
                idLabel.setAlignment(Pos.CENTER);
                idLabel.setStyle("-fx-background-color:#E6F2F4;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL
                                + ";-fx-font-weight:bold;-fx-font-size:11px;-fx-padding:4 9;-fx-background-radius:7;");

                Label descLabel = new Label(item.title());
                descLabel.setWrapText(true);
                descLabel.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DARK_TEXT + ";");

                Label dateLabel = new Label(item.dateLabel());
                dateLabel.setMinWidth(135);
                dateLabel.setStyle("-fx-font-size:11.5px;-fx-text-fill:" + AdminUiStyle.MUTED_TEXT + ";");

                String[] badgeColors = statusBadgeColors(item.status());
                Label statusLabel = AdminUiStyle.pillBadge(item.status(), badgeColors[0], badgeColors[1]);

                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);

                HBox row = new HBox(14, idLabel, descLabel, spacer, dateLabel, statusLabel);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(11, 14, 11, 14));
                String normalStyle = "-fx-background-color:#F8FAFC;-fx-border-color:#EEF2F6;"
                                + "-fx-border-radius:10;-fx-background-radius:10;-fx-cursor:hand;";
                String hoverStyle = "-fx-background-color:#EDF5F6;-fx-border-color:#CBDCE0;"
                                + "-fx-border-radius:10;-fx-background-radius:10;-fx-cursor:hand;";
                row.setStyle(normalStyle);
                row.setOnMouseEntered(e -> row.setStyle(hoverStyle));
                row.setOnMouseExited(e -> row.setStyle(normalStyle));
                row.setOnMouseClicked(e -> showActivityDetails(item));
                return row;
        }

        private void showActivityDetails(ActivityItem item) {
                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.setTitle("Activity Details");
                alert.setHeaderText(item.id() + " — " + item.status());
                alert.setContentText(item.details());
                ButtonType openBtn = new ButtonType("Open Section");
                ButtonType closeBtn = new ButtonType("Close", ButtonBar.ButtonData.CANCEL_CLOSE);
                alert.getButtonTypes().setAll(openBtn, closeBtn);
                alert.showAndWait().ifPresent(choice -> {
                        if (choice == openBtn) {
                                showPage(item.targetPage());
                        }
                });
        }

        private static String[] statusBadgeColors(String raw) {
                String s = raw == null ? "" : raw.toUpperCase();
                return switch (s) {
                        case "PENDING" -> new String[]{ "#FEF3C7", "#92400E" };
                        case "DISPATCHED", "IN_PROGRESS", "ACCEPTED" -> new String[]{ "#DBEAFE", "#1D4ED8" };
                        case "RESCUED", "APPROVED", "COMPLETED" -> new String[]{ "#DCFCE7", "#166534" };
                        case "REJECTED" -> new String[]{ "#FEE2E2", "#991B1B" };
                        default -> new String[]{ "#E0F2EE", "#034638" };
                };
        }

        private static String formatActivityDate(String iso) {
                if (iso == null || iso.isBlank()) return "—";
                try {
                        return ACTIVITY_DATE_FMT.format(Instant.parse(iso));
                } catch (Exception ignored) {
                        return iso.length() >= 10 ? iso.substring(0, 10) : iso;
                }
        }

        private VBox statCard(
                        String title, Label valueLabel, String cardColor, String targetPage) {

                Label titleLabel = new Label(title);
                titleLabel.setStyle(
                                "-fx-font-size: 14px; -fx-text-fill: #64748B;");

                valueLabel.setFont(Font.font("Arial", 27));
                valueLabel.setTextFill(Color.web(darkGreen));

                VBox card = new VBox(15, titleLabel, valueLabel);
                card.setPadding(new Insets(22));
                card.setMinWidth(150);
                card.setMaxWidth(Double.MAX_VALUE);
                card.setStyle(
                                "-fx-background-color: white;" +
                                                "-fx-background-radius: 12;" +
                                                "-fx-border-color: " + cardColor + ";" +
                                                "-fx-border-radius: 12;" +
                                                "-fx-border-width: 2;" +
                                                "-fx-cursor: hand;");
                card.setOnMouseClicked(e -> showPage(targetPage));

                HBox.setHgrow(card, Priority.ALWAYS);

                return card;
        }

        private HBox reportRow(
                        String id, String description, String status, String targetPage) {

                Label idLabel = new Label(id);
                idLabel.setStyle(
                                "-fx-font-weight: bold; -fx-text-fill: " + darkGreen + ";");

                Label descriptionLabel = new Label(description);
                descriptionLabel.setWrapText(true);

                Label statusLabel = new Label(status);
                statusLabel.setStyle(
                                "-fx-background-color: #E0F2EE;" +
                                                "-fx-text-fill: " + darkGreen + ";" +
                                                "-fx-padding: 6 10;" +
                                                "-fx-background-radius: 10;");

                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);

                HBox row = new HBox(
                                15, idLabel, descriptionLabel, spacer, statusLabel);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(12));
                row.setStyle(
                                "-fx-background-color: #F8FAFC;" +
                                                "-fx-background-radius: 8;" +
                                                "-fx-cursor: hand;");
                row.setOnMouseClicked(e -> showPage(targetPage));

                return row;
        }

        // QUICK ACTION BUTTON
        private Button quickAction(String title, String pageName) {
                Button button = new Button(title);
                button.setMaxWidth(Double.MAX_VALUE);
                button.setMinHeight(42);
                button.setStyle(
                                "-fx-background-color: " + green + ";" +
                                                "-fx-text-fill: white;" +
                                                "-fx-font-size: 13px;" +
                                                "-fx-background-radius: 8;" +
                                                "-fx-cursor: hand;");

                button.setOnAction(e -> showPage(pageName));
                HBox.setHgrow(button, Priority.ALWAYS);

                return button;
        }

        // IMAGE LOADING (classpath resources first so icons render on every machine)
        private ImageView loadImage(String imagePath, double width, double height) {
                ImageView imageView = new ImageView();
                Image img = loadClasspathImage(imagePath);
                if (img != null) {
                        imageView.setImage(img);
                }
                imageView.setFitWidth(width);
                imageView.setFitHeight(height);
                imageView.setPreserveRatio(true);
                imageView.setSmooth(true);
                return imageView;
        }

        private void logout() {
                Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
                alert.setTitle("Logout");
                alert.setHeaderText("Logout from Admin Dashboard?");
                alert.setContentText("Your Admin session will be cleared and you will return to the login selection screen.");

                alert.showAndWait().ifPresent(result -> {
                        if (result == ButtonType.OK) {
                                RescueReportController.logoutToLogin(primaryStage, this::stopActivePollers);
                        }
                });
        }


}