package com.techyuva.view.Doctor;

import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.controller.AppointmentController;
import com.techyuva.controller.DoctorWorkspaceController;
import com.techyuva.controller.rescuecontroller.RescueReportController;
import com.techyuva.model.Appointment;
import com.techyuva.model.MedicalRecord;
import com.techyuva.model.MedicalRecord.PatientSummary;
import com.techyuva.model.UserProfile;

import javafx.animation.FadeTransition;
import javafx.animation.ScaleTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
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
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class Dashboard extends Application {

    Scene sc;

    public Dashboard(Scene sc) {
        this.sc = sc;
    }

    public static String currentUser;
    public static Stage primaryStage;

    private static final String SIDEBAR_GREEN = "#064E3B";
    private static final String BTN_GREEN = "#08765F";
    private static final String BG_GRADIENT = "linear-gradient(to bottom right,#F5FBF8,#E8F5EE)";

    private BorderPane root;
    private VBox sidebar;
    private StackPane contentArea;
    private DoctorDashboard doctorDashboard;
    private Label sidebarNameLabel;
    private ImageView sidebarAvatarView;
    private final Map<String, Button> navButtons = new LinkedHashMap<>();
    private String activeNavKey = "Veterinarian";
    private String activePage = "HOME";
    private Label appointmentsSyncLabel;
    private VideoConsultationsPage activeVideoPage;

    private final DoctorWorkspaceController controller = new DoctorWorkspaceController();
    private final AppointmentController appointmentController = new AppointmentController();
    private final ObservableList<Appointment> myAppointments = FXCollections.observableArrayList();
    private final ObservableList<MedicalRecord> myRecords = FXCollections.observableArrayList();
    private final ObservableList<PatientSummary> myPatients = FXCollections.observableArrayList();
    private final java.util.Set<String> notifiedIncomingCallIds = new java.util.HashSet<>();
    private String lastSyncMessage = "Syncing with Firebase...";

    @Override
    public void start(Stage stage) {
        primaryStage = stage;
        initializeDashboard();
    }

    public void openDashboard(Stage stage) {
        if (stage == null) {
            stage = com.techyuva.view.Login.NavigationManager.getStage();
        }
        if (stage == null) {
            System.err.println("[DoctorDashboard] ERROR: Cannot open dashboard without an active Stage.");
            return;
        }
        primaryStage = stage;
        initializeDashboard();
    }

    private void initializeDashboard() {
        if (!ensureAuthenticated()) {
            return;
        }
        root = new BorderPane();
        contentArea = new StackPane();
        doctorDashboard = new DoctorDashboard();

        createSidebar();
        root.setLeft(sidebar);
        root.setCenter(contentArea);

        showDashboard();

        Scene scene = com.techyuva.view.Login.NavigationManager.createSizedScene(root);
        primaryStage.setTitle("JeevMitra - Veterinarian Dashboard");
        primaryStage.setScene(scene);
        com.techyuva.view.Login.NavigationManager.fitStageToScreen(primaryStage);
        primaryStage.setOnCloseRequest(e -> controller.stopAutoRefresh());
        primaryStage.show();

        refreshAllData();
    }

    private boolean ensureAuthenticated() {
        if (SessionManager.getInstance().isAuthenticated()) {
            return true;
        }
        RescueReportController.logoutToLogin(primaryStage, controller::stopAutoRefresh);
        return false;
    }

    private void refreshAllData() {
        if (!SessionManager.getInstance().isAuthenticated()) {
            return;
        }
        controller.loadMyAppointments().whenComplete((apts, err) -> Platform.runLater(() -> {
            if (err != null) {
                lastSyncMessage = "Sync note: " + FirebaseAuthService.extractUserMessage(err);
                if (appointmentsSyncLabel != null) {
                    appointmentsSyncLabel.setStyle(appointmentSyncPillStyle(true));
                    appointmentsSyncLabel.setText("●  Error loading appointments: " + FirebaseAuthService.extractUserMessage(err));
                }
            } else {
                myAppointments.setAll(apts);
                rebuildPatients();
                System.out.println("[DoctorDashboard] Loaded " + apts.size()
                        + " appointment(s) for doctorUid=" + SessionManager.getInstance().getCurrentUser());
                lastSyncMessage = "Live synced • " + apts.size() + " appointment(s), "
                        + myRecords.size() + " record(s)";
                if (appointmentsSyncLabel != null) {
                    appointmentsSyncLabel.setStyle(appointmentSyncPillStyle(false));
                    appointmentsSyncLabel.setText(apts.isEmpty()
                            ? "●  Live synced • 0 appointments loaded"
                            : "●  Live synced • " + apts.size() + " appointment(s) loaded");
                }
            }
            // Only re-render Home Dashboard when the doctor is actually viewing HOME!
            if ("HOME".equals(activePage)) {
                renderHomeView();
            } else if ("VIDEO_CONSULTATIONS".equals(activePage) && activeVideoPage != null) {
                activeVideoPage.refreshFromData(myAppointments, lastSyncMessage);
            }
            notifyIncomingDoctorCalls();
        }));

        controller.loadMyMedicalRecords().whenComplete((recs, err) -> Platform.runLater(() -> {
            if (err == null) {
                myRecords.setAll(recs);
                rebuildPatients();
                lastSyncMessage = "Live synced • " + myAppointments.size() + " appointment(s), "
                        + recs.size() + " record(s)";
            }
            if ("HOME".equals(activePage)) {
                renderHomeView();
            }
        }));
    }

    private void rebuildPatients() {
        myPatients.setAll(DoctorWorkspaceController.buildUniquePatients(myAppointments, myRecords));
    }

    /** Updates the Video Calls sidebar badge and pops one alert per incoming User->Doctor call. */
    private void notifyIncomingDoctorCalls() {
        List<Appointment> incoming = AppointmentController.filterIncomingCallsForDoctor(myAppointments);
        Button videoBtn = navButtons.get("Video Calls");
        if (videoBtn != null) {
            videoBtn.setText(incoming.isEmpty()
                    ? "🎥   Video Calls"
                    : "🎥   Video Calls (" + incoming.size() + ")");
        }
        java.util.Set<String> currentIds = new java.util.HashSet<>();
        for (Appointment req : incoming) {
            currentIds.add(req.getAppointmentId());
        }
        notifiedIncomingCallIds.retainAll(currentIds);
        if ("VIDEO_CONSULTATIONS".equals(activePage)) {
            notifiedIncomingCallIds.addAll(currentIds);
            return;
        }
        for (Appointment req : incoming) {
            if (notifiedIncomingCallIds.add(req.getAppointmentId())) {
                Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
                alert.setTitle("Incoming Video Call");
                alert.setHeaderText("📞 Incoming Call from " + req.getUserName());
                alert.setContentText("Pet: " + req.getPetName() + " (" + req.getAnimalType() + ")\n"
                        + "Appointment ID: " + req.getAppointmentId() + "\n"
                        + "Reason: " + req.getReason() + "\n\n"
                        + "Accept and join the video consultation now?");
                ButtonType acceptBtn = new ButtonType("Accept & Join");
                ButtonType openTabBtn = new ButtonType("Open Video Calls");
                ButtonType declineBtn = new ButtonType("Decline", ButtonBar.ButtonData.CANCEL_CLOSE);
                alert.getButtonTypes().setAll(acceptBtn, openTabBtn, declineBtn);
                alert.show();
                alert.resultProperty().addListener((obs, ov, choice) -> {
                    if (choice == acceptBtn) {
                        showVideoConsultations();
                        handleStartOrJoinVideoCall(req);
                    } else if (choice == openTabBtn) {
                        showVideoConsultations();
                    } else if (choice == declineBtn) {
                        handleDeclineVideoCall(req);
                    }
                });
                break; // Show one incoming call alert at a time to avoid stacked popups
            }
        }
    }

    // ---------------- SIDEBAR (PRESERVED DESIGN) ----------------

    private void createSidebar() {
        sidebar = new VBox(8);
        sidebar.setPadding(new Insets(14, 12, 12, 12));
        sidebar.setPrefWidth(240);
        sidebar.setMinWidth(240);
        sidebar.setMaxWidth(240);
        sidebar.setStyle("-fx-background-color:" + SIDEBAR_GREEN + ";");

        Text logoText = new Text("JeevMitra");
        logoText.setStyle("-fx-font-size:24px;-fx-font-weight:bold;-fx-fill:white;");
        VBox brand = new VBox(logoText);
        brand.setAlignment(Pos.CENTER_LEFT);
        brand.setPadding(new Insets(4, 0, 8, 4));

        // Live Doctor avatar + name
        sidebarAvatarView = new ImageView();
        sidebarAvatarView.setFitWidth(72);
        sidebarAvatarView.setFitHeight(72);
        sidebarAvatarView.setPreserveRatio(false);
        sidebarAvatarView.setClip(new Circle(36, 36, 36));
        StackPane photoCircle = new StackPane(new Circle(38, Color.web("#D8F3E8")), sidebarAvatarView);
        photoCircle.setPrefSize(76, 76);
        photoCircle.setMaxSize(76, 76);

        sidebarNameLabel = new Label(resolveDoctorName());
        sidebarNameLabel.setStyle("-fx-font-size:15px;-fx-font-weight:bold;-fx-text-fill:white;");
        sidebarNameLabel.setWrapText(true);
        Label doctorRole = new Label("Veterinarian");
        doctorRole.setStyle("-fx-font-size:11.5px;-fx-text-fill:#D8F3E8;");

        VBox doctorInfo = new VBox(4, photoCircle, sidebarNameLabel, doctorRole);
        doctorInfo.setAlignment(Pos.CENTER);
        doctorInfo.setPadding(new Insets(2, 0, 6, 0));
        refreshSidebarProfile();

        navButtons.clear();
        Button vetBtn = sideButton("Veterinarian", "⌂   Veterinarian", this::showDashboard);
        Button videoBtn = sideButton("Video Calls", "🎥   Video Calls", this::showVideoConsultations);
        Button patientBtn = sideButton("Patient", "♟   Patient", this::showPatients);
        Button recordsBtn = sideButton("Medical Records", "✚   Medical Records", this::showMedicalRecords);
        Button profileBtn = sideButton("Profile", "●   Profile", this::showProfile);

        VBox menuList = new VBox(5, vetBtn, videoBtn, patientBtn, recordsBtn, profileBtn);
        ScrollPane menuScroll = new ScrollPane(menuList);
        menuScroll.setFitToWidth(true);
        menuScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        menuScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        menuScroll.setStyle("-fx-background:transparent;-fx-background-color:transparent;-fx-border-color:transparent;-fx-padding:0;");
        com.techyuva.view.User.Sidebar.makeVerticalScrollBarSlim(menuScroll);
        VBox.setVgrow(menuScroll, Priority.ALWAYS);

        // Logout pinned outside ScrollPane (always visible)
        Button logoutBtn = new Button("⇥   Logout");
        logoutBtn.setMaxWidth(Double.MAX_VALUE);
        logoutBtn.setPrefHeight(40);
        logoutBtn.setAlignment(Pos.CENTER_LEFT);
        logoutBtn.setStyle("-fx-background-color:#B93838;-fx-text-fill:white;-fx-font-size:13.5px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:0 12 0 15;-fx-cursor:hand;");
        logoutBtn.setOnAction(e -> logout());

        sidebar.getChildren().addAll(brand, doctorInfo, menuScroll, logoutBtn);
    }

    private void refreshSidebarProfile() {
        UserProfile p = SessionManager.getInstance().getCurrentProfile();
        String name = resolveDoctorName();
        if (sidebarNameLabel != null) sidebarNameLabel.setText(name);
        if (sidebarAvatarView != null) {
            String url = p != null ? p.getProfileImageUrl() : null;
            Image avatar = SessionManager.getInstance().getOrLoadProfileImage(url, 86, 86, () -> {
                var res = getClass().getResource("/assets/img/doctor.png");
                return res != null ? new Image(res.toExternalForm(), 86, 86, false, true, true) : null;
            });
            if (avatar != null && sidebarAvatarView.getImage() != avatar) {
                sidebarAvatarView.setImage(avatar);
            }
        }
    }

    private Button sideButton(String key, String title, Runnable action) {
        Button button = new Button(title);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setMinHeight(40);
        button.setPrefHeight(40);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setPadding(new Insets(0, 12, 0, 15));
        navButtons.put(key, button);
        styleNavButton(button, key.equals(activeNavKey));
        button.setOnMouseEntered(e -> {
            if (!key.equals(activeNavKey)) {
                button.setStyle(navStyle(true));
                button.setEffect(new DropShadow(8, Color.rgb(0, 0, 0, 0.20)));
            }
        });
        button.setOnMouseExited(e -> {
            styleNavButton(button, key.equals(activeNavKey));
            button.setEffect(null);
        });
        button.setOnAction(e -> action.run());
        return button;
    }

    private void setActiveNav(String key) {
        activeNavKey = key;
        navButtons.forEach((k, btn) -> styleNavButton(btn, k.equals(key)));
    }

    private void styleNavButton(Button button, boolean active) {
        button.setStyle(navStyle(active));
    }

    private String navStyle(boolean active) {
        return "-fx-background-color:" + (active ? BTN_GREEN : "transparent") + ";"
                + "-fx-text-fill:white;-fx-font-size:14px;-fx-font-weight:bold;"
                + "-fx-background-radius:10px;-fx-cursor:hand;";
    }

    private Button greenButton(String title) {
        Button b = new Button(title);
        String normal = "-fx-background-color:#08765F;-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-padding:9px 15px;-fx-background-radius:8px;-fx-cursor:hand;";
        String hover = "-fx-background-color:#099477;-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-padding:9px 15px;-fx-background-radius:8px;-fx-cursor:hand;";
        b.setStyle(normal);
        b.setOnMouseEntered(e -> b.setStyle(hover));
        b.setOnMouseExited(e -> b.setStyle(normal));
        return b;
    }

    private Button miniBtn(String title, String hex) {
        Button b = new Button(title);
        b.setStyle("-fx-background-color:" + hex + ";-fx-text-fill:white;-fx-font-size:11px;"
                + "-fx-font-weight:bold;-fx-padding:5 8;-fx-background-radius:6;-fx-cursor:hand;");
        return b;
    }

    // ---------------- NAVIGATION ----------------

    public void showDashboard() {
        if (!ensureAuthenticated()) return;
        activePage = "HOME";
        setActiveNav("Veterinarian");
        root.setLeft(sidebar);
        renderHomeView();
    }

    private void renderHomeView() {
        // Preserve scroll position during 7-second live background sync
        double prevV = 0.0;
        double prevH = 0.0;
        if (!contentArea.getChildren().isEmpty() && contentArea.getChildren().get(0) instanceof ScrollPane sp) {
            prevV = sp.getVvalue();
            prevH = sp.getHvalue();
        }
        final double savedV = prevV;
        final double savedH = prevH;

        long todays = DoctorWorkspaceController.countTodaysAppointments(myAppointments);
        long pendingReports = DoctorWorkspaceController.countPendingReports(myRecords);
        Node home = doctorDashboard.createView(
                resolveDoctorName(),
                todays,
                myPatients.size(),
                myRecords.size(),
                pendingReports,
                myAppointments,
                myRecords,
                lastSyncMessage,
                this::refreshAllData,
                this::openPage,
                this::showAppointmentDetailsDialog,
                this::showMedicalRecordDetailsDialog
        );
        contentArea.getChildren().setAll(home);
        if (home instanceof ScrollPane newSp && (savedV > 0 || savedH > 0)) {
            Platform.runLater(() -> {
                newSp.setVvalue(savedV);
                newSp.setHvalue(savedH);
            });
        }
    }

    private void handleStartOrJoinVideoCall(Appointment apt) {
        if (apt == null || apt.getAppointmentId() == null || apt.getAppointmentId().isBlank()) {
            showMessage("Video Call Error", "Invalid appointment or consultation ID.");
            return;
        }
        appointmentController.startOrAcceptVideoCall(apt).whenComplete((roomUrl, err) -> Platform.runLater(() -> {
            if (err != null) {
                showMessage("Video Call Error", FirebaseAuthService.extractUserMessage(err));
                return;
            }
            System.out.println("[DoctorDashboard] Video call ACTIVE | apt=" + apt.getAppointmentId()
                    + " | room=" + roomUrl);
            refreshAllData();
            openExternalLink(roomUrl);
        }));
    }

    private void handleDeclineVideoCall(Appointment apt) {
        if (apt == null) return;
        appointmentController.declineVideoCall(apt).whenComplete((v, err) -> Platform.runLater(() -> {
            if (err != null) {
                showMessage("Decline Failed", FirebaseAuthService.extractUserMessage(err));
                return;
            }
            showMessage("Call Declined", "Video call request for " + apt.getPetName()
                    + " (" + apt.getAppointmentId() + ") declined.");
            refreshAllData();
        }));
    }

    private void handleEndVideoCall(Appointment apt) {
        if (apt == null) return;
        appointmentController.endVideoCall(apt).whenComplete((v, err) -> Platform.runLater(() -> {
            if (err != null) {
                showMessage("End Call Failed", FirebaseAuthService.extractUserMessage(err));
                return;
            }
            showMessage("Call Ended", "Consultation call status updated to ENDED for " + apt.getAppointmentId() + ".");
            refreshAllData();
        }));
    }

    private void openPage(String page) {
        switch (page) {
            case "Today's Appointments", "All Appointments" -> showAppointments();
            case "Patient Management" -> showPatients();
            case "Medical Records", "All Medical Records" -> showMedicalRecords();
            case "Veterinarian Profile" -> showProfile();
            case "Start Video Call", "Schedule Video Call" -> showVideoConsultations();
            default -> showDashboard();
        }
    }

    private ScrollPane wrapScroll(VBox page) {
        page.setPadding(new Insets(25));
        page.setMinWidth(0);
        page.setStyle("-fx-background-color:" + BG_GRADIENT + ";");
        ScrollPane sp = new ScrollPane(page);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sp.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sp.setStyle("-fx-background-color:transparent;-fx-background:transparent;");
        return sp;
    }

    private VBox pageHeader(String title) {
        Button back = greenButton("← Back to Dashboard");
        back.setOnAction(e -> showDashboard());
        Label heading = new Label(title);
        heading.setStyle("-fx-font-size:26px;-fx-font-weight:bold;-fx-text-fill:#064E3B;");
        return new VBox(14, back, heading);
    }

    // ---------------- APPOINTMENTS PAGE (REQUESTS + UPCOMING/ALL) ----------------

    private String appointmentSyncPillStyle(boolean isError) {
        return isError
                ? "-fx-background-color:#FEE2E2;-fx-text-fill:#991B1B;-fx-border-color:#FECACA;"
                        + "-fx-border-radius:999;-fx-background-radius:999;-fx-font-size:12px;"
                        + "-fx-font-weight:bold;-fx-padding:6 14;"
                : "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-border-color:#C5E4D0;"
                        + "-fx-border-radius:999;-fx-background-radius:999;-fx-font-size:12px;"
                        + "-fx-font-weight:bold;-fx-padding:6 14;";
    }

    private void showAppointments() {
        if (!ensureAuthenticated()) return;
        activePage = "APPOINTMENTS";
        setActiveNav("Veterinarian");

        // Clean header WITHOUT Back to Dashboard button
        Label heading = new Label("Appointment Requests & Schedule");
        heading.setStyle("-fx-font-size:28px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        String initialSync = myAppointments.isEmpty() && lastSyncMessage.startsWith("Syncing")
                ? "●  " + lastSyncMessage
                : "●  Live synced • " + myAppointments.size() + " appointment(s) loaded";
        appointmentsSyncLabel = new Label(initialSync);
        appointmentsSyncLabel.setStyle(appointmentSyncPillStyle(false));

        VBox titleBlock = new VBox(8, heading, appointmentsSyncLabel);
        titleBlock.setAlignment(Pos.CENTER_LEFT);

        Button refreshBtn = greenButton("↻ Refresh");
        refreshBtn.setPrefHeight(38);
        refreshBtn.setMinWidth(116);
        refreshBtn.setStyle("-fx-background-color:#16815F;-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-padding:0 18;-fx-background-radius:10px;-fx-cursor:hand;");
        refreshBtn.setOnMouseEntered(e -> refreshBtn.setStyle("-fx-background-color:#10543F;-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-padding:0 18;-fx-background-radius:10px;-fx-cursor:hand;"));
        refreshBtn.setOnMouseExited(e -> refreshBtn.setStyle("-fx-background-color:#16815F;-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-padding:0 18;-fx-background-radius:10px;-fx-cursor:hand;"));
        refreshBtn.setOnAction(e -> refreshAllData());

        Region hdrSpacer = new Region();
        HBox.setHgrow(hdrSpacer, Priority.ALWAYS);
        HBox headerRow = new HBox(16, titleBlock, hdrSpacer, refreshBtn);
        headerRow.setAlignment(Pos.CENTER_LEFT);
        headerRow.setPadding(new Insets(18, 22, 18, 22));
        headerRow.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16;-fx-background-radius:16;");
        headerRow.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08)));

        // Reactive FilteredLists backed by the existing Firestore-synced myAppointments list
        FilteredList<Appointment> pendingRequests = new FilteredList<>(
                myAppointments, a -> Appointment.STATUS_PENDING.equals(a.getStatus()));

        TextField search = new TextField();
        search.setPromptText("Search pet, owner, reason, or appointment ID...");
        search.setPrefHeight(38);
        search.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-padding:0 12;-fx-font-size:13px;-fx-text-fill:#26352E;");

        ComboBox<String> statusFilter = new ComboBox<>();
        statusFilter.getItems().addAll("All Status", "PENDING", "ACCEPTED", "CONFIRMED",
                "RESCHEDULE_REQUESTED", "COMPLETED", "REJECTED", "CANCELLED");
        statusFilter.setValue("All Status");
        statusFilter.setPrefHeight(38);
        statusFilter.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-font-size:12.5px;");

        ComboBox<String> animalFilter = new ComboBox<>();
        animalFilter.getItems().addAll("All Animals", "Dog", "Cat", "Bird", "Rabbit", "Other");
        animalFilter.setValue("All Animals");
        animalFilter.setPrefHeight(38);
        animalFilter.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-font-size:12.5px;");

        DatePicker dateFilter = new DatePicker();
        dateFilter.setPromptText("Filter date");
        dateFilter.setPrefHeight(38);
        dateFilter.setPrefWidth(145);

        Button clearDate = new Button("Clear Date");
        clearDate.setPrefHeight(38);
        clearDate.setStyle("-fx-background-color:#FFFFFF;-fx-text-fill:#26352E;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-border-color:#D4E9DC;-fx-border-radius:10;-fx-background-radius:10;"
                + "-fx-padding:0 13;-fx-cursor:hand;");
        clearDate.setOnAction(e -> dateFilter.setValue(null));

        Label filterCountPill = new Label();
        filterCountPill.setStyle("-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-font-size:12px;"
                + "-fx-font-weight:bold;-fx-padding:6 12;-fx-background-radius:999;");

        FlowPane filters = new FlowPane(10, 10);
        filters.setAlignment(Pos.CENTER_LEFT);
        search.setPrefWidth(270);
        filters.getChildren().addAll(search, statusFilter, animalFilter, dateFilter, clearDate, filterCountPill);

        VBox filterCard = new VBox(filters);
        filterCard.setPadding(new Insets(14, 16, 14, 16));
        filterCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:14;-fx-background-radius:14;");
        filterCard.setEffect(new DropShadow(10, 0, 2, Color.rgb(16, 84, 63, 0.06)));

        FilteredList<Appointment> filtered = new FilteredList<>(myAppointments, a -> true);
        Runnable apply = () -> {
            String q = search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
            String st = statusFilter.getValue();
            String an = animalFilter.getValue();
            LocalDate d = dateFilter.getValue();
            filtered.setPredicate(a -> {
                if (st != null && !"All Status".equals(st)) {
                    boolean matchesExact = st.equalsIgnoreCase(a.getStatus());
                    boolean matchesDisplay = "CONFIRMED".equalsIgnoreCase(st) && a.isAcceptedOrApproved();
                    if (!matchesExact && !matchesDisplay) return false;
                }
                if (an != null && !"All Animals".equals(an) && !an.equalsIgnoreCase(a.getAnimalType())) return false;
                if (d != null && !d.toString().equals(a.getDate())) return false;
                if (q.isEmpty()) return true;
                return contains(a.getAppointmentId(), q) || contains(a.getPetName(), q)
                        || contains(a.getUserName(), q) || contains(a.getReason(), q)
                        || contains(a.getDoctorName(), q);
            });
            filterCountPill.setText(filtered.size() + " shown");
        };
        search.textProperty().addListener((o, a, b) -> apply.run());
        statusFilter.setOnAction(e -> apply.run());
        animalFilter.setOnAction(e -> apply.run());
        dateFilter.setOnAction(e -> apply.run());

        // Tab 1 Content: Pending Requests Cards
        Label reqHint = new Label("Pending requests booked with your account. Accept, Reject with reason, or propose a new date/time.");
        reqHint.setWrapText(true);
        reqHint.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");
        VBox pendingCardsList = new VBox(14);
        VBox pendingPanel = new VBox(14, reqHint, pendingCardsList);
        pendingPanel.setFillWidth(true);

        // Tab 2 Content: Upcoming & All Appointments Cards
        VBox allCardsList = new VBox(14);
        VBox allPanel = new VBox(14, filterCard, allCardsList);
        allPanel.setFillWidth(true);

        // Modern Animated Segmented Toggle Tabs
        Label pendingCountBadge = new Label(String.valueOf(pendingRequests.size()));
        Label allCountBadge = new Label(String.valueOf(myAppointments.size()));

        Button pendingTabBtn = createAnimatedTabButton("Appointment Requests (Pending)", pendingCountBadge);
        Button allTabBtn = createAnimatedTabButton("Upcoming & All Appointments", allCountBadge);

        HBox tabStrip = new HBox(8, pendingTabBtn, allTabBtn);
        tabStrip.setAlignment(Pos.CENTER_LEFT);
        tabStrip.setPadding(new Insets(5));
        tabStrip.setMaxWidth(Region.USE_PREF_SIZE);
        tabStrip.setStyle("-fx-background-color:#E5F4E9;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:14;-fx-background-radius:14;");
        tabStrip.setEffect(new DropShadow(10, 0, 2, Color.rgb(16, 84, 63, 0.07)));

        StackPane tabContentHost = new StackPane(pendingPanel);
        tabContentHost.setAlignment(Pos.TOP_LEFT);
        tabContentHost.setMaxWidth(Double.MAX_VALUE);

        final int[] activeTabIndex = {0};
        Runnable renderAll = () -> {
            pendingCountBadge.setText(String.valueOf(pendingRequests.size()));
            allCountBadge.setText(String.valueOf(myAppointments.size()));
            filterCountPill.setText(filtered.size() + " shown");
            renderAppointmentCards(pendingCardsList, pendingRequests,
                    "No pending appointment requests right now.",
                    "New booking requests from pet owners will appear here automatically.");
            renderAppointmentCards(allCardsList, filtered,
                    "No appointments available yet.",
                    "Adjust your search filters or check back after new appointments are scheduled.");
        };

        pendingRequests.addListener((ListChangeListener<Appointment>) c -> renderAll.run());
        filtered.addListener((ListChangeListener<Appointment>) c -> renderAll.run());
        myAppointments.addListener((ListChangeListener<Appointment>) c -> apply.run());
        apply.run();
        renderAll.run();

        Runnable applyTabVisuals = () -> {
            styleAnimatedTabButton(pendingTabBtn, pendingCountBadge, activeTabIndex[0] == 0);
            styleAnimatedTabButton(allTabBtn, allCountBadge, activeTabIndex[0] == 1);
        };
        applyTabVisuals.run();

        attachTabHoverAnimation(pendingTabBtn, () -> activeTabIndex[0] == 0);
        attachTabHoverAnimation(allTabBtn, () -> activeTabIndex[0] == 1);

        java.util.function.IntConsumer switchTab = targetIndex -> {
            if (activeTabIndex[0] == targetIndex) return;
            activeTabIndex[0] = targetIndex;
            applyTabVisuals.run();

            Button chosenBtn = targetIndex == 0 ? pendingTabBtn : allTabBtn;
            ScaleTransition pulse = new ScaleTransition(Duration.millis(140), chosenBtn);
            pulse.setFromX(0.98);
            pulse.setFromY(0.98);
            pulse.setToX(1.0);
            pulse.setToY(1.0);
            pulse.play();

            Node nextPanel = targetIndex == 0 ? pendingPanel : allPanel;
            nextPanel.setOpacity(0.0);
            tabContentHost.getChildren().setAll(nextPanel);
            FadeTransition fade = new FadeTransition(Duration.millis(220), nextPanel);
            fade.setFromValue(0.0);
            fade.setToValue(1.0);
            fade.play();
        };

        pendingTabBtn.setOnAction(e -> switchTab.accept(0));
        allTabBtn.setOnAction(e -> switchTab.accept(1));

        VBox page = new VBox(18, headerRow, tabStrip, tabContentHost);
        page.setPadding(new Insets(24, 28, 28, 28));
        page.setMinWidth(0);
        page.setFillWidth(true);
        page.setStyle("-fx-background-color:#F3FAF5;");

        ScrollPane sp = new ScrollPane(page);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sp.setStyle("-fx-background-color:#F3FAF5;-fx-background:#F3FAF5;");
        com.techyuva.view.User.Sidebar.makeVerticalScrollBarSlim(sp);

        contentArea.getChildren().setAll(sp);
        refreshAllData();
    }

    private Button createAnimatedTabButton(String labelText, Label countBadge) {
        Label textLbl = new Label(labelText);
        textLbl.setStyle("-fx-font-size:13.5px;-fx-font-weight:bold;");
        HBox inner = new HBox(8, textLbl, countBadge);
        inner.setAlignment(Pos.CENTER);
        Button btn = new Button();
        btn.setGraphic(inner);
        btn.setUserData(textLbl);
        btn.setPrefHeight(42);
        btn.setMinHeight(42);
        btn.setPadding(new Insets(0, 18, 0, 18));
        btn.setFocusTraversable(false);
        return btn;
    }

    private void styleAnimatedTabButton(Button btn, Label countBadge, boolean active) {
        Label textLbl = (Label) btn.getUserData();
        if (active) {
            btn.setStyle("-fx-background-color:#16815F;-fx-background-radius:10;"
                    + "-fx-border-color:#16815F;-fx-border-radius:10;-fx-cursor:hand;");
            btn.setEffect(new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.24)));
            textLbl.setStyle("-fx-font-size:13.5px;-fx-font-weight:bold;-fx-text-fill:#FFFFFF;");
            countBadge.setStyle("-fx-background-color:rgba(255,255,255,0.22);-fx-text-fill:#FFFFFF;"
                    + "-fx-font-size:11.5px;-fx-font-weight:bold;-fx-padding:2 9;-fx-background-radius:999;");
        } else {
            btn.setStyle("-fx-background-color:#FFFFFF;-fx-background-radius:10;"
                    + "-fx-border-color:#D4E9DC;-fx-border-radius:10;-fx-cursor:hand;");
            btn.setEffect(null);
            textLbl.setStyle("-fx-font-size:13.5px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
            countBadge.setStyle("-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;"
                    + "-fx-font-size:11.5px;-fx-font-weight:bold;-fx-padding:2 9;-fx-background-radius:999;");
        }
    }

    private void attachTabHoverAnimation(Button btn, java.util.function.BooleanSupplier isActive) {
        btn.setOnMouseEntered(e -> {
            if (!isActive.getAsBoolean()) {
                btn.setStyle("-fx-background-color:#F3FAF5;-fx-background-radius:10;"
                        + "-fx-border-color:#16815F;-fx-border-radius:10;-fx-cursor:hand;");
            }
            ScaleTransition st = new ScaleTransition(Duration.millis(110), btn);
            st.setToX(1.02);
            st.setToY(1.02);
            st.play();
        });
        btn.setOnMouseExited(e -> {
            if (!isActive.getAsBoolean()) {
                btn.setStyle("-fx-background-color:#FFFFFF;-fx-background-radius:10;"
                        + "-fx-border-color:#D4E9DC;-fx-border-radius:10;-fx-cursor:hand;");
            }
            ScaleTransition st = new ScaleTransition(Duration.millis(110), btn);
            st.setToX(1.0);
            st.setToY(1.0);
            st.play();
        });
    }

    private void renderAppointmentCards(
            VBox container, List<Appointment> items, String emptyTitle, String emptySubtitle
    ) {
        container.getChildren().clear();
        if (items == null || items.isEmpty()) {
            container.getChildren().add(buildAppointmentEmptyState(emptyTitle, emptySubtitle));
            return;
        }
        for (Appointment a : items) {
            container.getChildren().add(buildAppointmentCard(a));
        }
    }

    private VBox buildAppointmentEmptyState(String titleText, String subtitleText) {
        Label icon = new Label("📅");
        icon.setStyle("-fx-font-size:28px;");
        StackPane iconCircle = new StackPane(icon);
        iconCircle.setPrefSize(64, 64);
        iconCircle.setMinSize(64, 64);
        iconCircle.setMaxSize(64, 64);
        iconCircle.setStyle("-fx-background-color:#E5F4E9;-fx-background-radius:999;");

        Label title = new Label(titleText);
        title.setStyle("-fx-font-size:17px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        Label subtitle = new Label(subtitleText);
        subtitle.setWrapText(true);
        subtitle.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");

        VBox emptyCard = new VBox(10, iconCircle, title, subtitle);
        emptyCard.setAlignment(Pos.CENTER);
        emptyCard.setPadding(new Insets(46, 24, 46, 24));
        emptyCard.setMaxWidth(Double.MAX_VALUE);
        emptyCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16;-fx-background-radius:16;");
        emptyCard.setEffect(new DropShadow(10, 0, 2, Color.rgb(16, 84, 63, 0.05)));
        return emptyCard;
    }

    private VBox buildAppointmentCard(Appointment a) {
        // Top row: Pet name, ID, consultation mode, actual Firestore status badge
        String petTitleText = (a.getPetName().isBlank() ? "Pet" : a.getPetName())
                + (a.getAnimalType().isBlank() ? "" : " (" + a.getAnimalType() + ")");
        Label petTitle = new Label(petTitleText);
        petTitle.setStyle("-fx-font-size:17px;-fx-font-weight:bold;-fx-text-fill:#10543F;");

        Label idBadge = new Label(a.getAppointmentId());
        idBadge.setStyle("-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-font-size:11px;"
                + "-fx-font-weight:bold;-fx-padding:3 9;-fx-background-radius:8;");

        Label modeBadge = new Label(a.getConsultationTypeDisplay());
        modeBadge.setStyle("-fx-background-color:#F3FAF5;-fx-text-fill:#16815F;-fx-border-color:#D4E9DC;"
                + "-fx-border-radius:8;-fx-background-radius:8;-fx-font-size:11px;-fx-font-weight:bold;-fx-padding:3 9;");

        Label statusBadge = buildAppointmentStatusBadge(a.getStatus());

        Region topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);
        HBox titleMeta = new HBox(8, petTitle, idBadge, modeBadge);
        titleMeta.setAlignment(Pos.CENTER_LEFT);
        HBox topRow = new HBox(12, titleMeta, topSpacer, statusBadge);
        topRow.setAlignment(Pos.CENTER_LEFT);

        // Middle details grid (clean, readable, zero truncation)
        String ownerValue = (a.getUserName().isBlank() ? "Pet Owner" : a.getUserName())
                + (a.getContactNumber().isBlank() ? "" : "  •  " + a.getContactNumber());
        String scheduleValue = (a.getDate().isBlank() ? "—" : a.getDate())
                + (a.getTime().isBlank() ? "" : "  •  " + a.getTime());
        String reasonValue = a.getReason().isBlank() ? "General consultation" : a.getReason();

        GridPane infoGrid = new GridPane();
        infoGrid.setHgap(24);
        infoGrid.setVgap(10);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(34);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(33);
        ColumnConstraints c3 = new ColumnConstraints();
        c3.setPercentWidth(33);
        infoGrid.getColumnConstraints().addAll(c1, c2, c3);

        infoGrid.add(appointmentMetaBlock("OWNER & CONTACT", ownerValue), 0, 0);
        infoGrid.add(appointmentMetaBlock("DATE & TIME", scheduleValue), 1, 0);
        infoGrid.add(appointmentMetaBlock("REASON", reasonValue), 2, 0);

        if (!a.getDoctorName().isBlank() || !a.getBreed().isBlank() || !a.getAge().isBlank()) {
            int colIdx = 0;
            if (!a.getDoctorName().isBlank()) {
                infoGrid.add(appointmentMetaBlock("DOCTOR", a.getDoctorName()), colIdx++, 1);
            }
            if (!a.getBreed().isBlank() || !a.getAge().isBlank()) {
                String petExtra = (a.getBreed().isBlank() ? "—" : a.getBreed())
                        + (a.getAge().isBlank() ? "" : "  •  " + a.getAge());
                infoGrid.add(appointmentMetaBlock("BREED / AGE", petExtra), colIdx, 1);
            }
        }

        // Subtle divider
        Region divider = new Region();
        divider.setPrefHeight(1);
        divider.setMaxHeight(1);
        divider.setStyle("-fx-background-color:#E5F1E9;");

        // Bottom action bar (FlowPane wraps gracefully so NO button is ever clipped!)
        boolean closed = Appointment.STATUS_COMPLETED.equals(a.getStatus())
                || Appointment.STATUS_CANCELLED.equals(a.getStatus())
                || Appointment.STATUS_REJECTED.equals(a.getStatus());

        Button view = appointmentActionBtn("View", "#E6F4F1", "#0F766E", "#BCE0D9", false);
        Button accept = appointmentActionBtn("Accept", "#16815F", "#FFFFFF", "#16815F", a.isAcceptedOrApproved() || closed);
        Button reject = appointmentActionBtn("Reject", "#FEE2E2", "#991B1B", "#FECACA", closed);
        Button reschedule = appointmentActionBtn("Reschedule", "#FEF3C7", "#92400E", "#FDE68A", closed);
        Button complete = appointmentActionBtn("Complete", "#DBEAFE", "#1D4ED8", "#BFDBFE", closed);
        Button rec = appointmentActionBtn("+ Record", "#10543F", "#FFFFFF", "#10543F", false);

        view.setOnAction(e -> showAppointmentDetailsDialog(a));
        accept.setOnAction(e -> handleDoctorAccept(a));
        reject.setOnAction(e -> handleDoctorReject(a));
        reschedule.setOnAction(e -> handleDoctorReschedule(a));
        complete.setOnAction(e -> handleDoctorComplete(a));
        rec.setOnAction(e -> openMedicalRecordDialog(null, a));

        FlowPane actionBar = new FlowPane(8, 8, view, accept, reject, reschedule, complete, rec);
        actionBar.setAlignment(Pos.CENTER_RIGHT);

        VBox card = new VBox(12, topRow, infoGrid, divider, actionBar);
        card.setPadding(new Insets(16, 18, 16, 18));
        card.setMaxWidth(Double.MAX_VALUE);
        String normalStyle = "-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16;-fx-background-radius:16;";
        String hoverStyle = "-fx-background-color:#FFFFFF;-fx-border-color:#16815F;-fx-border-width:1.4;"
                + "-fx-border-radius:16;-fx-background-radius:16;";
        card.setStyle(normalStyle);
        DropShadow normalShadow = new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.07));
        DropShadow hoverShadow = new DropShadow(18, 0, 5, Color.rgb(16, 84, 63, 0.14));
        card.setEffect(normalShadow);
        card.setOnMouseEntered(e -> { card.setStyle(hoverStyle); card.setEffect(hoverShadow); });
        card.setOnMouseExited(e -> { card.setStyle(normalStyle); card.setEffect(normalShadow); });
        return card;
    }

    private VBox appointmentMetaBlock(String label, String value) {
        Label k = new Label(label);
        k.setStyle("-fx-font-size:10.5px;-fx-font-weight:bold;-fx-text-fill:#718078;");
        Label v = new Label(value);
        v.setWrapText(true);
        v.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#26352E;");
        return new VBox(3, k, v);
    }

    private Label buildAppointmentStatusBadge(String rawStatus) {
        String st = (rawStatus == null || rawStatus.isBlank()) ? "UNKNOWN" : rawStatus.trim().toUpperCase(Locale.ROOT);
        Label badge = new Label(st);
        badge.setMinWidth(96);
        badge.setAlignment(Pos.CENTER);
        String style = switch (st) {
            case "PENDING" -> "-fx-background-color:#FEF3C7;-fx-text-fill:#92400E;-fx-border-color:#FCD34D;";
            case "CONFIRMED", "ACCEPTED", "APPROVED" -> "-fx-background-color:#16815F;-fx-text-fill:#FFFFFF;-fx-border-color:#16815F;";
            case "COMPLETED" -> "-fx-background-color:#2563EB;-fx-text-fill:#FFFFFF;-fx-border-color:#2563EB;";
            case "REJECTED", "CANCELLED" -> "-fx-background-color:#DC2626;-fx-text-fill:#FFFFFF;-fx-border-color:#DC2626;";
            case "RESCHEDULE_REQUESTED" -> "-fx-background-color:#FFEDD5;-fx-text-fill:#9A3412;-fx-border-color:#FDBA74;";
            default -> "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-border-color:#C5E4D0;";
        };
        badge.setStyle(style + "-fx-border-radius:999;-fx-background-radius:999;"
                + "-fx-font-size:11px;-fx-font-weight:bold;-fx-padding:5 14;");
        return badge;
    }

    private Button appointmentActionBtn(String text, String bgHex, String fgHex, String borderHex, boolean disabled) {
        Button b = new Button(text);
        b.setPrefHeight(34);
        b.setMinWidth(82);
        String base = "-fx-background-color:" + bgHex + ";-fx-text-fill:" + fgHex
                + ";-fx-border-color:" + borderHex + ";-fx-border-width:1.1;"
                + "-fx-border-radius:9;-fx-background-radius:9;-fx-font-size:12px;"
                + "-fx-font-weight:bold;-fx-padding:0 14;-fx-cursor:hand;";
        b.setStyle(base);
        b.setDisable(disabled);
        if (!disabled) {
            b.setOnMouseEntered(e -> {
                b.setOpacity(0.9);
                ScaleTransition st = new ScaleTransition(Duration.millis(90), b);
                st.setToX(1.03);
                st.setToY(1.03);
                st.play();
            });
            b.setOnMouseExited(e -> {
                b.setOpacity(1.0);
                ScaleTransition st = new ScaleTransition(Duration.millis(90), b);
                st.setToX(1.0);
                st.setToY(1.0);
                st.play();
            });
        }
        return b;
    }

    private void handleDoctorAccept(Appointment a) {
        TextInputDialog dlg = new TextInputDialog(a.getNotes());
        dlg.setTitle("Accept Appointment");
        dlg.setHeaderText("Accept " + a.getAppointmentId() + " (" + a.getPetName() + ")?");
        dlg.setContentText("Optional confirmation remarks:");
        dlg.showAndWait().ifPresent(notes ->
                appointmentController.acceptAppointment(a, notes)
                        .whenComplete((v, err) -> Platform.runLater(() -> {
                            if (err != null) { showMessage("Accept Failed", FirebaseAuthService.extractUserMessage(err)); return; }
                            showMessage("Accepted", a.getAppointmentId() + " marked ACCEPTED and added to Upcoming Appointments.");
                            refreshAllData();
                        })));
    }

    private void handleDoctorReject(Appointment a) {
        TextInputDialog dlg = new TextInputDialog();
        dlg.setTitle("Reject Appointment");
        dlg.setHeaderText("Provide a reason for rejecting " + a.getAppointmentId());
        dlg.setContentText("Rejection reason (required, visible to user):");
        dlg.showAndWait().ifPresent(reason ->
                appointmentController.rejectAppointment(a, reason)
                        .whenComplete((v, err) -> Platform.runLater(() -> {
                            if (err != null) { showMessage("Reject Failed", FirebaseAuthService.extractUserMessage(err)); return; }
                            showMessage("Rejected", a.getAppointmentId() + " rejected and reason saved.");
                            refreshAllData();
                        })));
    }

    private void handleDoctorReschedule(Appointment a) {
        Stage dlg = new Stage();
        dlg.initModality(Modality.APPLICATION_MODAL);
        dlg.setTitle("Propose Reschedule — " + a.getAppointmentId());
        DatePicker dp = new DatePicker(LocalDate.now().plusDays(1));
        ComboBox<String> slot = new ComboBox<>();
        slot.getItems().addAll(
                "09:00 AM - 10:00 AM", "10:00 AM - 11:00 AM", "11:00 AM - 12:00 PM",
                "12:00 PM - 01:00 PM", "02:00 PM - 03:00 PM", "03:00 PM - 04:00 PM", "04:00 PM - 05:00 PM");
        slot.setValue("10:00 AM - 11:00 AM");
        TextField note = styledField("Optional message to owner", "");
        Button send = greenButton("Send Reschedule Proposal");
        send.setOnAction(e -> {
            if (dp.getValue() == null || slot.getValue() == null) return;
            send.setDisable(true);
            appointmentController.proposeReschedule(a, dp.getValue().toString(), slot.getValue(), note.getText())
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        send.setDisable(false);
                        if (err != null) { showMessage("Reschedule Failed", FirebaseAuthService.extractUserMessage(err)); return; }
                        dlg.close();
                        showMessage("Proposal Sent", "Proposed " + dp.getValue() + " | " + slot.getValue() + " to user.");
                        refreshAllData();
                    }));
        });
        VBox box = new VBox(10, new Label("Proposed Date"), dp, new Label("Proposed Time Slot"), slot,
                new Label("Note"), note, send);
        box.setPadding(new Insets(18));
        dlg.setScene(new Scene(box, 360, 310));
        dlg.showAndWait();
    }

    private void handleDoctorComplete(Appointment a) {
        TextInputDialog dlg = new TextInputDialog(a.getNotes());
        dlg.setTitle("Complete Consultation");
        dlg.setHeaderText("Mark " + a.getAppointmentId() + " as COMPLETED");
        dlg.setContentText("Consultation remarks:");
        dlg.showAndWait().ifPresent(notes ->
                appointmentController.completeConsultation(a, notes)
                        .whenComplete((v, err) -> Platform.runLater(() -> {
                            if (err != null) { showMessage("Update Failed", FirebaseAuthService.extractUserMessage(err)); return; }
                            showMessage("Completed", a.getAppointmentId() + " marked COMPLETED.");
                            refreshAllData();
                        })));
    }

    private void changeAppointmentStatus(Appointment a, String targetStatus) {
        TextInputDialog noteDlg = new TextInputDialog(a.getNotes());
        noteDlg.setTitle("Update Appointment — " + targetStatus);
        noteDlg.setHeaderText("Set " + a.getAppointmentId() + " (" + a.getPetName() + ") to " + targetStatus);
        noteDlg.setContentText("Optional veterinarian remarks / notes:");
        noteDlg.showAndWait().ifPresent(notes ->
                controller.updateAppointmentStatus(a, targetStatus, notes)
                        .whenComplete((v, err) -> Platform.runLater(() -> {
                            if (err != null) {
                                showMessage("Update Failed", FirebaseAuthService.extractUserMessage(err));
                                return;
                            }
                            showMessage("Appointment Updated", a.getAppointmentId() + " updated to " + targetStatus + ".");
                            refreshAllData();
                        })));
    }

    private void showAppointmentDetailsDialog(Appointment a) {
        Alert d = new Alert(Alert.AlertType.INFORMATION);
        d.setTitle("Appointment Details");
        d.setHeaderText(a.getPetName() + " (" + a.getAnimalType() + ") — " + a.getStatus());
        d.setContentText(
                "Appointment ID: " + a.getAppointmentId()
                + "\nOwner: " + a.getUserName() + " (" + a.getContactNumber() + ")"
                + "\nDate & Time: " + a.getDate() + " | " + a.getTime()
                + "\nReason: " + a.getReason()
                + "\nConsultation Type: " + a.getConsultationType()
                + "\nBreed/Age: " + a.getBreed() + " • " + a.getAge()
                + "\n\nNotes / Remarks:\n" + (a.getNotes().isBlank() ? "None" : a.getNotes()));
        d.showAndWait();
    }

    // ---------------- PATIENTS PAGE (UNIQUE DEDUPLICATED) ----------------

    private void showPatients() {
        if (!ensureAuthenticated()) return;
        activePage = "PATIENTS";
        setActiveNav("Patient");

        // 1. Clean Header Card (NO Back to Dashboard button on Patient Management)
        Label heading = new Label("Patient Management");
        heading.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        Label sub = new Label("Review registered pet patients, owner contact details, appointments, and medical records.");
        sub.setWrapText(true);
        sub.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");
        VBox titleBlock = new VBox(5, heading, sub);
        titleBlock.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titleBlock, Priority.ALWAYS);

        HBox headerCard = new HBox(titleBlock);
        headerCard.setAlignment(Pos.CENTER_LEFT);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        headerCard.setMaxWidth(Double.MAX_VALUE);
        headerCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16;-fx-background-radius:16;");
        headerCard.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08)));

        // 2. Modern Top Filter & Search Bar Card
        TextField search = new TextField();
        search.setPromptText("Search pet name, animal type, owner, or phone...");
        search.setPrefHeight(38);
        search.setMinWidth(200);
        search.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-padding:0 12;-fx-font-size:13px;-fx-text-fill:#26352E;");

        ComboBox<String> animalFilter = new ComboBox<>();
        animalFilter.getItems().addAll("All Animals", "Dog", "Cat", "Bird", "Rabbit", "Other");
        animalFilter.setValue("All Animals");
        animalFilter.setPrefHeight(38);
        animalFilter.setPrefWidth(150);
        animalFilter.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-font-size:12.5px;");

        Label countLabel = new Label();
        countLabel.setMinWidth(Region.USE_PREF_SIZE);
        countLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#10543F;"
                + "-fx-background-color:#E5F4E9;-fx-border-color:#C5E4D0;-fx-border-radius:999;"
                + "-fx-padding:7 13;-fx-background-radius:999;");

        Button refreshBtn = greenButton("↻  Refresh");
        refreshBtn.setPrefHeight(38);
        refreshBtn.setMinWidth(116);
        String refNormal = "-fx-background-color:#16815F;-fx-text-fill:white;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-padding:0 16;-fx-background-radius:10;-fx-cursor:hand;";
        String refHover = "-fx-background-color:#10543F;-fx-text-fill:white;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-padding:0 16;-fx-background-radius:10;-fx-cursor:hand;";
        refreshBtn.setStyle(refNormal);
        refreshBtn.setEffect(new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.20)));
        refreshBtn.setOnMouseEntered(e -> refreshBtn.setStyle(refHover));
        refreshBtn.setOnMouseExited(e -> refreshBtn.setStyle(refNormal));
        attachHoverScale(refreshBtn, 1.035);
        refreshBtn.setOnAction(e -> refreshAllData());

        HBox filters = new HBox(12, search, animalFilter, countLabel, refreshBtn);
        HBox.setHgrow(search, Priority.ALWAYS);
        filters.setAlignment(Pos.CENTER_LEFT);

        VBox filterCard = new VBox(filters);
        filterCard.setPadding(new Insets(14, 18, 14, 18));
        filterCard.setMaxWidth(Double.MAX_VALUE);
        filterCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16;-fx-background-radius:16;");
        filterCard.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.07)));

        FilteredList<PatientSummary> filtered = new FilteredList<>(myPatients, p -> true);
        Runnable updateCount = () -> countLabel.setText(filtered.size()
                + (filtered.size() == 1 ? " patient" : " patients"));
        Runnable apply = () -> {
            String q = search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
            String an = animalFilter.getValue();
            filtered.setPredicate(p -> {
                if (an != null && !"All Animals".equals(an) && !an.equalsIgnoreCase(p.animalType())) return false;
                if (q.isEmpty()) return true;
                return contains(p.patientName(), q)
                        || contains(p.animalType(), q)
                        || contains(p.ownerName(), q)
                        || contains(p.contactNumber(), q);
            });
            updateCount.run();
        };
        search.textProperty().addListener((o, a, b) -> apply.run());
        animalFilter.setOnAction(e -> apply.run());
        myPatients.addListener((ListChangeListener<PatientSummary>) c -> apply.run());
        updateCount.run();

        // 3. Upgraded TableView with Rich Teal Header (#0F4C5C) & Unclipped Columns
        TableView<PatientSummary> table = new TableView<>(filtered);
        table.setMinWidth(0);
        table.setMaxWidth(Double.MAX_VALUE);
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.setFixedCellSize(48);
        table.setPrefHeight(460);
        table.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:12;-fx-background-radius:12;-fx-table-cell-border-color:#EAF3EC;"
                + "-fx-font-size:12.5px;");
        Label placeholder = new Label("No patients yet. Patients appear automatically from your appointments and medical records.");
        placeholder.setStyle("-fx-text-fill:#718078;-fx-font-size:13px;");
        table.setPlaceholder(placeholder);

        table.setRowFactory(tv -> {
            TableRow<PatientSummary> row = new TableRow<>() {
                @Override
                protected void updateItem(PatientSummary item, boolean empty) {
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

        table.getColumns().addAll(
                col("Pet Name", 112, PatientSummary::patientName),
                col("Animal Type", 94, PatientSummary::animalType),
                col("Owner", 120, PatientSummary::ownerName),
                col("Contact", 106, PatientSummary::contactNumber),
                col("Appointments", 102, p -> String.valueOf(p.appointmentCount())),
                col("Records", 74, p -> String.valueOf(p.recordCount())),
                col("Last Visit", 94, PatientSummary::lastVisitDate)
        );
        TableColumn<PatientSummary, Void> actCol = new TableColumn<>("Actions");
        actCol.setPrefWidth(270);
        actCol.setMinWidth(262);
        actCol.setCellFactory(c -> new TableCell<>() {
            private final Button viewBtn = patientActionBtn("View Profile", "#2563EB", 82);
            private final Button callBtn = patientActionBtn("📞 Video Call", "#16815F", 94);
            private final Button recBtn = patientActionBtn("+ Record", "#10543F", 72);
            private final HBox box = new HBox(6, viewBtn, callBtn, recBtn);
            {
                box.setAlignment(Pos.CENTER_LEFT);
                viewBtn.setOnAction(e -> {
                    PatientSummary p = item();
                    if (p != null) showPatientProfileDialog(p);
                });
                callBtn.setOnAction(e -> {
                    PatientSummary p = item();
                    if (p != null) initiateCallToPatient(p);
                });
                recBtn.setOnAction(e -> {
                    PatientSummary p = item();
                    if (p != null) openMedicalRecordDialog(null, p);
                });
            }
            private PatientSummary item() {
                int i = getIndex();
                return (i >= 0 && i < getTableView().getItems().size()) ? getTableView().getItems().get(i) : null;
            }
            @Override
            protected void updateItem(Void v, boolean empty) {
                super.updateItem(v, empty);
                setGraphic(empty || item() == null ? null : box);
            }
        });
        table.getColumns().add(actCol);

        installTableHeaderStyling(table, "#0F4C5C");

        VBox tableCard = new VBox(14, table);
        tableCard.setPadding(new Insets(18));
        tableCard.setMinWidth(0);
        tableCard.setMaxWidth(Double.MAX_VALUE);
        tableCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16;-fx-background-radius:16;");
        tableCard.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));

        VBox page = new VBox(18, headerCard, filterCard, tableCard);
        page.setPadding(new Insets(24, 26, 26, 26));
        page.setMinWidth(0);
        page.setFillWidth(true);
        page.setStyle("-fx-background-color:#F3FAF5;");

        ScrollPane sp = new ScrollPane(page);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sp.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sp.setStyle("-fx-background-color:#F3FAF5;-fx-background:#F3FAF5;");
        com.techyuva.view.User.Sidebar.makeVerticalScrollBarSlim(sp);
        contentArea.getChildren().setAll(sp);
    }

    /** Applies rich teal header bar & crisp white bold labels strictly to the given TableView only. */
    private void installTableHeaderStyling(TableView<?> table, String bgHex) {
        Runnable applyStyles = () -> applyTableHeaderStyles(table, bgHex);
        table.skinProperty().addListener((o, ov, nv) -> Platform.runLater(applyStyles));
        table.sceneProperty().addListener((o, ov, nv) -> {
            if (nv != null) Platform.runLater(applyStyles);
        });
        table.widthProperty().addListener((o, ov, nv) -> Platform.runLater(applyStyles));
        Platform.runLater(applyStyles);
    }

    private void applyTableHeaderStyles(TableView<?> table, String bgHex) {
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

    private void attachHoverScale(Node node, double scale) {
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

    private void initiateCallToPatient(PatientSummary p) {
        Appointment target = myAppointments.stream()
                .filter(a -> MedicalRecord.buildPatientKey(a.getUserId(), a.getPetName()).equals(p.patientKey()))
                .filter(a -> a.isVideoConsultation() && a.isAcceptedOrApproved())
                .findFirst()
                .orElse(null);
        if (target == null) {
            showMessage("No Accepted Video Appointment",
                    "No accepted Video Consultation appointment found for " + p.patientName()
                            + ".\n\nAccept a Video Consultation appointment for this pet first, then call them from Patients or Video Calls.");
            return;
        }
        appointmentController.requestVideoCallByDoctor(target).whenComplete((roomUrl, err) -> Platform.runLater(() -> {
            if (err != null) {
                showMessage("Call User Failed", FirebaseAuthService.extractUserMessage(err));
                return;
            }
            showMessage("Calling " + target.getUserName(),
                    "Incoming video call notification sent to " + target.getUserName()
                            + " for " + target.getPetName() + " (" + target.getAppointmentId() + ").\n\n"
                            + "Opening Video Consultations so you can join as soon as they accept.");
            showVideoConsultations();
        }));
    }

    private void showPatientProfileDialog(PatientSummary p) {
        Stage modal = new Stage();
        modal.initModality(Modality.APPLICATION_MODAL);
        modal.setTitle("Patient Profile — " + p.patientName());

        VBox content = new VBox(12);
        content.setPadding(new Insets(18));
        content.setStyle("-fx-background-color:#F5FBF8;");

        Label header = new Label(p.patientName() + " (" + p.animalType() + ")");
        header.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:#064E3B;");
        Label owner = new Label("Owner: " + p.ownerName() + "   •   Contact: " + p.contactNumber()
                + "   •   Last Visit: " + p.lastVisitDate());

        VBox aptBox = new VBox(6, new Label("Previous Appointments:"));
        myAppointments.stream()
                .filter(a -> MedicalRecord.buildPatientKey(a.getUserId(), a.getPetName()).equals(p.patientKey()))
                .forEach(a -> aptBox.getChildren().add(new Label(
                        "• " + a.getDate() + " " + a.getTime() + " — " + a.getReason() + " [" + a.getStatus() + "]")));

        VBox recBox = new VBox(6, new Label("Medical & Vaccination History:"));
        myRecords.stream()
                .filter(r -> p.patientKey().equals(r.getPatientId())
                        || p.patientName().equalsIgnoreCase(r.getPatientName()))
                .forEach(r -> recBox.getChildren().add(new Label(
                        "• " + r.getDisplayDate() + " — " + r.getRecordType() + ": " + r.getDiagnosis()
                                + (r.getVaccination().isBlank() ? "" : " | Vaccine: " + r.getVaccination()))));

        content.getChildren().addAll(header, owner, whiteCard(aptBox), whiteCard(recBox));
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        modal.setScene(new Scene(sp, 600, 480));
        modal.showAndWait();
    }

    // ---------------- MEDICAL RECORDS PAGE ----------------

    private void showMedicalRecords() {
        if (!ensureAuthenticated()) return;
        activePage = "RECORDS";
        setActiveNav("Medical Records");

        // 1. Clean Header Card (NO Back to Dashboard button on Medical Records)
        Label heading = new Label("Medical Records");
        heading.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        Label sub = new Label("Manage, search, and update patient medical history and treatments.");
        sub.setWrapText(true);
        sub.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");
        VBox titleBlock = new VBox(5, heading, sub);
        titleBlock.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titleBlock, Priority.ALWAYS);

        HBox headerCard = new HBox(titleBlock);
        headerCard.setAlignment(Pos.CENTER_LEFT);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        headerCard.setMaxWidth(Double.MAX_VALUE);
        headerCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16;-fx-background-radius:16;");
        headerCard.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08)));

        // 2. Modern Top Filter & Action Bar Card
        TextField search = new TextField();
        search.setPromptText("Search patient, diagnosis, treatment, or ID...");
        search.setPrefHeight(38);
        search.setMinWidth(190);
        search.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-padding:0 12;-fx-font-size:13px;-fx-text-fill:#26352E;");

        ComboBox<String> animalFilter = new ComboBox<>();
        animalFilter.getItems().addAll("All Animals", "Dog", "Cat", "Bird", "Rabbit", "Other");
        animalFilter.setValue("All Animals");
        animalFilter.setPrefHeight(38);
        animalFilter.setPrefWidth(132);
        animalFilter.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-font-size:12.5px;");

        ComboBox<String> statusFilter = new ComboBox<>();
        statusFilter.getItems().addAll("All Status", "COMPLETED", "PENDING_REVIEW", "FOLLOW_UP");
        statusFilter.setValue("All Status");
        statusFilter.setPrefHeight(38);
        statusFilter.setPrefWidth(148);
        statusFilter.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-font-size:12.5px;");

        Button addBtn = greenButton("+ New Medical Record");
        addBtn.setPrefHeight(38);
        addBtn.setMinWidth(174);
        String addNormal = "-fx-background-color:#16815F;-fx-text-fill:white;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-padding:0 16;-fx-background-radius:10;-fx-cursor:hand;";
        String addHover = "-fx-background-color:#10543F;-fx-text-fill:white;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-padding:0 16;-fx-background-radius:10;-fx-cursor:hand;";
        addBtn.setStyle(addNormal);
        addBtn.setEffect(new DropShadow(10, 0, 3, Color.rgb(16, 84, 63, 0.20)));
        addBtn.setOnMouseEntered(e -> addBtn.setStyle(addHover));
        addBtn.setOnMouseExited(e -> addBtn.setStyle(addNormal));
        attachHoverScale(addBtn, 1.03);
        addBtn.setOnAction(e -> openMedicalRecordDialog(null, (Appointment) null));

        Button refreshBtn = new Button("↻  Refresh");
        refreshBtn.setPrefHeight(38);
        refreshBtn.setMinWidth(108);
        String refNormal = "-fx-background-color:#FFFFFF;-fx-text-fill:#10543F;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:10;-fx-background-radius:10;-fx-padding:0 14;-fx-cursor:hand;";
        String refHover = "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-font-size:12.5px;"
                + "-fx-font-weight:bold;-fx-border-color:#16815F;-fx-border-width:1.2;"
                + "-fx-border-radius:10;-fx-background-radius:10;-fx-padding:0 14;-fx-cursor:hand;";
        refreshBtn.setStyle(refNormal);
        refreshBtn.setOnMouseEntered(e -> refreshBtn.setStyle(refHover));
        refreshBtn.setOnMouseExited(e -> refreshBtn.setStyle(refNormal));
        attachHoverScale(refreshBtn, 1.03);
        refreshBtn.setOnAction(e -> refreshAllData());

        HBox filters = new HBox(10, search, animalFilter, statusFilter, addBtn, refreshBtn);
        HBox.setHgrow(search, Priority.ALWAYS);
        filters.setAlignment(Pos.CENTER_LEFT);

        VBox filterCard = new VBox(filters);
        filterCard.setPadding(new Insets(14, 18, 14, 18));
        filterCard.setMaxWidth(Double.MAX_VALUE);
        filterCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16;-fx-background-radius:16;");
        filterCard.setEffect(new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.07)));

        FilteredList<MedicalRecord> filtered = new FilteredList<>(myRecords, r -> true);
        Runnable apply = () -> {
            String q = search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
            String an = animalFilter.getValue();
            String st = statusFilter.getValue();
            filtered.setPredicate(r -> {
                if (an != null && !"All Animals".equals(an) && !an.equalsIgnoreCase(r.getAnimalType())) return false;
                if (st != null && !"All Status".equals(st) && !st.equalsIgnoreCase(r.getStatus())) return false;
                if (q.isEmpty()) return true;
                return contains(r.getRecordId(), q) || contains(r.getPatientName(), q)
                        || contains(r.getDiagnosis(), q) || contains(r.getTreatment(), q);
            });
        };
        search.textProperty().addListener((o, a, b) -> apply.run());
        animalFilter.setOnAction(e -> apply.run());
        statusFilter.setOnAction(e -> apply.run());

        // 3. Upgraded TableView with Rich Teal Header (#0F4C5C) & Pill Status Badges
        TableView<MedicalRecord> table = new TableView<>(filtered);
        table.setMinWidth(0);
        table.setMaxWidth(Double.MAX_VALUE);
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.setFixedCellSize(48);
        table.setPrefHeight(460);
        table.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:12;-fx-background-radius:12;-fx-table-cell-border-color:#EAF3EC;"
                + "-fx-font-size:12.5px;");
        Label placeholder = new Label("No medical records yet. Click '+ New Medical Record' to add one.");
        placeholder.setStyle("-fx-text-fill:#718078;-fx-font-size:13px;");
        table.setPlaceholder(placeholder);

        table.setRowFactory(tv -> {
            TableRow<MedicalRecord> row = new TableRow<>() {
                @Override
                protected void updateItem(MedicalRecord item, boolean empty) {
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

        TableColumn<MedicalRecord, String> statusCol = new TableColumn<>("Status");
        statusCol.setPrefWidth(136);
        statusCol.setMinWidth(124);
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(safe(d.getValue().getStatus())));
        statusCol.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null || status.isBlank()) {
                    setGraphic(null);
                    setText(null);
                } else {
                    setText(null);
                    setGraphic(buildMedicalStatusBadge(status));
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<MedicalRecord, Void> actCol = new TableColumn<>("Actions");
        actCol.setPrefWidth(146);
        actCol.setMinWidth(138);
        actCol.setCellFactory(c -> new TableCell<>() {
            private final Button viewBtn = patientActionBtn("View", "#2563EB", 60);
            private final Button editBtn = patientActionBtn("Edit", "#16815F", 60);
            private final HBox box = new HBox(6, viewBtn, editBtn);
            {
                box.setAlignment(Pos.CENTER_LEFT);
                viewBtn.setOnAction(e -> { MedicalRecord r = item(); if (r != null) showMedicalRecordDetailsDialog(r); });
                editBtn.setOnAction(e -> { MedicalRecord r = item(); if (r != null) openMedicalRecordDialog(r, (Appointment) null); });
            }
            private MedicalRecord item() {
                int i = getIndex();
                return (i >= 0 && i < getTableView().getItems().size()) ? getTableView().getItems().get(i) : null;
            }
            @Override
            protected void updateItem(Void v, boolean empty) {
                super.updateItem(v, empty);
                setGraphic(empty || item() == null ? null : box);
            }
        });

        table.getColumns().addAll(
                col("Record ID", 102, MedicalRecord::getRecordId),
                col("Patient", 120, r -> r.getPatientName() + " (" + r.getAnimalType() + ")"),
                col("Type", 96, MedicalRecord::getRecordType),
                col("Diagnosis", 136, MedicalRecord::getDiagnosis),
                col("Treatment", 136, MedicalRecord::getTreatment),
                col("Date", 96, MedicalRecord::getDisplayDate),
                statusCol,
                actCol
        );

        installTableHeaderStyling(table, "#0F4C5C");

        VBox tableCard = new VBox(14, table);
        tableCard.setPadding(new Insets(18));
        tableCard.setMinWidth(0);
        tableCard.setMaxWidth(Double.MAX_VALUE);
        tableCard.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16;-fx-background-radius:16;");
        tableCard.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));

        VBox page = new VBox(18, headerCard, filterCard, tableCard);
        page.setPadding(new Insets(24, 26, 26, 26));
        page.setMinWidth(0);
        page.setFillWidth(true);
        page.setStyle("-fx-background-color:#F3FAF5;");

        ScrollPane sp = new ScrollPane(page);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sp.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sp.setStyle("-fx-background-color:#F3FAF5;-fx-background:#F3FAF5;");
        com.techyuva.view.User.Sidebar.makeVerticalScrollBarSlim(sp);
        contentArea.getChildren().setAll(sp);
    }

    private Label buildMedicalStatusBadge(String rawStatus) {
        String st = (rawStatus == null || rawStatus.isBlank()) ? "UNKNOWN" : rawStatus.trim().toUpperCase(Locale.ROOT);
        Label badge = new Label(st);
        badge.setAlignment(Pos.CENTER);
        String style = switch (st) {
            case "COMPLETED", "RECOVERED" ->
                    "-fx-background-color:#DCFCE7;-fx-text-fill:#166534;-fx-border-color:#86EFAC;";
            case "ONGOING", "PENDING", "PENDING_REVIEW", "FOLLOW_UP" ->
                    "-fx-background-color:#FEF3C7;-fx-text-fill:#92400E;-fx-border-color:#FCD34D;";
            case "CRITICAL" ->
                    "-fx-background-color:#FEE2E2;-fx-text-fill:#991B1B;-fx-border-color:#FECACA;";
            default ->
                    "-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-border-color:#C5E4D0;";
        };
        badge.setStyle(style + "-fx-border-radius:999;-fx-background-radius:999;"
                + "-fx-font-size:10.5px;-fx-font-weight:bold;-fx-padding:4 11;");
        return badge;
    }

    private void openMedicalRecordDialog(MedicalRecord existing, PatientSummary p) {
        openMedicalRecordForm(existing, p.ownerId(), p.ownerName(), p.patientName(), p.animalType(), "");
    }

    private void openMedicalRecordDialog(MedicalRecord existing, Appointment apt) {
        openMedicalRecordForm(existing,
                apt != null ? apt.getUserId() : (existing != null ? existing.getOwnerId() : ""),
                apt != null ? apt.getUserName() : (existing != null ? existing.getOwnerName() : ""),
                apt != null ? apt.getPetName() : (existing != null ? existing.getPatientName() : ""),
                apt != null ? apt.getAnimalType() : (existing != null ? existing.getAnimalType() : "Dog"),
                apt != null ? apt.getAppointmentId() : (existing != null ? existing.getAppointmentId() : ""));
    }

    private void openMedicalRecordForm(
            MedicalRecord existing, String ownerIdInit, String ownerNameInit,
            String petNameInit, String animalInit, String aptIdInit
    ) {
        boolean isEdit = existing != null;
        Stage dlg = new Stage();
        dlg.initModality(Modality.APPLICATION_MODAL);
        dlg.setTitle(isEdit ? "Edit Medical Record — " + existing.getRecordId() : "Create Medical Record");

        TextField petField = styledField("Pet / Patient name *", petNameInit);
        ComboBox<String> animalBox = new ComboBox<>();
        animalBox.getItems().addAll("Dog", "Cat", "Bird", "Rabbit", "Other");
        animalBox.setValue(animalInit != null && !animalInit.isBlank() ? animalInit : "Dog");
        TextField ownerField = styledField("Owner name", ownerNameInit);
        TextField aptField = styledField("Appointment ID (optional)", aptIdInit);
        ComboBox<String> typeBox = new ComboBox<>();
        typeBox.getItems().addAll("Consultation", "Vaccination", "Treatment", "Surgery", "Follow-up");
        typeBox.setValue(isEdit ? existing.getRecordType() : "Consultation");
        ComboBox<String> statusBox = new ComboBox<>();
        statusBox.getItems().addAll("COMPLETED", "PENDING_REVIEW", "FOLLOW_UP");
        statusBox.setValue(isEdit ? existing.getStatus() : "COMPLETED");
        TextField diagField = styledField("Diagnosis *", isEdit ? existing.getDiagnosis() : "");
        TextField sympField = styledField("Symptoms", isEdit ? existing.getSymptoms() : "");
        TextField treatField = styledField("Prescribed treatment", isEdit ? existing.getTreatment() : "");
        TextField medField = styledField("Medicines & dosage", isEdit ? existing.getMedicines() : "");
        TextField vacField = styledField("Vaccination details", isEdit ? existing.getVaccination() : "");
        DatePicker followUp = new DatePicker();
        if (isEdit && existing.getFollowUpDate() != null && !existing.getFollowUpDate().isBlank()) {
            try { followUp.setValue(LocalDate.parse(existing.getFollowUpDate())); } catch (Exception ignored) {}
        }
        TextArea remarks = new TextArea(isEdit ? existing.getRemarks() : "");
        remarks.setPromptText("Veterinarian remarks...");
        remarks.setPrefRowCount(3);
        remarks.setWrapText(true);

        GridPane grid = new GridPane();
        grid.setHgap(12); grid.setVgap(10);
        grid.addRow(0, new Label("Patient Name *"), petField, new Label("Animal Type"), animalBox);
        grid.addRow(1, new Label("Owner Name"), ownerField, new Label("Appointment ID"), aptField);
        grid.addRow(2, new Label("Record Type"), typeBox, new Label("Status"), statusBox);
        grid.addRow(3, new Label("Diagnosis *"), diagField, new Label("Symptoms"), sympField);
        grid.addRow(4, new Label("Treatment"), treatField, new Label("Medicines/Dosage"), medField);
        grid.addRow(5, new Label("Vaccination"), vacField, new Label("Follow-up Date"), followUp);

        Button saveBtn = greenButton(isEdit ? "Save Changes" : "Save Record to Firebase");
        saveBtn.setOnAction(e -> {
            saveBtn.setDisable(true);
            String followDate = followUp.getValue() != null ? followUp.getValue().toString() : "";
            if (isEdit) {
                MedicalRecord updated = new MedicalRecord(
                        existing.getRecordId(), existing.getPatientId(), petField.getText(), animalBox.getValue(),
                        ownerIdInit, ownerField.getText(), existing.getDoctorId(), existing.getDoctorName(),
                        aptField.getText(), typeBox.getValue(), diagField.getText(), sympField.getText(),
                        treatField.getText(), medField.getText(), vacField.getText(), followDate,
                        remarks.getText(), statusBox.getValue(), existing.getCreatedAt(), existing.getUpdatedAt());
                controller.updateMedicalRecord(updated).whenComplete((v, err) -> Platform.runLater(() -> {
                    saveBtn.setDisable(false);
                    if (err != null) { showMessage("Save Failed", FirebaseAuthService.extractUserMessage(err)); return; }
                    dlg.close();
                    refreshAllData();
                }));
            } else {
                controller.createMedicalRecord(
                        ownerIdInit, ownerField.getText(), petField.getText(), animalBox.getValue(),
                        aptField.getText(), typeBox.getValue(), diagField.getText(), sympField.getText(),
                        treatField.getText(), medField.getText(), vacField.getText(), followDate,
                        remarks.getText(), statusBox.getValue()).whenComplete((saved, err) -> Platform.runLater(() -> {
                    saveBtn.setDisable(false);
                    if (err != null) { showMessage("Save Failed", FirebaseAuthService.extractUserMessage(err)); return; }
                    dlg.close();
                    showMessage("Medical Record Saved", "Saved " + saved.getRecordId() + " to Firestore.");
                    refreshAllData();
                }));
            }
        });

        VBox body = new VBox(12, grid, new Label("Remarks"), remarks, saveBtn);
        body.setPadding(new Insets(18));
        dlg.setScene(new Scene(new ScrollPane(body), 680, 500));
        dlg.showAndWait();
    }

    private void showMedicalRecordDetailsDialog(MedicalRecord r) {
        Alert d = new Alert(Alert.AlertType.INFORMATION);
        d.setTitle("Medical Record — " + r.getRecordId());
        d.setHeaderText(r.getPatientName() + " (" + r.getAnimalType() + ") • " + r.getRecordType());
        d.setContentText(
                "Record ID: " + r.getRecordId()
                + "\nDate: " + r.getDisplayDate() + "   |   Status: " + r.getStatus()
                + "\nDiagnosis: " + r.getDiagnosis()
                + "\nSymptoms: " + r.getSymptoms()
                + "\nTreatment: " + r.getTreatment()
                + "\nMedicines & Dosage: " + r.getMedicines()
                + "\nVaccination: " + r.getVaccination()
                + "\nFollow-up Date: " + r.getFollowUpDate()
                + "\nRemarks: " + r.getRemarks());
        d.showAndWait();
    }

    // ---------------- VIDEO CONSULTATION MANAGEMENT ----------------

    private void showVideoConsultations() {
        if (!ensureAuthenticated()) return;
        activePage = "VIDEO_CONSULTATIONS";
        setActiveNav("Video Calls");

        activeVideoPage = new VideoConsultationsPage(
                appointmentController,
                myAppointments,
                this::showDashboard,
                this::refreshAllData
        );
        ScrollPane sp = new ScrollPane(activeVideoPage);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sp.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sp.setStyle("-fx-background-color:transparent;-fx-background:transparent;");
        contentArea.getChildren().setAll(sp);
        refreshAllData();
    }

    private void openSetMeetingLinkDialog(Appointment a) {
        Stage dlg = new Stage();
        dlg.initModality(Modality.APPLICATION_MODAL);
        dlg.setTitle("Schedule Video Session — " + a.getAppointmentId());
        TextField roomId = styledField("Provider Room ID (optional)", a.getMeetingRoomId());
        TextField urlField = styledField("HTTPS meeting URL from your provider", a.getMeetingUrl());
        Label hint = new Label("Paste a real HTTPS room link from your video provider (Jitsi, Agora, Twilio, Meet, Zoom). No fake links are generated.");
        hint.setWrapText(true);
        hint.setStyle("-fx-font-size:11.5px;-fx-text-fill:#64748B;");
        Button save = greenButton("Save & Notify User");
        save.setOnAction(e -> {
            save.setDisable(true);
            appointmentController.scheduleVideoMeeting(a, roomId.getText(), urlField.getText())
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        save.setDisable(false);
                        if (err != null) { showMessage("Invalid Link", FirebaseAuthService.extractUserMessage(err)); return; }
                        dlg.close();
                        showMessage("Video Session Scheduled", "Meeting URL saved in Firestore for " + a.getAppointmentId() + ".");
                        refreshAllData();
                    }));
        });
        VBox box = new VBox(10, hint, new Label("Room ID"), roomId, new Label("Meeting URL (https://...)"), urlField, save);
        box.setPadding(new Insets(18));
        dlg.setScene(new Scene(box, 440, 290));
        dlg.showAndWait();
    }

    private void openExternalLink(String url) {
        com.techyuva.Services.JitsiMeetService.openMeetingInBrowser(url);
    }

    // ---------------- PROFILE PAGE ----------------

    private void showProfile() {
        if (!ensureAuthenticated()) return;
        activePage = "PROFILE";
        setActiveNav("Profile");

        VBox page = pageHeader("Veterinarian Profile");
        Label subtitle = new Label("Manage your professional profile photo, credentials, and clinic details.");
        subtitle.setStyle("-fx-font-size:13px;-fx-text-fill:#718078;");
        page.getChildren().add(subtitle);

        SessionManager s = SessionManager.getInstance();
        UserProfile p = s.getCurrentProfile();
        String doctorDisplayName = resolveDoctorName();
        String accountStatus = (p != null && p.getAccountStatus() != null && !p.getAccountStatus().isBlank())
                ? p.getAccountStatus() : "ACTIVE";

        // Circular avatar preview (reusing cached profile image + default doctor placeholder)
        ImageView avatarPreview = new ImageView();
        avatarPreview.setFitWidth(96);
        avatarPreview.setFitHeight(96);
        avatarPreview.setPreserveRatio(false);
        avatarPreview.setSmooth(true);
        avatarPreview.setClip(new Circle(48, 48, 48));
        String existingUrl = p != null ? p.getProfileImageUrl() : null;
        Image cachedAvatar = s.getOrLoadProfileImage(existingUrl, 104, 104, () -> {
            var res = getClass().getResource("/assets/img/doctor.png");
            return res != null ? new Image(res.toExternalForm(), 104, 104, false, true, true) : null;
        });
        if (cachedAvatar != null) {
            avatarPreview.setImage(cachedAvatar);
        }
        StackPane avatarFrame = new StackPane(new Circle(51, Color.web("#D4E9DC")), avatarPreview);
        avatarFrame.setPrefSize(102, 102);
        avatarFrame.setMinSize(102, 102);
        avatarFrame.setMaxSize(102, 102);

        Label profileNameHeading = new Label(doctorDisplayName);
        profileNameHeading.setStyle("-fx-font-size:21px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        Label rolePill = new Label("Veterinarian");
        rolePill.setStyle("-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-font-size:11.5px;"
                + "-fx-font-weight:bold;-fx-padding:4 11;-fx-background-radius:999;");
        Label statusPill = new Label(accountStatus);
        statusPill.setStyle("-fx-background-color:#16815F;-fx-text-fill:white;-fx-font-size:11px;"
                + "-fx-font-weight:bold;-fx-padding:4 11;-fx-background-radius:999;");
        HBox pills = new HBox(8, rolePill, statusPill);
        pills.setAlignment(Pos.CENTER_LEFT);

        Label protectedInfo = new Label("UID: " + safe(s.getCurrentUser()) + "   •   Role: " + safe(s.getRole()));
        protectedInfo.setStyle("-fx-font-size:12px;-fx-text-fill:#718078;");

        final File[] chosenPhoto = new File[1];
        Label photoLabel = new Label("Current profile photo active");
        photoLabel.setStyle("-fx-font-size:12px;-fx-text-fill:#718078;");
        Button uploadPhotoBtn = greenButton("Upload New Photo");
        uploadPhotoBtn.setPrefHeight(36);
        uploadPhotoBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg", "*.webp"));
            File f = fc.showOpenDialog(primaryStage);
            if (f != null) {
                String err = CloudinaryService.validateImageFile(f);
                if (err != null) { showMessage("Invalid Image", err); return; }
                chosenPhoto[0] = f;
                photoLabel.setText("Selected: " + f.getName() + " (save to apply)");
                try {
                    avatarPreview.setImage(new Image(f.toURI().toString(), 104, 104, false, true, true));
                } catch (Exception ignored) { }
            }
        });

        HBox photoControls = new HBox(10, uploadPhotoBtn, photoLabel);
        photoControls.setAlignment(Pos.CENTER_LEFT);
        VBox identityMeta = new VBox(7, profileNameHeading, pills, protectedInfo, photoControls);
        identityMeta.setAlignment(Pos.CENTER_LEFT);
        HBox identityRow = new HBox(20, avatarFrame, identityMeta);
        identityRow.setAlignment(Pos.CENTER_LEFT);
        VBox identityCard = whiteCard(identityRow);
        identityCard.setMaxWidth(860);
        identityCard.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));

        TextField nameField = profileField("Doctor Name", doctorDisplayName);
        TextField emailField = profileField("Email", s.getEmail());
        emailField.setDisable(true);
        TextField mobileField = profileField("Contact Number", p != null ? safe(p.getMobileNumber()) : "");
        TextField qualField = profileField("Qualification", p != null ? safe(p.getQualification()) : "");
        TextField specField = profileField("Specialization", "");
        TextField expField = profileField("Experience", "");
        TextField clinicField = profileField("Clinic Name", p != null ? safe(p.getClinicName()) : "");
        TextField addrField = profileField("Clinic Address", p != null ? safe(p.getAddress()) : "");

        Label personalTitle = new Label("Personal & Professional Information");
        personalTitle.setStyle("-fx-font-size:16px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        GridPane personalGrid = new GridPane();
        personalGrid.setHgap(20);
        personalGrid.setVgap(14);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        personalGrid.getColumnConstraints().addAll(c1, c2);
        personalGrid.add(profileFieldBox("Doctor Name", nameField), 0, 0);
        personalGrid.add(profileFieldBox("Email (locked)", emailField), 1, 0);
        personalGrid.add(profileFieldBox("Contact Number", mobileField), 0, 1);
        personalGrid.add(profileFieldBox("Qualification", qualField), 1, 1);
        personalGrid.add(profileFieldBox("Specialization", specField), 0, 2);
        personalGrid.add(profileFieldBox("Experience", expField), 1, 2);
        VBox personalCard = whiteCard(personalTitle, personalGrid);
        personalCard.setMaxWidth(860);
        personalCard.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));

        Label clinicTitle = new Label("Clinic & Location Details");
        clinicTitle.setStyle("-fx-font-size:16px;-fx-font-weight:bold;-fx-text-fill:#10543F;");
        GridPane clinicGrid = new GridPane();
        clinicGrid.setHgap(20);
        clinicGrid.setVgap(14);
        ColumnConstraints cc1 = new ColumnConstraints();
        cc1.setPercentWidth(50);
        ColumnConstraints cc2 = new ColumnConstraints();
        cc2.setPercentWidth(50);
        clinicGrid.getColumnConstraints().addAll(cc1, cc2);
        clinicGrid.add(profileFieldBox("Clinic Name", clinicField), 0, 0);
        clinicGrid.add(profileFieldBox("Clinic Address", addrField), 1, 0);
        VBox clinicCard = whiteCard(clinicTitle, clinicGrid);
        clinicCard.setMaxWidth(860);
        clinicCard.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));

        Button saveBtn = greenButton("Save Profile to Firebase");
        saveBtn.setPrefHeight(40);
        saveBtn.setMinWidth(195);
        saveBtn.setOnAction(e -> {
            saveBtn.setDisable(true);
            controller.updateProfile(
                    nameField.getText(), mobileField.getText(), addrField.getText(),
                    qualField.getText(), specField.getText(), expField.getText(),
                    clinicField.getText(), chosenPhoto[0]
            ).whenComplete((updated, err) -> Platform.runLater(() -> {
                saveBtn.setDisable(false);
                if (err != null) {
                    showMessage("Update Failed", FirebaseAuthService.extractUserMessage(err));
                    return;
                }
                chosenPhoto[0] = null;
                photoLabel.setText("Photo saved!");
                profileNameHeading.setText(resolveDoctorName());
                refreshSidebarProfile();
                showMessage("Profile Saved", "Your veterinarian profile has been updated in Firebase.");
            }));
        });

        Button resetPwBtn = new Button("Send Password Reset Email");
        resetPwBtn.setPrefHeight(40);
        resetPwBtn.setMinWidth(195);
        resetPwBtn.setStyle("-fx-background-color:#FFFFFF;-fx-text-fill:#10543F;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-border-color:#D4E9DC;-fx-border-width:1.4;"
                + "-fx-border-radius:9px;-fx-background-radius:9px;-fx-padding:0 16;-fx-cursor:hand;");
        resetPwBtn.setOnMouseEntered(e -> resetPwBtn.setStyle("-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-border-color:#16815F;-fx-border-width:1.4;"
                + "-fx-border-radius:9px;-fx-background-radius:9px;-fx-padding:0 16;-fx-cursor:hand;"));
        resetPwBtn.setOnMouseExited(e -> resetPwBtn.setStyle("-fx-background-color:#FFFFFF;-fx-text-fill:#10543F;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-border-color:#D4E9DC;-fx-border-width:1.4;"
                + "-fx-border-radius:9px;-fx-background-radius:9px;-fx-padding:0 16;-fx-cursor:hand;"));
        resetPwBtn.setOnAction(e -> controller.sendPasswordResetEmail()
                .whenComplete((v, err) -> Platform.runLater(() -> {
                    if (err != null) showMessage("Password Reset Failed", FirebaseAuthService.extractUserMessage(err));
                    else showMessage("Email Sent", "Password reset link sent to " + s.getEmail());
                })));

        HBox actionBar = new HBox(12, saveBtn, resetPwBtn);
        actionBar.setAlignment(Pos.CENTER_LEFT);
        actionBar.setMaxWidth(860);
        actionBar.setPadding(new Insets(4, 0, 8, 0));

        page.getChildren().addAll(identityCard, personalCard, clinicCard, actionBar);
        contentArea.getChildren().setAll(wrapScroll(page));
    }

    private TextField profileField(String prompt, String value) {
        TextField tf = new TextField(value == null ? "" : value);
        tf.setPromptText(prompt);
        tf.setPrefHeight(40);
        tf.setMaxWidth(Double.MAX_VALUE);
        tf.setStyle("-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-radius:10;"
                + "-fx-background-radius:10;-fx-padding:0 12;-fx-font-size:13px;-fx-text-fill:#26352E;");
        return tf;
    }

    private VBox profileFieldBox(String labelText, TextField field) {
        Label lbl = new Label(labelText);
        lbl.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#26352E;");
        return new VBox(6, lbl, field);
    }

    private Button patientActionBtn(String title, String hex, double minWidth) {
        Button b = new Button(title);
        b.setPrefHeight(30);
        b.setMinWidth(minWidth);
        b.setStyle("-fx-background-color:" + hex + ";-fx-text-fill:white;-fx-font-size:11px;"
                + "-fx-font-weight:bold;-fx-padding:0 9;-fx-background-radius:8;-fx-cursor:hand;");
        attachHoverScale(b, 1.03);
        return b;
    }

    // ---------------- LOGOUT ----------------

    private void logout() {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Logout");
        confirm.setHeaderText("Logout from Veterinarian Dashboard?");
        confirm.setContentText("Your session will be cleared and you will return to the login selection screen.");
        confirm.showAndWait().ifPresent(res -> {
            if (res == ButtonType.OK) {
                myAppointments.clear();
                myRecords.clear();
                myPatients.clear();
                notifiedIncomingCallIds.clear();
                currentUser = null;
                RescueReportController.logoutToLogin(primaryStage, controller::stopAutoRefresh);
            }
        });
    }

    // ---------------- HELPERS ----------------

    private <T> TableColumn<T, String> col(String title, double prefW, java.util.function.Function<T, String> fn) {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setPrefWidth(prefW);
        c.setCellValueFactory(d -> new SimpleStringProperty(safe(fn.apply(d.getValue()))));
        return c;
    }

    private VBox whiteCard(Node... children) {
        VBox box = new VBox(12, children);
        box.setPadding(new Insets(18));
        box.setStyle("-fx-background-color:white;-fx-background-radius:14;-fx-border-color:#CDE7DB;-fx-border-radius:14;");
        return box;
    }

    private TextField styledField(String prompt, String value) {
        TextField tf = new TextField(value == null ? "" : value);
        tf.setPromptText(prompt);
        tf.setPrefHeight(36);
        tf.setPrefWidth(260);
        return tf;
    }

    private String resolveDoctorName() {
        UserProfile p = SessionManager.getInstance().getCurrentProfile();
        if (p != null && p.getDisplayName() != null && !p.getDisplayName().isBlank()) return p.getDisplayName();
        String dn = SessionManager.getInstance().getDisplayName();
        if (dn != null && !dn.isBlank()) return dn;
        return currentUser != null && !currentUser.isBlank() ? currentUser : "Veterinarian";
    }

    private void showMessage(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private static boolean contains(String hay, String q) {
        return hay != null && hay.toLowerCase(Locale.ROOT).contains(q);
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
