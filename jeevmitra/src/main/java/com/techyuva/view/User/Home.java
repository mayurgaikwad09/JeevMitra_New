package com.techyuva.view.User;

import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SearchService;
import com.techyuva.Services.SessionManager;
import com.techyuva.controller.AppointmentController;
import com.techyuva.controller.EmergencyContactController;
import com.techyuva.controller.LocationController;
import com.techyuva.controller.rescuecontroller.RescueReportController;
import com.techyuva.dao.PetDao;
import com.techyuva.model.Appointment;
import com.techyuva.model.EmergencyContact;
import com.techyuva.model.LocationInfo;
import com.techyuva.model.PetRecord;
import com.techyuva.model.SearchResultItem;
import com.techyuva.model.SearchResultItem.Category;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.FileChooser;
import javafx.scene.control.ScrollPane;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class Home extends Application {
    Scene sc;

    public  Home(Scene sc ){
        this.sc=sc;

    }

    public static Stage primaryStage;
    public static String currentUser = "Mayur";   // dusryacha login page pude ithe user cha naav set karel

    public static Home instance;        // Sidebar madhun logout sathi
    public static Scene homeScene;      // static: konatyahi page madhun dashboard var yeta yeil
    public static Runnable backtoHome;

    private static final AppointmentController incomingCallController = new AppointmentController();
    private static final java.util.Set<String> notifiedUserIncomingCallIds = new java.util.HashSet<>();
    private VBox incomingCallBannerBox;
    private VBox upcomingAppointmentsBox;
    private Label upcomingAppointmentsStatus;
    private final PetDao petDao = new PetDao();
    private final java.util.List<PetRecord> loadedDashboardPets = new java.util.ArrayList<>();
    private final java.util.Map<String, HBox> myPetCardNodes = new java.util.LinkedHashMap<>();
    private VBox myPetsListBox;
    private String lastLoadedPetsUid = "";
    private SearchService activeSearchService;
    private Timeline bannerSlideshow;
    private FadeTransition bannerFadeIn;
    private FadeTransition bannerFadeOut;

    private void stopBannerSlideshow() {
        if (bannerSlideshow != null) {
            bannerSlideshow.stop();
        }
        if (bannerFadeIn != null) {
            bannerFadeIn.stop();
        }
        if (bannerFadeOut != null) {
            bannerFadeOut.stop();
        }
    }

    public static void stopIncomingCallPoller() {
        incomingCallController.stopAutoRefresh();
        notifiedUserIncomingCallIds.clear();
    }

    @Override
    public void start(Stage arg0) throws Exception {
        instance = this;
        primaryStage = arg0;
        primaryStage.setTitle("JeevMitra");
        com.techyuva.view.Login.NavigationManager.fitStageToScreen(primaryStage);
        showDashboard();
        primaryStage.show();
    }

    // ---------- DASHBOARD DAKHVA ----------
    // Dusryane banavlela login page, login yashasvi zalyavar he 2 oli call karel:
    //     Home.currentUser = "user cha naav";
    //     Home.instance.showDashboard();
    public void showDashboard() {
        // Build the dashboard only once so returning from another page does not
        // recreate the layout or reset its state.
        if (homeScene == null) {
            buildHome();
        } else {
            String curUid = SessionManager.getInstance().getCurrentUser();
            String safeUid = curUid == null ? "" : curUid.trim();
            if (!safeUid.equals(lastLoadedPetsUid)) {
                loadedDashboardPets.clear();
                refreshMyPets();
            }
        }
        com.techyuva.Services.FeedingAlarmService.getInstance().restoreFutureAlarmsFromFirestore();
        primaryStage.setScene(homeScene);
        startIncomingCallMonitoring();
    }

    // Open the Book Appointment page from any dashboard action.
    public void openAppointmentPage() {
        if (primaryStage != null) {
            primaryStage.setScene(
                new AppointmentPage().getAppointmentScene(backtoHome)
            );
        }
    }

    // ---------- DASHBOARD ----------
    public void buildHome() {

        // =====================================================
        //  1. SIDEBAR  (Sidebar.java madhe ekda banvla ahe, sagle pages madhe vaparla jato)
        // =====================================================

        VBox sidebar = Sidebar.create("Dashboard");

        // =====================================================
        //  2. TOP BAR (search + bell + profile)
        // =====================================================

        Image imgSearch = loadImage("/assets/icons/gray/search.png");
        ImageView ivSearch = new ImageView(imgSearch);
        ivSearch.setFitHeight(20);
        ivSearch.setFitWidth(20);

        TextField tfSearch = new TextField();
        tfSearch.setPromptText("Search anything...");
        tfSearch.setStyle(
            "-fx-background-color:transparent;" +
            "-fx-border-color:transparent;" +
            "-fx-font-size:15px;" +
            "-fx-text-fill:#153F36;" +
            "-fx-prompt-text-fill:#668078;" +
            "-fx-padding:0;" +
            "-fx-focus-color:transparent;" +
            "-fx-faint-focus-color:transparent;"
        );
        HBox.setHgrow(tfSearch, Priority.ALWAYS);

        HBox hbSearch = new HBox(12, ivSearch, tfSearch);
        hbSearch.setAlignment(Pos.CENTER_LEFT);
        hbSearch.setPadding(new Insets(12, 18, 12, 18));
        hbSearch.setMaxWidth(Double.MAX_VALUE);
        hbSearch.setStyle(
            "-fx-background-color:white;" +
            "-fx-background-radius:20px;" +
            "-fx-border-color:#DCEAE5;" +
            "-fx-border-radius:20px;"
        );
        HBox.setHgrow(hbSearch, Priority.ALWAYS);
        tfSearch.focusedProperty().addListener((obs, o, focused) ->
            hbSearch.setStyle(
                "-fx-background-color:white;" +
                "-fx-background-radius:20px;" +
                "-fx-border-color:" + (focused ? "#145A43" : "#DCEAE5") + ";" +
                "-fx-border-width:" + (focused ? "1.6px" : "1px") + ";" +
                "-fx-border-radius:20px;"
            )
        );

        final SearchService searchService = new SearchService();

        Image imgTopUser = loadImage("/assets/img/user.png");
        ImageView ivTopUser = new ImageView(imgTopUser);
        ivTopUser.setFitHeight(38);
        ivTopUser.setFitWidth(38);
        ivTopUser.setClip(new Circle(19, 19, 19));

        HBox hbTop = new HBox(15, hbSearch, ivTopUser);
        hbTop.setAlignment(Pos.CENTER_LEFT);

        // =====================================================
        //  3. BANNER (Automatic 4-image local crossfade slideshow)
        // =====================================================

        final double bannerW = 700;
        final double bannerH = 180;

        String[] bannerPaths = {
            "/images/welcome_dog_cat.jpg",
            "/images/welcome_vet_care.jpg",
            "/images/welcome_rescued_dog.jpg",
            "/images/welcome_loving_pet.jpg"
        };
        double[] bannerYAnchors = { 0.75, 0.82, 0.42, 0.48 };

        List<Image> bannerImages = new ArrayList<>();
        List<Double> activeAnchors = new ArrayList<>();
        for (int i = 0; i < bannerPaths.length; i++) {
            try (InputStream is = getClass().getResourceAsStream(bannerPaths[i])) {
                if (is != null) {
                    Image loaded = new Image(is);
                    if (!loaded.isError() && loaded.getWidth() > 0 && loaded.getHeight() > 0) {
                        bannerImages.add(loaded);
                        activeAnchors.add(bannerYAnchors[i]);
                    } else {
                        System.err.println("[BannerSlideshow] Failed to decode image: " + bannerPaths[i]);
                    }
                } else {
                    System.err.println("[BannerSlideshow] Missing resource: " + bannerPaths[i]);
                }
            } catch (Exception ex) {
                System.err.println("[BannerSlideshow] Error loading " + bannerPaths[i] + ": " + ex.getMessage());
            }
        }
        if (bannerImages.isEmpty()) {
            bannerImages.add(loadImage("/assets/img/vbox4.png"));
            activeAnchors.add(0.5);
        }

        ImageView bannerBack = new ImageView();
        bannerBack.setFitWidth(bannerW);
        bannerBack.setFitHeight(bannerH);
        bannerBack.setPreserveRatio(false);
        bannerBack.setSmooth(true);
        bannerBack.setOpacity(0.0);

        ImageView bannerFront = new ImageView();
        bannerFront.setFitWidth(bannerW);
        bannerFront.setFitHeight(bannerH);
        bannerFront.setPreserveRatio(false);
        bannerFront.setSmooth(true);
        applyBannerViewport(bannerFront, bannerImages.get(0), bannerW, bannerH, activeAnchors.get(0));

        StackPane bannerImgLayer = new StackPane(bannerBack, bannerFront);
        bannerImgLayer.setPrefSize(bannerW, bannerH);
        bannerImgLayer.setMaxSize(bannerW, bannerH);
        bannerImgLayer.setMinSize(bannerW, bannerH);
        Rectangle clipBanner = new Rectangle(bannerW, bannerH);
        clipBanner.setArcWidth(30);
        clipBanner.setArcHeight(30);
        bannerImgLayer.setClip(clipBanner);

        // Subtle left-only soft gradient behind greeting text; fully transparent across center & right
        Region bannerOverlay = new Region();
        bannerOverlay.setPrefSize(bannerW, bannerH);
        bannerOverlay.setMaxSize(bannerW, bannerH);
        bannerOverlay.setMinSize(bannerW, bannerH);
        bannerOverlay.setStyle(
            "-fx-background-color:linear-gradient(to right, rgba(6,78,59,0.52) 0%, " +
            "rgba(6,78,59,0.22) 32%, rgba(6,78,59,0.0) 58%);" +
            "-fx-background-radius:15px;"
        );
        bannerOverlay.setMouseTransparent(true);

        Text tHello = new Text("Hello, " + currentUser + "!");
        tHello.setStyle("-fx-font-size:30px;-fx-font-weight:bold;");
        tHello.setFill(Color.WHITE);

        Text tHelloSub = new Text("Together for a healthier and happier world");
        tHelloSub.setStyle("-fx-font-size:14px;");
        tHelloSub.setFill(Color.WHITE);

        VBox vbBannerText = new VBox(4, tHello, tHelloSub);
        vbBannerText.setAlignment(Pos.CENTER_LEFT);
        vbBannerText.setPadding(new Insets(0, 0, 0, 30));

        StackPane banner = new StackPane(bannerImgLayer, bannerOverlay, vbBannerText);
        banner.setAlignment(Pos.CENTER_LEFT);
        banner.setMaxWidth(bannerW);
        banner.setPrefSize(bannerW, bannerH);

        // Prevent duplicate Timeline instances if buildHome() is ever invoked again
        stopBannerSlideshow();
        if (bannerImages.size() > 1) {
            final ImageView[] frontRef = { bannerFront };
            final ImageView[] backRef = { bannerBack };
            final int[] slideIndex = { 0 };

            bannerSlideshow = new Timeline(new KeyFrame(Duration.seconds(2.8), ev -> {
                if (bannerImages.size() < 2) return;
                int nextIdx = (slideIndex[0] + 1) % bannerImages.size();
                slideIndex[0] = nextIdx;

                ImageView incoming = backRef[0];
                ImageView outgoing = frontRef[0];
                applyBannerViewport(incoming, bannerImages.get(nextIdx), bannerW, bannerH, activeAnchors.get(nextIdx));
                incoming.setOpacity(0.0);
                incoming.toFront();

                if (bannerFadeIn != null) bannerFadeIn.stop();
                if (bannerFadeOut != null) bannerFadeOut.stop();

                bannerFadeIn = new FadeTransition(Duration.millis(500), incoming);
                bannerFadeIn.setFromValue(0.0);
                bannerFadeIn.setToValue(1.0);
                bannerFadeIn.setInterpolator(Interpolator.EASE_BOTH);

                bannerFadeOut = new FadeTransition(Duration.millis(500), outgoing);
                bannerFadeOut.setFromValue(outgoing.getOpacity());
                bannerFadeOut.setToValue(0.0);
                bannerFadeOut.setInterpolator(Interpolator.EASE_BOTH);

                bannerFadeIn.setOnFinished(done -> {
                    frontRef[0] = incoming;
                    backRef[0] = outgoing;
                });
                bannerFadeIn.play();
                bannerFadeOut.play();
            }));
            bannerSlideshow.setCycleCount(Timeline.INDEFINITE);
            bannerSlideshow.play();

            // Lifecycle: stop on dispose/close and pause when away from Dashboard
            banner.sceneProperty().addListener((obs, oldScene, newScene) -> {
                if (newScene == null) {
                    stopBannerSlideshow();
                } else if (bannerSlideshow != null && bannerSlideshow.getStatus() != Timeline.Status.RUNNING) {
                    bannerSlideshow.play();
                }
            });
            if (primaryStage != null) {
                primaryStage.sceneProperty().addListener((obs, oldScene, newScene) -> {
                    if (newScene == homeScene) {
                        if (bannerSlideshow != null && bannerSlideshow.getStatus() != Timeline.Status.RUNNING) {
                            bannerSlideshow.play();
                        }
                    } else {
                        stopBannerSlideshow();
                    }
                });
                primaryStage.showingProperty().addListener((obs, wasShowing, isShowing) -> {
                    if (!isShowing) {
                        stopBannerSlideshow();
                    }
                });
            }
        }

        // =====================================================
        //  4. REPORT AN INJURED ANIMAL
        // =====================================================

        Text reportTitle = new Text("🐾 Report an Injured Animal");
        reportTitle.setStyle("-fx-font-size:20px;-fx-font-weight:bold;");
        reportTitle.setFill(Color.web("#064E3B"));

        Text reportAction = new Text("+ Report");
        reportAction.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-cursor:hand;");
        reportAction.setFill(Color.web("#1e6b4f"));
        Region reportHeadSpace = new Region();
        HBox.setHgrow(reportHeadSpace, Priority.ALWAYS);
        HBox reportHeader = new HBox(10, reportTitle, reportHeadSpace, reportAction);
        reportHeader.setAlignment(Pos.CENTER_LEFT);

        Label photoLabel = new Label("📸 Pet Photo");
        photoLabel.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#245B4B;");

        ImageView petPhotoPreview = new ImageView();
        petPhotoPreview.setFitWidth(150);
        petPhotoPreview.setFitHeight(110);
        petPhotoPreview.setPreserveRatio(true);
        StackPane photoPreviewBox = new StackPane(petPhotoPreview);
        photoPreviewBox.setAlignment(Pos.CENTER);
        photoPreviewBox.setPrefSize(170, 125);
        photoPreviewBox.setMinSize(170, 125);
        photoPreviewBox.setStyle("-fx-background-color:#F4FBF7;-fx-border-color:#BFD9CD;-fx-border-style:dashed;-fx-border-radius:12px;-fx-background-radius:12px;");
        Label photoPlaceholder = new Label("Image preview");
        photoPlaceholder.setStyle("-fx-text-fill:#668078;-fx-font-size:12px;");
        photoPreviewBox.getChildren().add(photoPlaceholder);
        petPhotoPreview.setPreserveRatio(true);
        petPhotoPreview.setSmooth(true);

        Button uploadImageButton = new Button("+ Upload Image");
        uploadImageButton.setStyle("-fx-background-color:#1e6b4f;-fx-text-fill:white;-fx-background-radius:8px;-fx-cursor:hand;-fx-padding:8px 14px;");
        final java.io.File[] selectedPetImage = new java.io.File[1];
        uploadImageButton.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Choose Pet Photo");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Image Files", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.webp"));
            java.io.File file = chooser.showOpenDialog(primaryStage);
            if (file != null) {
                String validationErr = CloudinaryService.validateImageFile(file);
                if (validationErr != null) {
                    new Alert(Alert.AlertType.ERROR, validationErr).showAndWait();
                    return;
                }
                try {
                    Image chosen = new Image(file.toURI().toString());
                    if (chosen.isError()) throw new IllegalArgumentException("Invalid image");
                    selectedPetImage[0] = file;
                    petPhotoPreview.setImage(chosen);
                    photoPlaceholder.setVisible(false);
                } catch (Exception ex) {
                    new Alert(Alert.AlertType.ERROR, "Could not open this image. Please choose another image.").showAndWait();
                }
            }
        });

        VBox photoColumn = new VBox(12, photoLabel, photoPreviewBox, uploadImageButton);
        photoColumn.setAlignment(Pos.TOP_LEFT);
        photoColumn.setPrefWidth(200);

        Label injuryLabel = new Label("🩹 Injury Details");
        injuryLabel.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#245B4B;");
        ComboBox<String> injuryType = new ComboBox<>();
        injuryType.getItems().addAll(RescueReportController.INJURY_TYPES);
        injuryType.setPromptText("Select Injury Type");
        injuryType.setMaxWidth(Double.MAX_VALUE);
        injuryType.setPrefHeight(38);
        injuryType.setStyle("-fx-background-color:#F8FCFA;-fx-border-color:#DCEAE5;-fx-background-radius:8px;-fx-border-radius:8px;");

        TextArea injuryDescription = new TextArea();
        injuryDescription.setPromptText("Describe the animal's injury...");
        injuryDescription.setWrapText(true);
        injuryDescription.setPrefRowCount(3);
        injuryDescription.setPrefHeight(82);
        injuryDescription.setMaxWidth(Double.MAX_VALUE);
        injuryDescription.setStyle("-fx-control-inner-background:#F8FCFA;-fx-border-color:#DCEAE5;-fx-border-radius:8px;-fx-background-radius:8px;");

        Label locationLabel = new Label("📍 Animal Location");
        locationLabel.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#245B4B;");
        TextField locationField = new TextField();
        locationField.setPromptText("Enter address/area or detect location");
        locationField.setPrefHeight(36);
        locationField.setMaxWidth(Double.MAX_VALUE);
        locationField.setStyle("-fx-background-color:#F8FCFA;-fx-border-color:#DCEAE5;-fx-background-radius:8px;-fx-border-radius:8px;-fx-padding:6px 10px;");

        ProgressIndicator locSpinner = new ProgressIndicator();
        locSpinner.setPrefSize(16, 16);
        locSpinner.setMaxSize(16, 16);
        locSpinner.setVisible(false);
        locSpinner.setManaged(false);

        Label locationStatus = new Label("Click Add Location to detect once or type manually.");
        locationStatus.setWrapText(true);
        locationStatus.setStyle("-fx-font-size:10.5px;-fx-text-fill:#668078;");

        LocationController locationController = new LocationController();
        Button locationButton = new Button("📍 Add Location");
        locationButton.setStyle("-fx-background-color:#E4F6EE;-fx-text-fill:#1e6b4f;-fx-font-weight:bold;-fx-background-radius:9px;-fx-cursor:hand;-fx-padding:8px 12px;");
        locationButton.setOnAction(e -> {
            Alert permission = new Alert(Alert.AlertType.CONFIRMATION);
            permission.setTitle("Location Permission");
            permission.setHeaderText("Allow JeevMitra to detect your current location?");
            permission.setContentText("Your location will be checked once to fill in the Animal Location field.");
            ButtonType allowBtn = new ButtonType("Allow Once", ButtonBar.ButtonData.OK_DONE);
            ButtonType manualBtn = new ButtonType("Enter Manually", ButtonBar.ButtonData.CANCEL_CLOSE);
            permission.getButtonTypes().setAll(allowBtn, manualBtn);

            if (permission.showAndWait().orElse(manualBtn) != allowBtn) {
                locationStatus.setStyle("-fx-font-size:10.5px;-fx-text-fill:#668078;");
                locationStatus.setText("Location permission denied. Enter the address manually.");
                locationField.requestFocus();
                return;
            }

            locationButton.setDisable(true);
            locSpinner.setVisible(true);
            locSpinner.setManaged(true);
            locationStatus.setStyle("-fx-font-size:10.5px;-fx-font-weight:bold;-fx-text-fill:#176B4D;");
            locationStatus.setText("Detecting your current location...");

            locationController.detectCurrentLocation()
                    .whenComplete((result, err) -> Platform.runLater(() -> {
                        locationButton.setDisable(false);
                        locSpinner.setVisible(false);
                        locSpinner.setManaged(false);

                        if (err != null || result == null || !result.success()) {
                            String msg = result != null && result.message() != null
                                    ? result.message()
                                    : "Could not detect your current location. Enter the location manually.";
                            locationStatus.setStyle("-fx-font-size:10.5px;-fx-text-fill:#B91C1C;");
                            locationStatus.setText("Location unavailable — enter manually.");
                            Alert alert = new Alert(Alert.AlertType.WARNING);
                            alert.setTitle("Location Not Detected");
                            alert.setHeaderText("Could not detect current location");
                            alert.setContentText(msg);
                            alert.showAndWait();
                            locationField.requestFocus();
                            return;
                        }

                        LocationInfo info = result.locationInfo();
                        locationField.setText(info.getFormattedAddress());
                        locationStatus.setStyle("-fx-font-size:10.5px;-fx-text-fill:#176B4D;");
                        locationStatus.setText(String.format(
                                "Detected: %s (%.4f, %.4f) — editable.",
                                info.getFormattedAddress(), info.getLatitude(), info.getLongitude()));
                    }));
        });

        HBox locationInputRow = new HBox(8, locationField, locationButton);
        HBox.setHgrow(locationField, Priority.ALWAYS);
        locationInputRow.setAlignment(Pos.CENTER_LEFT);

        HBox locationStatusRow = new HBox(6, locSpinner, locationStatus);
        locationStatusRow.setAlignment(Pos.CENTER_LEFT);

        VBox injuryColumn = new VBox(10, injuryLabel, injuryType, injuryDescription, locationLabel, locationInputRow, locationStatusRow);
        injuryColumn.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(injuryColumn, Priority.ALWAYS);

        HBox reportColumns = new HBox(24, photoColumn, injuryColumn);
        reportColumns.setAlignment(Pos.TOP_LEFT);

        ProgressIndicator reportSpinner = new ProgressIndicator();
        reportSpinner.setPrefSize(18, 18);
        reportSpinner.setMaxSize(18, 18);
        Label reportLoadingLabel = new Label("Uploading photo to Cloudinary & saving report...");
        reportLoadingLabel.setStyle("-fx-text-fill:#176B4D;-fx-font-weight:bold;-fx-font-size:12px;");
        HBox reportLoadingBar = new HBox(10, reportSpinner, reportLoadingLabel);
        reportLoadingBar.setAlignment(Pos.CENTER_LEFT);
        reportLoadingBar.setVisible(false);
        reportLoadingBar.setManaged(false);

        RescueReportController rescueController = new RescueReportController();
        Button submitReportButton = new Button("🚨 Submit Rescue Report");
        submitReportButton.setStyle("-fx-background-color:#176B4D;-fx-text-fill:white;-fx-font-size:14px;-fx-font-weight:bold;-fx-background-radius:10px;-fx-cursor:hand;-fx-padding:12px 20px;");
        submitReportButton.setMaxWidth(Double.MAX_VALUE);
        submitReportButton.setOnAction(e -> {
            if (!SessionManager.getInstance().isAuthenticated()) {
                new Alert(Alert.AlertType.ERROR, "Please sign in before submitting a rescue report.").showAndWait();
                return;
            }
            String enteredLocation = locationField.getText() == null ? "" : locationField.getText().trim();
            String validationErr = RescueReportController.validateSubmission(
                    selectedPetImage[0], injuryType.getValue(), injuryDescription.getText(), enteredLocation);
            if (validationErr != null) {
                new Alert(Alert.AlertType.WARNING, validationErr).showAndWait();
                return;
            }
            submitReportButton.setDisable(true);
            uploadImageButton.setDisable(true);
            locationButton.setDisable(true);
            reportLoadingBar.setVisible(true);
            reportLoadingBar.setManaged(true);

            rescueController.submitRescueReport(
                    selectedPetImage[0],
                    injuryType.getValue(),
                    injuryDescription.getText(),
                    enteredLocation
            ).whenComplete((savedReport, error) -> Platform.runLater(() -> {
                submitReportButton.setDisable(false);
                uploadImageButton.setDisable(false);
                locationButton.setDisable(false);
                reportLoadingBar.setVisible(false);
                reportLoadingBar.setManaged(false);

                if (error != null) {
                    Alert errAlert = new Alert(Alert.AlertType.ERROR);
                    errAlert.setTitle("Rescue Report Failed");
                    errAlert.setHeaderText("Could not submit rescue report");
                    errAlert.setContentText(FirebaseAuthService.extractUserMessage(error));
                    errAlert.showAndWait();
                    return;
                }

                // Clear form only after verified success
                selectedPetImage[0] = null;
                petPhotoPreview.setImage(null);
                photoPlaceholder.setVisible(true);
                injuryType.getSelectionModel().clearSelection();
                injuryType.setValue(null);
                injuryDescription.clear();
                locationField.clear();
                locationStatus.setText("Click Add Location to detect once or type manually.");
                searchService.refreshRescueReportsAsync(rescueController);

                Alert confirmation = new Alert(Alert.AlertType.INFORMATION);
                confirmation.setTitle("Rescue Report");
                confirmation.setHeaderText("Rescue Report Submitted Successfully!");
                confirmation.setContentText("Report ID: " + savedReport.getReportId()
                        + "\nStatus: " + savedReport.getStatus()
                        + "\n\nYour report is now available to the Admin Dashboard and approved Rescue Team members.");
                confirmation.showAndWait();
            }));
        });

        VBox reportSection = new VBox(14, reportHeader, reportColumns, reportLoadingBar, submitReportButton);
        reportSection.setPadding(new Insets(20));
        reportSection.setMaxWidth(Double.MAX_VALUE);
        reportSection.setStyle("-fx-background-color:white;-fx-border-color:#DCEAE5;-fx-border-radius:16px;-fx-background-radius:16px;");

        // =====================================================
        //  5. UPCOMING APPOINTMENTS (live synced from Firestore appointments)
        // =====================================================

        Text tStripTitle = new Text("Upcoming Appointments");
        tStripTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;");
        tStripTitle.setFill(Color.web("#064E3B"));

        Button btnRefreshApts = new Button("↻ Refresh");
        btnRefreshApts.setStyle(
            "-fx-background-color:#E4F6EE;-fx-text-fill:#1e6b4f;-fx-font-size:12px;" +
            "-fx-font-weight:bold;-fx-background-radius:8px;-fx-padding:4px 10px;-fx-cursor:hand;"
        );
        btnRefreshApts.setOnAction(e -> {
            com.techyuva.Services.FirestoreRequestGuard.getInstance()
                    .invalidateScope(Appointment.COLLECTION_APPOINTMENTS);
            loadDashboardAppointments();
        });

        Text tViewAll = new Text("View All");
        tViewAll.setStyle("-fx-font-size:14px;-fx-cursor:hand;");
        tViewAll.setFill(Color.web("#1e6b4f"));

        Region spaceStrip1 = new Region();
        HBox.setHgrow(spaceStrip1, Priority.ALWAYS);

        HBox hbStripHead = new HBox(10, tStripTitle, spaceStrip1, btnRefreshApts, tViewAll);
        hbStripHead.setAlignment(Pos.CENTER_LEFT);

        upcomingAppointmentsStatus = new Label("Loading your appointments...");
        upcomingAppointmentsStatus.setStyle("-fx-font-size:12px;-fx-text-fill:#668078;");
        upcomingAppointmentsBox = new VBox(10, upcomingAppointmentsStatus);

        VBox strip = new VBox(12, hbStripHead, upcomingAppointmentsBox);
        strip.setPadding(new Insets(16));
        strip.setMaxWidth(Double.MAX_VALUE);
        strip.setStyle(
            "-fx-background-color:white;" +
            "-fx-border-color:#DCEAE5;" +
            "-fx-border-radius:14px;" +
            "-fx-background-radius:14px;"
        );

        // =====================================================
        //  6. CENTER DASHBOARD
        // =====================================================

        incomingCallBannerBox = new VBox(8);
        incomingCallBannerBox.setVisible(false);
        incomingCallBannerBox.setManaged(false);

        VBox dashboard = new VBox(18, hbTop, incomingCallBannerBox, banner, reportSection, strip);
        dashboard.setAlignment(Pos.TOP_LEFT);
        dashboard.setPadding(new Insets(20));
        dashboard.setMinWidth(0);
        dashboard.setPrefWidth(Region.USE_COMPUTED_SIZE);
        dashboard.setMaxWidth(Double.MAX_VALUE);
        dashboard.setFillWidth(true);
        dashboard.setStyle("-fx-background-color:#F7FCFA;");

        // Center content scrolls vertically so the full report and appointments remain accessible.
        ScrollPane centerScroll = new ScrollPane(dashboard);
        centerScroll.setFitToWidth(true);
        centerScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        centerScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        centerScroll.setMinWidth(0);
        centerScroll.setStyle("-fx-background:#F7FCFA;-fx-background-color:#F7FCFA;-fx-padding:0;");
        Sidebar.makeVerticalScrollBarSlim(centerScroll);

        // =====================================================
        //  7. RIGHT SIDE : QUICK ACTIONS
        // =====================================================

        Text tQuick = new Text("Quick Actions");
        tQuick.setStyle("-fx-font-size:20px;-fx-font-weight:bold;");
        tQuick.setFill(Color.web("#064E3B"));

        // ---------- ACTION 1 ----------
        Image imgQ1 = loadImage("/assets/icons/green/paw.png");
        ImageView ivQ1 = new ImageView(imgQ1);
        ivQ1.setFitHeight(20);
        ivQ1.setFitWidth(20);

        Text tQ1 = new Text("Scan Your Pet");
        tQ1.setStyle("-fx-font-size:13px;");
        tQ1.setFill(Color.web("#245B4B"));

        HBox hbQ1 = new HBox(12, ivQ1, tQ1);
        hbQ1.setAlignment(Pos.CENTER_LEFT);
        hbQ1.setPadding(new Insets(9, 10, 9, 10));
        hbQ1.setStyle("-fx-background-color:#F4FBF7;-fx-background-radius:10px;");

        // ---------- ACTION 2 ----------
        Image imgQ2 = loadImage("/assets/icons/green/calendar.png");
        ImageView ivQ2 = new ImageView(imgQ2);
        ivQ2.setFitHeight(20);
        ivQ2.setFitWidth(20);

        Text tQ2 = new Text("Book Vet Appointment");
        tQ2.setStyle("-fx-font-size:13px;");
        tQ2.setFill(Color.web("#245B4B"));

        HBox hbQ2 = new HBox(12, ivQ2, tQ2);
        hbQ2.setAlignment(Pos.CENTER_LEFT);
        hbQ2.setPadding(new Insets(9, 10, 9, 10));
        hbQ2.setStyle("-fx-background-color:#F4FBF7;-fx-background-radius:10px;");

        // ---------- ACTION 3 ----------
        Image imgQ3 = loadImage("/assets/icons/green/warning.png");
        ImageView ivQ3 = new ImageView(imgQ3);
        ivQ3.setFitHeight(20);
        ivQ3.setFitWidth(20);

        Text tQ3 = new Text("Report an Injured Animal");
        tQ3.setStyle("-fx-font-size:13px;");
        tQ3.setFill(Color.web("#245B4B"));

        HBox hbQ3 = new HBox(12, ivQ3, tQ3);
        hbQ3.setAlignment(Pos.CENTER_LEFT);
        hbQ3.setPadding(new Insets(9, 10, 9, 10));
        hbQ3.setStyle("-fx-background-color:#F4FBF7;-fx-background-radius:10px;");

        // ---------- ACTION 4 ----------
        Image imgQ4 = loadImage("/assets/icons/green/heart.png");
        ImageView ivQ4 = new ImageView(imgQ4);
        ivQ4.setFitHeight(20);
        ivQ4.setFitWidth(20);

        Text tQ4 = new Text("Find a Pet for Adoption");
        tQ4.setStyle("-fx-font-size:13px;");
        tQ4.setFill(Color.web("#245B4B"));

        HBox hbQ4 = new HBox(12, ivQ4, tQ4);
        hbQ4.setAlignment(Pos.CENTER_LEFT);
        hbQ4.setPadding(new Insets(9, 10, 9, 10));
        hbQ4.setStyle("-fx-background-color:#F4FBF7;-fx-background-radius:10px;");

        // ---------- QUICK ACTIONS BOX ----------
        VBox quick = new VBox(8, tQuick, hbQ1, hbQ2, hbQ3, hbQ4);
        quick.setPadding(new Insets(14));
        quick.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(quick, new Insets(20, 0, 0, 0));

        quick.setStyle(
            "-fx-background-color:white;" +
            "-fx-border-color:#DCEAE5;" +
            "-fx-border-radius:14px;" +
            "-fx-background-radius:14px;"
        );

        // =====================================================
        //  8. RIGHT SIDE : MY PETS (Live from Firestore pets)
        // =====================================================
        Text tMyPets = new Text("My Pets");
        tMyPets.setStyle("-fx-font-size:20px;-fx-font-weight:bold;");
        tMyPets.setFill(Color.web("#064E3B"));

        Text tAddPet = new Text("+ Add Pet");
        tAddPet.setStyle("-fx-font-size:13px;-fx-cursor:hand;");
        tAddPet.setFill(Color.web("#1e6b4f"));

        Region spaceMyPets = new Region();
        HBox.setHgrow(spaceMyPets, Priority.ALWAYS);

        HBox hbMyPetsHead = new HBox(10, tMyPets, spaceMyPets, tAddPet);
        hbMyPetsHead.setAlignment(Pos.CENTER_LEFT);

        myPetsListBox = new VBox(4);
        myPetsListBox.setMaxWidth(Double.MAX_VALUE);
        Label loadingPetsLbl = new Label("Loading your pets...");
        loadingPetsLbl.setStyle("-fx-font-size:12px;-fx-text-fill:#668078;-fx-padding:6 0 4 0;");
        myPetsListBox.getChildren().add(loadingPetsLbl);

        // ---------- MY PETS BOX ----------
        VBox myPets = new VBox(6, hbMyPetsHead, myPetsListBox);
        myPets.setPadding(new Insets(14));
        myPets.setMaxWidth(Double.MAX_VALUE);
        myPets.setStyle(
            "-fx-background-color:white;" +
            "-fx-border-color:#DCEAE5;" +
            "-fx-border-radius:14px;" +
            "-fx-background-radius:14px;"
        );

        // =====================================================
        //  8B. RIGHT SIDE : EMERGENCY HELP
        // =====================================================

        ImageView ivEmergency = new ImageView(loadImage("/assets/icons/white/warning.png"));
        ivEmergency.setFitHeight(22);
        ivEmergency.setFitWidth(22);

        StackPane boxEmergency = new StackPane(ivEmergency);
        boxEmergency.setPrefSize(42, 42);
        boxEmergency.setMinSize(42, 42);
        boxEmergency.setMaxSize(42, 42);
        boxEmergency.setStyle("-fx-background-color:#e74c3c;-fx-background-radius:21px;");

        Text tEmergencyTitle = new Text("Emergency Help");
        tEmergencyTitle.setStyle("-fx-font-size:17px;-fx-font-weight:bold;");
        tEmergencyTitle.setFill(Color.web("#B03A2E"));

        Text tEmergencySub = new Text("Loading emergency contact...");
        tEmergencySub.setStyle("-fx-font-size:12px;");
        tEmergencySub.setFill(Color.web("#8E4A44"));

        VBox vbEmergencyText = new VBox(3, tEmergencyTitle, tEmergencySub);

        HBox hbEmergencyTop = new HBox(14, boxEmergency, vbEmergencyText);
        hbEmergencyTop.setAlignment(Pos.BOTTOM_CENTER);

        Text tCall = new Text("Call Emergency Contact");
        tCall.setStyle("-fx-font-size:15px;-fx-font-weight:bold;");
        tCall.setFill(Color.WHITE);

        HBox hbCall = new HBox(tCall);
        hbCall.setAlignment(Pos.CENTER);
        hbCall.setPadding(new Insets(10));
        hbCall.setMaxWidth(Double.MAX_VALUE);
        hbCall.setStyle(
            "-fx-background-color:#D63031;" +
            "-fx-background-radius:12px;" +
            "-fx-cursor:hand;"
        );

        Text tCallInfo = new Text("Loading...");
        tCallInfo.setStyle("-fx-font-size:12px;");
        tCallInfo.setFill(Color.web("#8E4A44"));

        Text tAddEmergencyContact = new Text("+ Add Contact");
        tAddEmergencyContact.setStyle("-fx-font-size:11.5px;-fx-font-weight:bold;-fx-cursor:hand;");
        tAddEmergencyContact.setFill(Color.web("#145A43"));
        tAddEmergencyContact.setVisible(false);
        tAddEmergencyContact.setManaged(false);

        HBox hbCallInfo = new HBox(8, tCallInfo, tAddEmergencyContact);
        hbCallInfo.setAlignment(Pos.CENTER);

        // Secondary emergency assistance section (navigates to existing Report Rescue page)
        Region emergencyDivider = new Region();
        emergencyDivider.setPrefHeight(1);
        emergencyDivider.setMinHeight(1);
        emergencyDivider.setStyle("-fx-background-color:#F5B7B1;");

        Text tRescueAssist = new Text("Need immediate animal rescue assistance?");
        tRescueAssist.setStyle("-fx-font-size:11px;");
        tRescueAssist.setFill(Color.web("#8E4A44"));

        Button reportEmergencyBtn = new Button("Report Animal Emergency");
        reportEmergencyBtn.setMaxWidth(Double.MAX_VALUE);
        reportEmergencyBtn.setStyle(
            "-fx-background-color:white;" +
            "-fx-text-fill:#B03A2E;" +
            "-fx-font-size:12px;" +
            "-fx-font-weight:bold;" +
            "-fx-border-color:#F5B7B1;" +
            "-fx-border-radius:10px;" +
            "-fx-background-radius:10px;" +
            "-fx-padding:7px 10px;" +
            "-fx-cursor:hand;"
        );

        VBox emergencyAssistBox = new VBox(7, emergencyDivider, tRescueAssist, reportEmergencyBtn);
        emergencyAssistBox.setAlignment(Pos.CENTER);

        VBox emergency = new VBox(14, hbEmergencyTop, hbCall, hbCallInfo, emergencyAssistBox);
        emergency.setPadding(new Insets(14));
        emergency.setMaxWidth(Double.MAX_VALUE);
        emergency.setAlignment(Pos.BOTTOM_CENTER);
        emergency.setStyle(
            "-fx-background-color:#FDECEA;" +
            "-fx-border-color:#F5B7B1;" +
            "-fx-border-radius:14px;" +
            "-fx-background-radius:14px;"
        );

        // =====================================================
        //  9. RIGHT SIDE
        // =====================================================

        VBox rightSide = new VBox(16, quick, myPets, emergency);
        rightSide.setPrefWidth(290);
        rightSide.setMinWidth(250);
        rightSide.setMaxWidth(300);
        rightSide.setPadding(new Insets(10, 14, 10, 0));
        rightSide.setStyle("-fx-background-color:#F7FCFA;");

        // =====================================================
        //  10. MAIN LAYOUT
        // =====================================================

        // right side cha content jaast zala tr scroll hoto (chhotya window sathi)
        ScrollPane rightScroll = new ScrollPane(rightSide);
        rightScroll.setFitToWidth(true);
        rightScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        rightScroll.setPrefWidth(308);
        rightScroll.setMinWidth(255);
        rightScroll.setMaxWidth(315);
        rightScroll.setStyle("-fx-background:#F7FCFA;-fx-background-color:#F7FCFA;-fx-padding:0;");
        Sidebar.makeVerticalScrollBarSlim(rightScroll);

        HBox main = new HBox(0, sidebar, centerScroll, rightScroll);
        HBox.setHgrow(centerScroll, Priority.ALWAYS);
        main.setFillHeight(true);

        homeScene = com.techyuva.view.Login.NavigationManager.createSizedScene(main);

        // pages madhun parat dashboard var yenyasathi (Formpage/Aboutpage sarkhach)
        backtoHome = new Runnable() {
            @Override
            public void run() {
                primaryStage.setScene(homeScene);
            }
        };

        // =====================================================
        //  11. BUTTONS : click kele ki kuthe jaycha
        //      pratyek page chi vegli class ahe, ti scene deti
        // =====================================================

        // ---------- QUICK ACTIONS ----------
        hbQ1.setOnMouseClicked(e -> primaryStage.setScene(new HealthScanPage().getHealthScanScene(backtoHome)));
        hbQ2.setOnMouseClicked(e -> openAppointmentPage());
        hbQ3.setOnMouseClicked(e -> primaryStage.setScene(new RescuePage().getRescueScene(backtoHome)));
        hbQ4.setOnMouseClicked(e -> primaryStage.setScene(new AdoptionPage().getAdoptionScene(backtoHome)));

        // ---------- UPCOMING APPOINTMENT ----------
        tViewAll.setOnMouseClicked(e -> openAppointmentPage());

        // ---------- TOP BAR PROFILE PHOTO ----------
        ivTopUser.setOnMouseClicked(e -> primaryStage.setScene(new ProfilePage().getProfileScene(backtoHome)));

        // ---------- MY PETS ----------
        tAddPet.setOnMouseClicked(e -> primaryStage.setScene(new AddPetPage().getAddPetScene(backtoHome)));
        activeSearchService = searchService;
        refreshMyPets();

        // ---------- EMERGENCY HELP (Per-user users/{uid}: View -> Controller -> DAO -> Firestore) ----------
        final EmergencyContactController emergencyController = new EmergencyContactController();
        final EmergencyContact[] activeEmergencyContact = new EmergencyContact[1];

        Runnable applyEmptyEmergencyState = () -> {
            activeEmergencyContact[0] = null;
            tEmergencySub.setText("Emergency contact unavailable.");
            tCallInfo.setText("No contact saved");
            tAddEmergencyContact.setVisible(true);
            tAddEmergencyContact.setManaged(true);
            hbCall.setDisable(false);
        };

        java.util.function.Consumer<EmergencyContact> applySavedEmergencyState = contact -> {
            activeEmergencyContact[0] = contact;
            tEmergencySub.setText(contact.getContactName() + "\n" + contact.getPhoneNumber());
            tCallInfo.setText("Tap button to call, copy, or edit");
            tAddEmergencyContact.setVisible(false);
            tAddEmergencyContact.setManaged(false);
            hbCall.setDisable(false);
        };

        emergencyController.loadEmergencyContact()
                .whenComplete((result, err) -> Platform.runLater(() -> {
                    if (err != null || result == null) {
                        applyEmptyEmergencyState.run();
                        tCallInfo.setText("Unable to load contact");
                        return;
                    }
                    switch (result.status()) {
                        case FOUND -> applySavedEmergencyState.accept(result.contact());
                        case NOT_SET -> applyEmptyEmergencyState.run();
                        case ERROR -> {
                            applyEmptyEmergencyState.run();
                            tCallInfo.setText("Unable to load contact");
                        }
                    }
                }));

        tAddEmergencyContact.setOnMouseClicked(e -> EmergencyContactDialog.showSetOrEditDialog(
                primaryStage,
                null,
                emergencyController,
                applySavedEmergencyState,
                applyEmptyEmergencyState
        ));

        hbCall.setOnMouseClicked(e -> EmergencyContactDialog.showCallConfirmationDialog(
                primaryStage,
                activeEmergencyContact[0],
                emergencyController,
                applySavedEmergencyState,
                applyEmptyEmergencyState
        ));

        reportEmergencyBtn.setOnAction(e ->
                primaryStage.setScene(new RescuePage().getRescueScene(backtoHome)));

        // clickable rows var hand cursor dakhva
        HBox[] clickable = { hbQ1, hbQ2, hbQ3, hbQ4 };
        for (HBox row : clickable) {
            row.setStyle(row.getStyle() + "-fx-cursor:hand;");
        }
        ivTopUser.setStyle("-fx-cursor:hand;");

        // ---------- GLOBAL DASHBOARD SEARCH (live Popup dropdown) ----------
        syncSearchPetItems();
        searchService.refreshRescueReportsAsync(rescueController);

        attachGlobalSearchDropdown(
                hbSearch, tfSearch, searchService, rescueController,
                rightScroll, null, "", null, ""
        );
    }

    /**
     * Fetches the currently signed-in user's pets from Firestore (pets collection)
     * and updates the Dashboard My Pets card cleanly on the JavaFX thread.
     */
    public void refreshMyPets() {
        if (myPetsListBox == null) return;
        SessionManager session = SessionManager.getInstance();
        String uid = session.getCurrentUser();
        String idToken = session.getIdToken();
        if (uid == null || uid.isBlank() || idToken == null || idToken.isBlank()) {
            lastLoadedPetsUid = "";
            loadedDashboardPets.clear();
            Platform.runLater(() -> renderMyPetsEmpty("Sign in to view your saved pets."));
            return;
        }
        final String requestedUid = uid.trim();
        petDao.fetchPetsForUser(requestedUid, idToken).whenComplete((pets, err) -> Platform.runLater(() -> {
            String currentUid = SessionManager.getInstance().getCurrentUser();
            if (currentUid == null || !requestedUid.equals(currentUid.trim())) {
                return;
            }
            if (err != null) {
                System.err.println("[Home] Could not load My Pets: " + err.getMessage());
                if (loadedDashboardPets.isEmpty()) {
                    renderMyPetsEmpty("Unable to load pets right now.");
                }
                return;
            }
            lastLoadedPetsUid = requestedUid;
            loadedDashboardPets.clear();
            loadedDashboardPets.addAll(pets);
            renderMyPets(pets);
            syncSearchPetItems();
        }));
    }

    private void renderMyPetsEmpty(String message) {
        if (myPetsListBox == null) return;
        myPetCardNodes.clear();
        myPetsListBox.getChildren().clear();
        Label empty = new Label(message);
        empty.setWrapText(true);
        empty.setStyle("-fx-font-size:12px;-fx-text-fill:#668078;-fx-padding:8 0 4 0;");
        myPetsListBox.getChildren().add(empty);
    }

    private void renderMyPets(java.util.List<PetRecord> pets) {
        if (myPetsListBox == null) return;
        myPetCardNodes.clear();
        myPetsListBox.getChildren().clear();
        if (pets == null || pets.isEmpty()) {
            renderMyPetsEmpty("No pets added yet. Click '+ Add Pet' to register your first pet.");
            return;
        }
        String[] palette = { "#e67e22", "#16a085", "#2563EB", "#0F766E" };
        for (int i = 0; i < pets.size(); i++) {
            PetRecord pet = pets.get(i);
            HBox row = buildDashboardPetRow(pet, palette[i % palette.length]);
            myPetCardNodes.put(pet.getPetName(), row);
            myPetsListBox.getChildren().add(row);
            if (i < pets.size() - 1) {
                Region line = new Region();
                line.setPrefHeight(1);
                line.setMinHeight(1);
                line.setMaxHeight(1);
                line.setStyle("-fx-background-color:#E8F1ED;");
                myPetsListBox.getChildren().add(line);
            }
        }
    }

    private HBox buildDashboardPetRow(PetRecord pet, String fallbackColor) {
        StackPane avatarBox = new StackPane();
        avatarBox.setPrefSize(46, 46);
        avatarBox.setMinSize(46, 46);
        avatarBox.setMaxSize(46, 46);
        avatarBox.setStyle("-fx-background-color:" + fallbackColor + ";-fx-background-radius:23px;");

        ImageView pawFallback = new ImageView(loadImage("/assets/icons/white/paw.png"));
        pawFallback.setFitHeight(24);
        pawFallback.setFitWidth(24);
        avatarBox.getChildren().add(pawFallback);

        if (pet.hasPhoto()) {
            String path = pet.getPhotoPath();
            boolean isRemote = path.startsWith("http://") || path.startsWith("https://");
            try {
                Image img = new Image(path, 92, 92, true, true, isRemote);
                if (isRemote) {
                    img.progressProperty().addListener((obs, ov, progress) -> {
                        if (progress != null && progress.doubleValue() >= 1.0 && !img.isError() && img.getWidth() > 0) {
                            Platform.runLater(() -> applyPetAvatarPhoto(avatarBox, img));
                        }
                    });
                } else if (!img.isError() && img.getWidth() > 0) {
                    applyPetAvatarPhoto(avatarBox, img);
                }
            } catch (Exception ignored) { }
        }

        Text nameTxt = new Text(pet.getPetName());
        nameTxt.setStyle("-fx-font-size:16px;-fx-font-weight:bold;");
        nameTxt.setFill(Color.web("#245B4B"));

        Text infoTxt = new Text(pet.getSummaryLine());
        infoTxt.setStyle("-fx-font-size:12px;");
        infoTxt.setFill(Color.web("#668078"));

        boolean dueSoon = pet.isVaccinationDueSoon();
        Text badgeTxt = new Text(pet.getVaccinationBadgeText());
        badgeTxt.setStyle("-fx-font-size:11px;-fx-font-weight:bold;");
        badgeTxt.setFill(Color.web(dueSoon ? "#B8620F" : "#1e6b4f"));

        HBox badgeBox = new HBox(badgeTxt);
        badgeBox.setPadding(new Insets(2, 8, 2, 8));
        badgeBox.setStyle("-fx-background-color:" + (dueSoon ? "#FDEEDE" : "#E4F6EE")
                + ";-fx-background-radius:12px;");

        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox topRow = new HBox(8, nameTxt, space, badgeBox);
        topRow.setAlignment(Pos.CENTER_LEFT);

        VBox textCol = new VBox(2, topRow, infoTxt);
        HBox.setHgrow(textCol, Priority.ALWAYS);

        HBox row = new HBox(12, avatarBox, textCol);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(6, 0, 6, 0));
        row.setStyle("-fx-cursor:hand;");
        row.setOnMouseClicked(e -> primaryStage.setScene(
                new ProfilePage().getProfileScene(backtoHome, pet.getPetName())));
        return row;
    }

    private void applyPetAvatarPhoto(StackPane avatarBox, Image img) {
        ImageView iv = new ImageView(img);
        iv.setFitWidth(46);
        iv.setFitHeight(46);
        iv.setPreserveRatio(false);
        iv.setSmooth(true);
        double side = Math.min(img.getWidth(), img.getHeight());
        iv.setViewport(new Rectangle2D(
                (img.getWidth() - side) / 2.0,
                (img.getHeight() - side) / 2.0,
                side, side));
        iv.setClip(new Circle(23, 23, 23));
        avatarBox.getChildren().setAll(iv);
    }

    private void syncSearchPetItems() {
        if (activeSearchService == null) return;
        java.util.List<SearchResultItem> items = new java.util.ArrayList<>();
        for (PetRecord pet : loadedDashboardPets) {
            String meta = pet.getSummaryLine() + " • " + pet.getVaccinationBadgeText();
            items.add(new SearchResultItem(
                    Category.MY_PET, pet.getPetName(), pet.getPetName(),
                    meta, "🐾", pet.getPetName() + " " + meta + " pet"));
        }
        items.addAll(ProfilePage.getRegisteredPetSearchItems());
        activeSearchService.setPetItems(items);
    }

    /** Fetches the signed-in User's appointments ONCE on load (or manual Refresh). No continuous polling. */
    private void startIncomingCallMonitoring() {
        loadDashboardAppointments();
    }

    private void loadDashboardAppointments() {
        if (!SessionManager.getInstance().isAuthenticated()) {
            Platform.runLater(() -> {
                if (upcomingAppointmentsBox != null) {
                    Label msg = new Label("Sign in to view your upcoming appointments.");
                    msg.setStyle("-fx-font-size:12.5px;-fx-text-fill:#668078;");
                    upcomingAppointmentsBox.getChildren().setAll(msg);
                }
            });
            return;
        }
        incomingCallController.loadMyAppointments().whenComplete((list, err) -> Platform.runLater(() -> {
            if (err != null) {
                if (upcomingAppointmentsBox != null) {
                    Label errLbl = new Label("Could not load appointments: " + FirebaseAuthService.extractUserMessage(err));
                    errLbl.setWrapText(true);
                    errLbl.setStyle("-fx-font-size:12px;-fx-text-fill:#B91C1C;");
                    upcomingAppointmentsBox.getChildren().setAll(errLbl);
                }
                return;
            }
            applyLoadedAppointments(list);
        }));
    }

    /** Updates both the Upcoming Appointments strip and incoming-call banner from a single shared fetch. */
    public void applyLoadedAppointments(java.util.List<Appointment> list) {
        if (list == null) return;
        renderUpcomingAppointments(list);
        java.util.List<Appointment> incoming = AppointmentController.filterIncomingCallsForUser(list);
        updateIncomingCallBanner(incoming);

        java.util.Set<String> activeIds = new java.util.HashSet<>();
        for (Appointment inc : incoming) {
            activeIds.add(inc.getAppointmentId());
        }
        notifiedUserIncomingCallIds.retainAll(activeIds);

        for (Appointment inc : incoming) {
            if (notifiedUserIncomingCallIds.add(inc.getAppointmentId())) {
                Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
                alert.setTitle("Incoming Video Call");
                alert.setHeaderText("📞 Dr. " + inc.getDoctorName() + " is calling you!");
                alert.setContentText("Pet: " + inc.getPetName() + " (" + inc.getAnimalType() + ")\n"
                        + "Appointment ID: " + inc.getAppointmentId() + "\n\n"
                        + "Accept and join the video consultation now?");
                ButtonType acceptBtn = new ButtonType("Accept & Join");
                ButtonType viewBtn = new ButtonType("Open Appointments");
                ButtonType declineBtn = new ButtonType("Decline", ButtonBar.ButtonData.CANCEL_CLOSE);
                alert.getButtonTypes().setAll(acceptBtn, viewBtn, declineBtn);
                alert.show();
                alert.resultProperty().addListener((obs, ov, choice) -> {
                    if (choice == acceptBtn) {
                        acceptIncomingDoctorCall(inc);
                    } else if (choice == viewBtn) {
                        openAppointmentPage();
                    } else if (choice == declineBtn) {
                        declineIncomingDoctorCall(inc);
                    }
                });
                break;
            }
        }
    }

    private void renderUpcomingAppointments(java.util.List<Appointment> list) {
        if (upcomingAppointmentsBox == null) return;
        upcomingAppointmentsBox.getChildren().clear();
        if (list.isEmpty()) {
            Label empty = new Label("No appointments booked yet. Click 'View All' to book a veterinarian.");
            empty.setWrapText(true);
            empty.setStyle("-fx-font-size:12.5px;-fx-text-fill:#668078;-fx-padding:6 0 2 0;");
            upcomingAppointmentsBox.getChildren().add(empty);
            return;
        }
        int limit = Math.min(3, list.size());
        Image calImg = loadImage("/assets/icons/gray/calendar.png");
        for (int i = 0; i < limit; i++) {
            Appointment a = list.get(i);
            ImageView ivCal = new ImageView(calImg);
            ivCal.setFitHeight(22);
            ivCal.setFitWidth(22);

            String docLabel = a.getDoctorName().isBlank() ? "Veterinarian" : "Dr. " + a.getDoctorName();
            if (!a.getPetName().isBlank()) {
                docLabel += "  •  " + a.getPetName();
            }
            Text tDoc = new Text(docLabel);
            tDoc.setStyle("-fx-font-size:14px;-fx-font-weight:bold;");
            tDoc.setFill(Color.web("#245B4B"));

            Text tWhen = new Text(a.getDate() + " - " + a.getTime()
                    + (a.getReason().isBlank() ? "" : "  •  " + a.getReason()));
            tWhen.setStyle("-fx-font-size:12.5px;");
            tWhen.setFill(Color.web("#668078"));

            VBox infoCol = new VBox(2, tDoc, tWhen);

            String dispStatus = a.getDisplayStatus();
            String pillBg = switch (dispStatus) {
                case "CONFIRMED" -> "#16804A";
                case "COMPLETED" -> "#0F766E";
                case "REJECTED", "CANCELLED" -> "#B91C1C";
                case "RESCHEDULE_REQUESTED" -> "#2563EB";
                default -> "#B7791F";
            };
            Label statusPill = new Label(dispStatus);
            statusPill.setStyle("-fx-background-color:" + pillBg + ";-fx-text-fill:white;"
                    + "-fx-font-size:10.5px;-fx-font-weight:bold;-fx-padding:3px 10px;"
                    + "-fx-background-radius:999px;");

            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);

            Button detailsBtn = new Button("View Details");
            detailsBtn.setStyle(
                "-fx-background-color:white;-fx-text-fill:#1e6b4f;-fx-font-size:12px;" +
                "-fx-border-color:#1e6b4f;-fx-border-radius:8px;-fx-background-radius:8px;" +
                "-fx-padding:6px 12px;-fx-cursor:hand;"
            );
            detailsBtn.setOnAction(e -> primaryStage.setScene(new Detail().getDetailScene(backtoHome, a)));

            HBox row = new HBox(10, ivCal, infoCol, sp, statusPill, detailsBtn);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(10, 12, 10, 12));
            row.setStyle("-fx-background-color:#F8FCFA;-fx-border-color:#DCEAE5;"
                    + "-fx-border-radius:10px;-fx-background-radius:10px;");
            upcomingAppointmentsBox.getChildren().add(row);
        }
    }

    private void updateIncomingCallBanner(java.util.List<Appointment> incoming) {
        if (incomingCallBannerBox == null) return;
        incomingCallBannerBox.getChildren().clear();
        if (incoming.isEmpty()) {
            incomingCallBannerBox.setVisible(false);
            incomingCallBannerBox.setManaged(false);
            return;
        }
        incomingCallBannerBox.setVisible(true);
        incomingCallBannerBox.setManaged(true);
        for (Appointment inc : incoming) {
            Label hdr = new Label("📞 Incoming Video Call from Dr. " + inc.getDoctorName());
            hdr.setStyle("-fx-font-size:14.5px;-fx-font-weight:bold;-fx-text-fill:#92400E;");
            Label meta = new Label("Pet: " + inc.getPetName() + "  •  " + inc.getAppointmentId());
            meta.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#78350F;");
            Button acceptBtn = new Button("✓ Accept & Join");
            acceptBtn.setStyle("-fx-background-color:#15803D;-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-background-radius:8;-fx-padding:7 12;-fx-cursor:hand;");
            acceptBtn.setOnAction(e -> {
                acceptBtn.setDisable(true);
                acceptIncomingDoctorCall(inc);
            });
            Button declineBtn = new Button("✕ Decline");
            declineBtn.setStyle("-fx-background-color:#B91C1C;-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-background-radius:8;-fx-padding:7 12;-fx-cursor:hand;");
            declineBtn.setOnAction(e -> declineIncomingDoctorCall(inc));
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            HBox row = new HBox(12, new VBox(2, hdr, meta), sp, acceptBtn, declineBtn);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(12, 16, 12, 16));
            row.setStyle("-fx-background-color:#FEF3C7;-fx-border-color:#F59E0B;-fx-border-width:2;"
                    + "-fx-border-radius:12;-fx-background-radius:12;");
            incomingCallBannerBox.getChildren().add(row);
        }
    }

    private void acceptIncomingDoctorCall(Appointment inc) {
        incomingCallController.acceptVideoCallByUser(inc).whenComplete((roomUrl, err) -> Platform.runLater(() -> {
            if (err != null) {
                new Alert(Alert.AlertType.ERROR,
                        "Could not accept call: " + FirebaseAuthService.extractUserMessage(err)).showAndWait();
                return;
            }
            com.techyuva.Services.JitsiMeetService.openMeetingInBrowser(roomUrl);
            loadDashboardAppointments();
        }));
    }

    private void declineIncomingDoctorCall(Appointment inc) {
        incomingCallController.declineVideoCallByUser(inc).whenComplete((v, err) -> Platform.runLater(() -> {
            if (err != null) {
                new Alert(Alert.AlertType.ERROR,
                        "Could not decline call: " + FirebaseAuthService.extractUserMessage(err)).showAndWait();
            } else {
                loadDashboardAppointments();
            }
        }));
    }

    /**
     * Attaches a live searchable Popup dropdown below the existing dashboard search bar.
     * Supports case-insensitive filtering, keyboard navigation (Up/Down/Enter/Escape),
     * auto-hide on outside click, hover highlights, scrolling, and direct page/item navigation.
     */
    private void attachGlobalSearchDropdown(
            HBox hbSearch,
            TextField tfSearch,
            SearchService searchService,
            RescueReportController rescueController,
            ScrollPane rightScroll,
            HBox hbPet1,
            String pet1Name,
            HBox hbPet2,
            String pet2Name
    ) {
        Popup popup = new Popup();
        popup.setAutoHide(true);
        popup.setAutoFix(true);
        popup.setHideOnEscape(true);

        VBox resultsList = new VBox(4);
        resultsList.setPadding(new Insets(8));
        resultsList.setStyle("-fx-background-color:white;");

        ScrollPane dropdownScroll = new ScrollPane(resultsList);
        dropdownScroll.setFitToWidth(true);
        dropdownScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        dropdownScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        dropdownScroll.setMaxHeight(340);
        dropdownScroll.setStyle("-fx-background:white;-fx-background-color:white;-fx-padding:0;");

        VBox dropdownCard = new VBox(dropdownScroll);
        dropdownCard.setStyle(
            "-fx-background-color:white;" +
            "-fx-background-radius:16px;" +
            "-fx-border-color:#DCEAE5;" +
            "-fx-border-radius:16px;" +
            "-fx-padding:4px;"
        );
        dropdownCard.setEffect(new DropShadow(20, 0, 8, Color.web("#0B3D2C", 0.16)));
        popup.getContent().add(dropdownCard);

        final int[] activeIndex = { -1 };
        final java.util.List<SearchResultItem> currentMatches = new java.util.ArrayList<>();
        final java.util.List<HBox> currentRows = new java.util.ArrayList<>();

        Runnable syncRowHighlights = () -> {
            for (int i = 0; i < currentRows.size(); i++) {
                boolean selected = i == activeIndex[0];
                currentRows.get(i).setStyle(searchRowStyle(selected));
            }
        };

        java.util.function.Consumer<SearchResultItem> activateItem = item -> {
            if (item == null) return;
            popup.hide();
            tfSearch.clear();
            handleSearchNavigation(item, rightScroll, hbPet1, pet1Name, hbPet2, pet2Name);
        };

        Runnable renderDropdown = () -> {
            String query = tfSearch.getText();
            String normalized = SearchService.normalizeQuery(query);
            if (normalized.isEmpty()) {
                currentMatches.clear();
                currentRows.clear();
                activeIndex[0] = -1;
                popup.hide();
                return;
            }

            // Refresh pet list from ProfilePage snapshot in case user added/edited a pet
            java.util.List<SearchResultItem> mergedPets = new java.util.ArrayList<>();
            for (SearchResultItem existing : searchService.getAllItems()) {
                if (existing.getCategory() == Category.MY_PET) {
                    mergedPets.add(existing);
                }
            }
            mergedPets.addAll(ProfilePage.getRegisteredPetSearchItems());
            searchService.setPetItems(mergedPets);

            var matches = searchService.search(query);
            currentMatches.clear();
            currentMatches.addAll(matches);
            currentRows.clear();
            resultsList.getChildren().clear();

            if (currentMatches.isEmpty()) {
                activeIndex[0] = -1;
                VBox emptyBox = new VBox(5);
                emptyBox.setAlignment(Pos.CENTER);
                emptyBox.setPadding(new Insets(26, 16, 26, 16));
                Label iconLbl = new Label("🔍");
                iconLbl.setStyle("-fx-font-size:24px;");
                Label emptyTitle = new Label("No results found");
                emptyTitle.setStyle("-fx-font-size:15px;-fx-font-weight:bold;-fx-text-fill:#145A43;");
                Label emptySub = new Label("Try searching with a different keyword.");
                emptySub.setStyle("-fx-font-size:12px;-fx-text-fill:#668078;");
                emptyBox.getChildren().addAll(iconLbl, emptyTitle, emptySub);
                resultsList.getChildren().add(emptyBox);
            } else {
                activeIndex[0] = 0;
                for (int i = 0; i < currentMatches.size(); i++) {
                    final int idx = i;
                    final SearchResultItem item = currentMatches.get(i);
                    HBox row = buildSearchResultRow(item);
                    row.setStyle(searchRowStyle(idx == activeIndex[0]));
                    row.setOnMouseEntered(e -> {
                        activeIndex[0] = idx;
                        syncRowHighlights.run();
                    });
                    row.setOnMouseClicked(e -> activateItem.accept(item));
                    currentRows.add(row);
                    resultsList.getChildren().add(row);
                }
            }

            if (hbSearch.getScene() != null && hbSearch.getScene().getWindow() != null) {
                var bounds = hbSearch.localToScreen(hbSearch.getBoundsInLocal());
                if (bounds != null) {
                    double width = Math.max(320, bounds.getWidth());
                    dropdownCard.setPrefWidth(width);
                    dropdownCard.setMinWidth(width);
                    dropdownCard.setMaxWidth(width);
                    dropdownScroll.setPrefWidth(width - 10);
                    popup.show(hbSearch, bounds.getMinX(), bounds.getMaxY() + 6);
                }
            }
        };

        tfSearch.textProperty().addListener((obs, oldVal, newVal) -> renderDropdown.run());
        tfSearch.focusedProperty().addListener((obs, oldFocus, focused) -> {
            if (focused) {
                searchService.refreshRescueReportsAsync(rescueController);
                if (!SearchService.normalizeQuery(tfSearch.getText()).isEmpty()) {
                    renderDropdown.run();
                }
            }
        });
        tfSearch.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                popup.hide();
                e.consume();
            } else if (e.getCode() == KeyCode.DOWN && !currentMatches.isEmpty()) {
                activeIndex[0] = Math.min(currentMatches.size() - 1, activeIndex[0] + 1);
                syncRowHighlights.run();
                e.consume();
            } else if (e.getCode() == KeyCode.UP && !currentMatches.isEmpty()) {
                activeIndex[0] = Math.max(0, activeIndex[0] - 1);
                syncRowHighlights.run();
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER && !currentMatches.isEmpty()) {
                int target = activeIndex[0] >= 0 ? activeIndex[0] : 0;
                activateItem.accept(currentMatches.get(target));
                e.consume();
            }
        });
    }

    private HBox buildSearchResultRow(SearchResultItem item) {
        Label icon = new Label(item.getIcon());
        icon.setStyle("-fx-font-size:18px;");
        StackPane iconWrap = new StackPane(icon);
        iconWrap.setPrefSize(36, 36);
        iconWrap.setMinSize(36, 36);
        iconWrap.setStyle("-fx-background-color:#E7F6EE;-fx-background-radius:10px;");

        Label title = new Label(item.getTitle());
        title.setStyle("-fx-font-size:13.5px;-fx-font-weight:bold;-fx-text-fill:#145A43;");

        Label badge = new Label(item.getCategoryLabel());
        badge.setStyle(
            "-fx-font-size:9.5px;" +
            "-fx-font-weight:bold;" +
            "-fx-text-fill:#145A43;" +
            "-fx-background-color:#E4F6EE;" +
            "-fx-background-radius:8px;" +
            "-fx-padding:2px 7px;"
        );

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox topLine = new HBox(8, title, spacer, badge);
        topLine.setAlignment(Pos.CENTER_LEFT);

        VBox textCol = new VBox(2, topLine);
        if (!item.getSubtitle().isBlank()) {
            Label sub = new Label(item.getSubtitle());
            sub.setStyle("-fx-font-size:11.5px;-fx-text-fill:#668078;");
            sub.setWrapText(false);
            textCol.getChildren().add(sub);
        }
        HBox.setHgrow(textCol, Priority.ALWAYS);

        HBox row = new HBox(12, iconWrap, textCol);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(9, 12, 9, 12));
        return row;
    }

    private String searchRowStyle(boolean active) {
        return active
            ? "-fx-background-color:#E7F6EE;-fx-background-radius:10px;-fx-cursor:hand;"
            : "-fx-background-color:transparent;-fx-background-radius:10px;-fx-cursor:hand;";
    }

    private void handleSearchNavigation(
            SearchResultItem item,
            ScrollPane rightScroll,
            HBox hbPet1,
            String pet1Name,
            HBox hbPet2,
            String pet2Name
    ) {
        switch (item.getCategory()) {
            case PAGE, QUICK_ACTION -> navigateToSearchTarget(item.getId());
            case MY_PET -> {
                String petName = item.getId();
                HBox dynamicCard = myPetCardNodes.get(petName);
                if (dynamicCard != null) {
                    highlightDashboardPetCard(rightScroll, dynamicCard);
                } else if (petName.equalsIgnoreCase(pet1Name) && hbPet1 != null) {
                    highlightDashboardPetCard(rightScroll, hbPet1);
                } else if (petName.equalsIgnoreCase(pet2Name) && hbPet2 != null) {
                    highlightDashboardPetCard(rightScroll, hbPet2);
                } else {
                    primaryStage.setScene(new ProfilePage().getProfileScene(backtoHome, petName));
                }
            }
            case RESCUE_REPORT -> primaryStage.setScene(
                    new RescuePage().getRescueScene(backtoHome, item.getId()));
        }
    }

    private void navigateToSearchTarget(String target) {
        switch (target) {
            case "Dashboard" -> {
                if (backtoHome != null) backtoHome.run();
            }
            case "AI Health Scan", "Scan Your Pet" ->
                primaryStage.setScene(new HealthScanPage().getHealthScanScene(backtoHome));
            case "Book Appointment", "Book Vet Appointment" ->
                openAppointmentPage();
            case "Report Rescue", "Report an Injured Animal" ->
                primaryStage.setScene(new RescuePage().getRescueScene(backtoHome));
            case "Adoption", "Find a Pet for Adoption" ->
                primaryStage.setScene(new AdoptionPage().getAdoptionScene(backtoHome));
            case "Lost & Found" ->
                primaryStage.setScene(new LostFoundPage().getLostFoundScene(backtoHome));
            case "Marketplace" ->
                primaryStage.setScene(new MarketplacePage().getMarketplaceScene(backtoHome));
            case "Feeding Reminders" ->
                primaryStage.setScene(new ReminderPage().getReminderScene(backtoHome));
            case "Profile" ->
                primaryStage.setScene(new ProfilePage().getProfileScene(backtoHome));
            default -> {
                if (backtoHome != null) backtoHome.run();
            }
        }
    }

    private void highlightDashboardPetCard(ScrollPane rightScroll, HBox petCard) {
        if (petCard == null) return;
        String originalStyle = petCard.getStyle();
        petCard.setStyle(
            originalStyle
            + "-fx-background-color:#E7F6EE;"
            + "-fx-border-color:#145A43;"
            + "-fx-border-width:2px;"
            + "-fx-border-radius:10px;"
            + "-fx-background-radius:10px;"
            + "-fx-padding:6px 8px 6px 8px;"
        );
        if (rightScroll != null) {
            Platform.runLater(() -> rightScroll.setVvalue(0.55));
        }
        javafx.animation.PauseTransition reset =
                new javafx.animation.PauseTransition(javafx.util.Duration.seconds(2.2));
        reset.setOnFinished(ev -> petCard.setStyle(originalStyle));
        reset.play();
    }



    /**
     * Crops a source image via JavaFX Rectangle2D viewport to fill targetW x targetH
     * cleanly without stretching or distortion.
     */
    private static void applyBannerViewport(
            ImageView iv, Image img, double targetW, double targetH, double yAnchor
    ) {
        if (iv == null || img == null) return;
        iv.setImage(img);
        double iw = img.getWidth();
        double ih = img.getHeight();
        if (iw <= 0 || ih <= 0 || targetW <= 0 || targetH <= 0) {
            iv.setViewport(null);
            return;
        }
        double targetRatio = targetW / targetH;
        double imgRatio = iw / ih;
        double cropX = 0, cropY = 0, cropW = iw, cropH = ih;
        if (imgRatio > targetRatio) {
            cropW = ih * targetRatio;
            cropX = (iw - cropW) / 2.0;
        } else if (imgRatio < targetRatio) {
            cropH = iw / targetRatio;
            double clampedAnchor = Math.max(0.0, Math.min(1.0, yAnchor));
            cropY = (ih - cropH) * clampedAnchor;
        }
        iv.setViewport(new Rectangle2D(cropX, cropY, cropW, cropH));
    }

    // image sapadli nahi tr crash honar nahi, console madhe message yeil
    private Image loadImage(String resourcePath) {
        java.net.URL resource = getClass().getResource(resourcePath);
        if (resource == null) {
            System.err.println("Image sapadli nahi: " + resourcePath);
            return new WritableImage(1, 1);
        }
        return new Image(resource.toExternalForm());
    }

    // card chya khalcha green button
    private Button createActionButton(String text) {
        Button button = new Button(text);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setStyle(
            "-fx-background-color:#1e6b4f;" +
            "-fx-text-fill:white;" +
            "-fx-font-size:12px;" +
            "-fx-font-weight:bold;" +
            "-fx-background-radius:8px;" +
            "-fx-cursor:hand;" +
            "-fx-padding:7px 14px;"
        );
        return button;
    }

}