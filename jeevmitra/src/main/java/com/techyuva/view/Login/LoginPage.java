package com.techyuva.view.Login;

import java.io.InputStream;

import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.CubicCurveTo;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.stage.Stage;
import javafx.util.Duration;

public class LoginPage extends Application {

    public static Stage primStage;
    public Scene homeScene;

    private static final double CARD_RADIUS = 28;
    private static final double PANEL_RADIUS = 36;

    // Reusable vector icon SVG paths
    private static final String SVG_PAW = "M12 10.8c-2.6 0-4.9 2.3-4.9 4.9 0 1.8 1.2 3.1 2.7 3.1.9 0 1.5-.4 2.2-.4s1.3.4 2.2.4"
            + "c1.5 0 2.7-1.3 2.7-3.1 0-2.6-2.3-4.9-4.9-4.9z"
            + "M6.1 11.4c1.2 0 2.2-1.2 2.2-2.7S7.3 6 6.1 6 3.9 7.2 3.9 8.7s1 2.7 2.2 2.7z"
            + "M9.6 7.9c1.2 0 2.1-1.3 2.1-2.9S10.8 2.1 9.6 2.1 7.5 3.4 7.5 5s.9 2.9 2.1 2.9z"
            + "M14.4 7.9c1.2 0 2.1-1.3 2.1-2.9S15.6 2.1 14.4 2.1s-2.1 1.3-2.1 2.9.9 2.9 2.1 2.9z"
            + "M17.9 11.4c1.2 0 2.2-1.2 2.2-2.7S19.1 6 17.9 6s-2.2 1.2-2.2 2.7 1 2.7 2.2 2.7z";

    private static final String SVG_HEART_OUTLINE = "M12 20.6l-1.3-1.2C5.4 14.7 2 11.6 2 7.8 2 4.8 4.4 2.5 7.4 2.5c1.7 0 3.4.8 4.6 2.1"
            + " 1.2-1.3 2.9-2.1 4.6-2.1 3 0 5.4 2.3 5.4 5.3 0 3.8-3.4 6.9-8.7 11.6L12 20.6z";

    private static final String SVG_PLUS = "M9.4 3h5.2v6.4H21v5.2h-6.4V21H9.4v-6.4H3V9.4h6.4z";

    private static final String SVG_HANDSHAKE = "M1.5 11.2L5.8 6.9c.7-.7 1.8-.9 2.7-.5l3.1 1.3 2.7-1.4c.9-.5 2-.3 2.8.4l5.4 4.7-2.7 2.8"
            + "-2.6-2.3-1.4 1.3 2.3 2.2-1.5 1.5-2.1-2-1 1 1.7 1.6-1.4 1.4-2.1-1.9c-.7.5-1.7.5-2.4-.1"
            + "L5.2 14.3 3.7 15.8 1.5 11.2z"
            + "M8.3 13.7l1.8 1.6c.4.3.9.3 1.3-.1l3.6-3.4-1.8-1.6-2.2 2c-.6.5-1.5.5-2.1-.1l-.6-.5z";

    private static final String SVG_USERS = "M12 12.2c2.1 0 3.8-1.7 3.8-3.8S14.1 4.6 12 4.6 8.2 6.3 8.2 8.4s1.7 3.8 3.8 3.8z"
            + "M4.5 19.8c0-3.2 3.3-5.6 7.5-5.6s7.5 2.4 7.5 5.6v.9H4.5v-.9z"
            + "M5.9 12.6c1.5 0 2.7-1.2 2.7-2.7S7.4 7.2 5.9 7.2 3.2 8.4 3.2 9.9s1.2 2.7 2.7 2.7z"
            + "M1 19.4c0-2.1 1.7-3.8 4.2-4.4-.7.9-1.2 2-1.3 3.3v1.1H1z"
            + "M18.1 12.6c1.5 0 2.7-1.2 2.7-2.7s-1.2-2.7-2.7-2.7-2.7 1.2-2.7 2.7 1.2 2.7 2.7 2.7z"
            + "M23 19.4c0-2.1-1.7-3.8-4.2-4.4.7.9 1.2 2 1.3 3.3v1.1H23z";

    private static final String SVG_STETHOSCOPE = "M5 3a1.2 1.2 0 0 0-1.2 1.2v4.3a5.2 5.2 0 0 0 4.2 5.1V15.5a5.5 5.5 0 0 0 11 0v-2.1"
            + "a3.2 3.2 0 1 0-2.2 0v2.1a3.3 3.3 0 0 1-6.6 0v-1.9a5.2 5.2 0 0 0 4.2-5.1V4.2"
            + "A1.2 1.2 0 1 0 12 4.2v4.3a3 3 0 0 1-6 0V4.2A1.2 1.2 0 0 0 5 3z"
            + "M17.9 8.8a1.5 1.5 0 1 1 0 3 1.5 1.5 0 0 1 0-3z"
            + "M3.2 2.4h2.8v2H3.2zM11.6 2.4h2.8v2h-2.8z";

    private static final String SVG_AMBULANCE = "M2.5 6.5A2 2 0 0 1 4.5 4.5h9a2 2 0 0 1 2 2v1h2.7a2 2 0 0 1 1.6.8l2.2 3c.3.4.5.9.5 1.4v3.8"
            + "a1.5 1.5 0 0 1-1.5 1.5h-1.2a2.6 2.6 0 0 1-5.1 0H9.3a2.6 2.6 0 0 1-5.1 0H3.5"
            + "A1.5 1.5 0 0 1 2 16.5v-10h.5z"
            + "M8.3 7.3v2.1H6.2v2h2.1v2.1h2v-2.1h2.1v-2h-2.1V7.3h-2z"
            + "M15.8 9.2v3.1h4.1l-1.5-2.3a1.4 1.4 0 0 0-1.1-.8h-1.5z"
            + "M6.7 16.1a1.4 1.4 0 1 0 0 2.8 1.4 1.4 0 0 0 0-2.8z"
            + "M17.2 16.1a1.4 1.4 0 1 0 0 2.8 1.4 1.4 0 0 0 0-2.8z";

    private static final String SVG_GEAR = "M19.14 12.94c.04-.3.06-.61.06-.94s-.02-.64-.07-.94l2.03-1.58a.5.5 0 0 0 .12-.61l-1.92-3.32"
            + "a.49.49 0 0 0-.59-.22l-2.39.96a7.03 7.03 0 0 0-1.62-.94l-.36-2.54a.48.48 0 0 0-.48-.41"
            + "h-3.84a.48.48 0 0 0-.48.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96a.48.48 0 0 0-.59.22"
            + "L2.74 8.87a.47.47 0 0 0 .12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58"
            + "a.5.5 0 0 0-.12.61l1.92 3.32c.12.22.37.3.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54"
            + "c.05.24.24.41.48.41h3.84c.24 0 .44-.17.48-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96"
            + "c.22.08.47 0 .59-.22l1.92-3.32a.47.47 0 0 0-.12-.61l-2.01-1.58z"
            + "M12 15.6A3.6 3.6 0 1 1 12 8.4a3.6 3.6 0 0 1 0 7.2z";

    @Override
    public void start(Stage stage) {
        primStage = stage;
        com.techyuva.Services.JitsiMeetService.setHostServices(getHostServices());
        try (InputStream iconStream = getClass().getResourceAsStream("/assets/imagaes/logo.jpeg")) {
            if (iconStream != null) {
                Image logo = new Image(iconStream);
                if (!logo.isError()) {
                    primStage.getIcons().add(logo);
                } else {
                    System.out.println("Logo image failed to load!");
                }
            } else {
                System.out.println("Logo not found in resources!");
            }
        } catch (Exception ex) {
            System.out.println("Error loading logo: " + ex.getMessage());
        }
        Parent homeRoot = createHomeRoot();
        NavigationManager.initialize(stage, homeRoot, "JeevMitra - Choose Login");
        homeScene = NavigationManager.getScene();
    }

    /**
     * Builds the Choose Login view inside a standalone Scene (preserved for
     * compatibility).
     */
    public Scene createHomeScene() {
        return new Scene(createHomeRoot(), 1440, 860);
    }

    /**
     * Builds the fully responsive Choose Login root node (safe on 1280x720 through
     * 1920x1080).
     */
    public Parent createHomeRoot() {
        StackPane root = new StackPane();
        root.setMinSize(0, 0);
        root.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        root.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0, Color.web("#0E3F19")),
                        new Stop(0.55, Color.web("#14521E")),
                        new Stop(1, Color.web("#0B2F13"))),
                CornerRadii.EMPTY, Insets.EMPTY)));

        // Clip root so decorative curves or shadows never trigger overflow outside
        // viewport
        Rectangle rootClip = new Rectangle();
        rootClip.widthProperty().bind(root.widthProperty());
        rootClip.heightProperty().bind(root.heightProperty());
        root.setClip(rootClip);

        // Layer 1: Unmanaged full-bleed photographic backdrop with cover viewport
        Node backgroundLayer = createBackgroundLayer(root);

        // Layer 2: Subtle forest atmospheric tint
        Region colorGrade = new Region();
        colorGrade.setMouseTransparent(true);
        colorGrade.setManaged(false);
        colorGrade.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 0.25, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#072E10", 0.34)),
                        new Stop(0.42, Color.web("#0D4719", 0.16)),
                        new Stop(0.75, Color.web("#0A3614", 0.20)),
                        new Stop(1.0, Color.web("#06260E", 0.30))),
                CornerRadii.EMPTY, Insets.EMPTY)));
        colorGrade.resizeRelocate(0, 0, 1280, 720);
        root.widthProperty().addListener((obs, o, n) -> colorGrade.resize(n.doubleValue(), root.getHeight()));
        root.heightProperty().addListener((obs, o, n) -> colorGrade.resize(root.getWidth(), n.doubleValue()));

        // Layer 3: Curved dark-green footer wave anchored to bottom-left (unmanaged)
        Node footerWaveLayer = createCurvedFooter(root);

        // Layer 4: Responsive 43% / 57% split content layout
        HBox splitLayout = new HBox();
        splitLayout.setAlignment(Pos.CENTER);
        splitLayout.setMinSize(0, 0);
        splitLayout.prefWidthProperty().bind(root.widthProperty());
        splitLayout.prefHeightProperty().bind(root.heightProperty());
        splitLayout.maxWidthProperty().bind(root.widthProperty());
        splitLayout.maxHeightProperty().bind(root.heightProperty());

        StackPane leftSection = createLeftBrandingSection(root);
        StackPane rightSection = createRightSelectionSection(root);

        leftSection.prefWidthProperty().bind(root.widthProperty().multiply(0.43));
        leftSection.maxWidthProperty().bind(root.widthProperty().multiply(0.43));
        leftSection.minWidthProperty().set(0);
        rightSection.prefWidthProperty().bind(root.widthProperty().multiply(0.57));
        rightSection.maxWidthProperty().bind(root.widthProperty().multiply(0.57));
        rightSection.minWidthProperty().set(0);

        HBox.setHgrow(leftSection, Priority.NEVER);
        HBox.setHgrow(rightSection, Priority.ALWAYS);

        splitLayout.getChildren().addAll(leftSection, rightSection);
        root.getChildren().addAll(backgroundLayer, colorGrade, footerWaveLayer, splitLayout);

        return root;
    }

    // -------------------------------------------------------------------------
    // BACKGROUND LAYER (UNMANAGED SO IT NEVER INFLATES SCENE BOUNDS)
    // -------------------------------------------------------------------------

    private Node createBackgroundLayer(StackPane root) {
        Image bgImage = loadImage("/assets/Image/login-hero-bg.jpg");
        if (bgImage == null) {
            bgImage = loadImage("/assets/Image/imm.jpeg");
        }
        if (bgImage == null) {
            return new Region();
        }

        ImageView bgView = new ImageView(bgImage);
        bgView.setSmooth(true);
        bgView.setPreserveRatio(false);
        bgView.setMouseTransparent(true);
        bgView.setManaged(false); // CRITICAL: never push parent StackPane larger than window

        final Image finalImage = bgImage;
        Runnable updateViewport = () -> {
            double viewW = root.getWidth();
            double viewH = root.getHeight();
            if (viewW <= 0 || viewH <= 0) {
                return;
            }
            double imgW = finalImage.getWidth();
            double imgH = finalImage.getHeight();
            if (imgW <= 0 || imgH <= 0) {
                return;
            }

            double viewRatio = viewW / viewH;
            double imgRatio = imgW / imgH;

            double cropW;
            double cropH;
            double cropX;
            double cropY;

            if (viewRatio > imgRatio) {
                cropW = imgW;
                cropH = imgW / viewRatio;
                cropX = 0;
                cropY = Math.max(0, (imgH - cropH) * 0.68);
            } else {
                cropH = imgH;
                cropW = imgH * viewRatio;
                cropX = Math.max(0, (imgW - cropW) * 0.08);
                cropY = 0;
            }

            bgView.setViewport(new Rectangle2D(cropX, cropY, cropW, cropH));
            bgView.setFitWidth(viewW);
            bgView.setFitHeight(viewH);
            bgView.relocate(0, 0);
        };

        root.widthProperty().addListener((obs, o, n) -> updateViewport.run());
        root.heightProperty().addListener((obs, o, n) -> updateViewport.run());
        Platform.runLater(updateViewport);

        return bgView;
    }

    // -------------------------------------------------------------------------
    // LEFT SECTION: BRANDING, SLOGAN & CURVED FEATURE FOOTER
    // -------------------------------------------------------------------------

    private StackPane createLeftBrandingSection(StackPane root) {
        StackPane leftPane = new StackPane();
        leftPane.setAlignment(Pos.TOP_LEFT);
        leftPane.setMinSize(0, 0);

        VBox topContent = new VBox(14);
        topContent.setAlignment(Pos.TOP_LEFT);

        HBox brandRow = createBrandHeader();
        VBox sloganBox = createSloganBlock();
        VBox.setMargin(sloganBox, new Insets(6, 0, 0, 12));

        topContent.getChildren().addAll(brandRow, sloganBox);

        HBox featureBar = createFooterFeatures();
        StackPane.setAlignment(featureBar, Pos.BOTTOM_LEFT);

        // Scale branding cleanly based on available viewport width/height
        Runnable rescaleLeft = () -> {
            double w = root.getWidth();
            double h = root.getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            double scale = clamp(Math.min(w / 1550.0, h / 880.0), 0.72, 1.06);
            topContent.setPadding(new Insets(h * 0.075, 16, 0, Math.max(28, w * 0.048)));
            brandRow.setScaleX(scale);
            brandRow.setScaleY(scale);
            brandRow.setTranslateX(-(brandRow.getLayoutBounds().getWidth() * (1 - scale)) * 0.45);
            sloganBox.setScaleX(scale);
            sloganBox.setScaleY(scale);
            sloganBox.setTranslateX(-(sloganBox.getLayoutBounds().getWidth() * (1 - scale)) * 0.45);
            sloganBox.setTranslateY(-14 * (1 - scale));

            double footerScale = clamp(Math.min(w / 1450.0, h / 840.0), 0.72, 1.02);
            featureBar.setScaleX(footerScale);
            featureBar.setScaleY(footerScale);
            StackPane.setMargin(featureBar, new Insets(0, 12, Math.max(10, h * 0.022), Math.max(8, w * 0.012)));
        };

        root.widthProperty().addListener((obs, o, n) -> rescaleLeft.run());
        root.heightProperty().addListener((obs, o, n) -> rescaleLeft.run());
        Platform.runLater(rescaleLeft);

        leftPane.getChildren().addAll(topContent, featureBar);
        return leftPane;
    }

    private HBox createBrandHeader() {
        Node heartLogo = createJeevMitraHeartLogo(96);

        Region divider = new Region();
        divider.setMinWidth(1.6);
        divider.setPrefWidth(1.6);
        divider.setMaxWidth(1.6);
        divider.setPrefHeight(78);
        divider.setMaxHeight(78);
        divider.setBackground(new Background(new BackgroundFill(
                Color.web("#FFFFFF", 0.50), CornerRadii.EMPTY, Insets.EMPTY)));

        Text jeevText = new Text("Jeev");
        jeevText.setFont(Font.font("Segoe UI", FontWeight.BOLD, 52));
        jeevText.setFill(Color.WHITE);

        Text mitraText = new Text("Mitra");
        mitraText.setFont(Font.font("Segoe UI", FontWeight.BOLD, 52));
        mitraText.setFill(Color.web("#4FE836"));

        HBox titleRow = new HBox(0, jeevText, mitraText);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        titleRow.setEffect(new DropShadow(14, 0, 3, Color.web("#032109", 0.55)));

        Text tagline = new Text("Animal Rescue & Care");
        tagline.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 20));
        tagline.setFill(Color.web("#F3FAF2"));
        tagline.setEffect(new DropShadow(10, 0, 2, Color.web("#032109", 0.50)));

        VBox textGroup = new VBox(-4, titleRow, tagline);
        textGroup.setAlignment(Pos.CENTER_LEFT);

        HBox brandRow = new HBox(16, heartLogo, divider, textGroup);
        brandRow.setAlignment(Pos.CENTER_LEFT);
        return brandRow;
    }

    private Node createJeevMitraHeartLogo(double size) {
        Pane logo = new Pane();
        logo.setPrefSize(size, size * 0.94);
        logo.setMinSize(size, size * 0.94);
        logo.setMaxSize(size, size * 0.94);
        double s = size / 100.0;

        SVGPath outerHeart = new SVGPath();
        outerHeart.setContent(
                "M50 92 C44 86 8 59 8 32 C8 14 21 4 36 4 C43 4 47 8 50 13 "
                        + "C53 8 57 4 64 4 C79 4 92 14 92 32 C92 59 56 86 50 92 Z");
        outerHeart.setFill(Color.WHITE);
        outerHeart.setScaleX(s);
        outerHeart.setScaleY(s);
        outerHeart.setEffect(new DropShadow(14, 0, 4, Color.web("#032609", 0.55)));

        SVGPath innerHeart = new SVGPath();
        innerHeart.setContent(
                "M50 86 C45 80 14 56 14 32 C14 18 24 9.5 36 9.5 C43 9.5 47 13.5 50 19 "
                        + "C53 13.5 57 9.5 64 9.5 C76 9.5 86 18 86 32 C86 56 55 80 50 86 Z");
        innerHeart.setFill(new LinearGradient(0.1, 0, 0.9, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#5DF23E")),
                new Stop(0.45, Color.web("#1EB830")),
                new Stop(1, Color.web("#0B782A"))));
        innerHeart.setScaleX(s);
        innerHeart.setScaleY(s);

        SVGPath petSilhouette = new SVGPath();
        petSilhouette.setContent(
                "M50 86 C39 76 28 65 25 53 C28 49 34 45 36 39 C35 35 37 30 41 28 "
                        + "C43 27 45 27 47 28 C51 28 54 31 56 35 L58 37 C58 39 56 41 53 41 "
                        + "C50 41 48 43 48 46 C48 53 50 61 52 70 C57 62 63 54 71 51 "
                        + "C76 49 80 51 82 54 C74 66 60 77 50 86 Z");
        petSilhouette.setFill(Color.WHITE);
        petSilhouette.setScaleX(s);
        petSilhouette.setScaleY(s);

        SVGPath pawAccent = createSvgIcon(SVG_PAW, 18 * s, Color.WHITE);
        pawAccent.setLayoutX(62 * s);
        pawAccent.setLayoutY(22 * s);
        pawAccent.setRotate(22);

        logo.getChildren().addAll(outerHeart, innerHeart, petSilhouette, pawAccent);

        outerHeart.setLayoutX(
                (size - outerHeart.getBoundsInLocal().getWidth()) / 2.0 - outerHeart.getBoundsInLocal().getMinX());
        outerHeart.setLayoutY((size * 0.94 - outerHeart.getBoundsInLocal().getHeight()) / 2.0
                - outerHeart.getBoundsInLocal().getMinY());
        innerHeart.setLayoutX(
                (size - innerHeart.getBoundsInLocal().getWidth()) / 2.0 - innerHeart.getBoundsInLocal().getMinX());
        innerHeart.setLayoutY((size * 0.94 - innerHeart.getBoundsInLocal().getHeight()) / 2.0
                - innerHeart.getBoundsInLocal().getMinY());
        petSilhouette.setLayoutX(outerHeart.getLayoutX() + 0.5 * s);
        petSilhouette.setLayoutY(outerHeart.getLayoutY() + 14 * s);
        return logo;
    }

    private VBox createSloganBlock() {
        String scriptFont = pickFont("Segoe Script", "Segoe Print", "Bradley Hand ITC", "Arial");

        Text line1 = new Text("Because they deserve");
        line1.setFont(Font.font(scriptFont, FontWeight.BOLD, 29));
        line1.setFill(Color.WHITE);
        line1.setEffect(new DropShadow(10, 0, 2, Color.web("#032109", 0.65)));

        Text careWord = new Text("care");
        careWord.setFont(Font.font(scriptFont, FontWeight.BOLD, 37));
        careWord.setFill(Color.web("#FFE92E"));
        careWord.setEffect(new DropShadow(10, 0, 2, Color.web("#032109", 0.65)));

        Text tooWord = new Text(" too...");
        tooWord.setFont(Font.font(scriptFont, FontWeight.BOLD, 30));
        tooWord.setFill(Color.WHITE);
        tooWord.setEffect(new DropShadow(10, 0, 2, Color.web("#032109", 0.65)));

        HBox line2 = new HBox(2, careWord, tooWord);
        line2.setAlignment(Pos.BASELINE_LEFT);
        line2.setPadding(new Insets(-12, 0, 0, 118));

        SVGPath underline = new SVGPath();
        underline.setContent("M0 8 Q58 1 130 2 Q165 2 192 5");
        underline.setStroke(Color.web("#FFE92E", 0.92));
        underline.setStrokeWidth(2.8);
        underline.setStrokeLineCap(StrokeLineCap.ROUND);
        underline.setFill(Color.TRANSPARENT);
        underline.setEffect(new DropShadow(6, 0, 2, Color.web("#032109", 0.45)));
        VBox.setMargin(underline, new Insets(-6, 0, 0, 118));

        VBox textStack = new VBox(2, line1, line2, underline);

        SVGPath yellowHeart = new SVGPath();
        yellowHeart.setContent(
                "M25 46 C20 40 3 26 3 14 C3 6.5 9 2 16 2 C20.5 2 23.5 5 25 8.5 "
                        + "C26.5 5 29.5 2 34 2 C41 2 47 6.5 47 14 C47 26 30 40 25 46 Z");
        yellowHeart.setFill(Color.TRANSPARENT);
        yellowHeart.setStroke(Color.web("#F7DC6F"));
        yellowHeart.setStrokeWidth(3.2);
        yellowHeart.setStrokeLineJoin(StrokeLineJoin.ROUND);
        yellowHeart.setRotate(14);
        yellowHeart.setEffect(new DropShadow(8, 0, 2, Color.web("#032109", 0.55)));
        HBox.setMargin(yellowHeart, new Insets(20, 0, 0, 10));

        HBox row = new HBox(4, textStack, yellowHeart);
        row.setAlignment(Pos.TOP_LEFT);

        VBox wrapper = new VBox(row);
        wrapper.setRotate(-4.2);
        return wrapper;
    }

    private Node createCurvedFooter(StackPane root) {
        Pane wavePane = new Pane();
        wavePane.setMouseTransparent(true);
        wavePane.setManaged(false);

        Path highlightCurve = new Path();
        highlightCurve.setStroke(Color.TRANSPARENT);
        highlightCurve.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#1FA32D", 0.85)),
                new Stop(0.35, Color.web("#4FE836", 0.72)),
                new Stop(0.75, Color.web("#198426", 0.75)),
                new Stop(1.0, Color.web("#0D5A1B", 0.0))));

        Path darkWave = new Path();
        darkWave.setStroke(Color.TRANSPARENT);
        darkWave.setFill(new LinearGradient(0, 0, 0.8, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#0E5D1A")),
                new Stop(0.45, Color.web("#073B11")),
                new Stop(1.0, Color.web("#03220A"))));

        Runnable redraw = () -> {
            double w = root.getWidth();
            double h = root.getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            double waveEndX = w * 0.485;
            double leftStartY = h - Math.max(58, h * 0.082);
            double peakY = h - Math.max(96, h * 0.148);
            double midY = h - Math.max(74, h * 0.112);

            highlightCurve.getElements().setAll(
                    new MoveTo(0, leftStartY - 10),
                    new CubicCurveTo(
                            waveEndX * 0.14, peakY - 12,
                            waveEndX * 0.44, peakY - 8,
                            waveEndX * 0.70, midY - 8),
                    new CubicCurveTo(
                            waveEndX * 0.85, midY + 10,
                            waveEndX * 0.94, h - 16,
                            waveEndX + 18, h),
                    new LineTo(0, h),
                    new ClosePath());

            darkWave.getElements().setAll(
                    new MoveTo(0, leftStartY),
                    new CubicCurveTo(
                            waveEndX * 0.16, peakY + 4,
                            waveEndX * 0.44, peakY + 8,
                            waveEndX * 0.69, midY + 12),
                    new CubicCurveTo(
                            waveEndX * 0.84, midY + 30,
                            waveEndX * 0.92, h - 12,
                            waveEndX, h),
                    new LineTo(0, h),
                    new ClosePath());
        };

        root.widthProperty().addListener((obs, o, n) -> redraw.run());
        root.heightProperty().addListener((obs, o, n) -> redraw.run());
        Platform.runLater(redraw);

        wavePane.getChildren().addAll(highlightCurve, darkWave);
        return wavePane;
    }

    private HBox createFooterFeatures() {
        HBox bar = new HBox(0);
        bar.setAlignment(Pos.BOTTOM_LEFT);
        bar.setMaxHeight(82);

        bar.getChildren().addAll(
                createFooterFeatureItem(SVG_PAW, "Rescue", 30),
                createFooterSeparator(),
                createFooterFeatureItem(SVG_HEART_OUTLINE, "Adopt", 26, true),
                createFooterSeparator(),
                createFooterFeatureItem(SVG_PLUS, "Care", 24),
                createFooterSeparator(),
                createFooterFeatureItem(SVG_HANDSHAKE, "Support", 30));
        return bar;
    }

    private VBox createFooterFeatureItem(String svgContent, String labelText, double iconSize) {
        return createFooterFeatureItem(svgContent, labelText, iconSize, false);
    }

    private VBox createFooterFeatureItem(String svgContent, String labelText, double iconSize, boolean stroked) {
        SVGPath icon = createSvgIcon(svgContent, iconSize, stroked ? Color.TRANSPARENT : Color.WHITE);
        if (stroked) {
            icon.setStroke(Color.WHITE);
            icon.setStrokeWidth(2.4);
            icon.setStrokeLineJoin(StrokeLineJoin.ROUND);
        }

        StackPane iconBox = new StackPane(icon);
        iconBox.setPrefSize(36, 32);
        iconBox.setAlignment(Pos.CENTER);

        Text label = new Text(labelText);
        label.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 15));
        label.setFill(Color.web("#F3FAF2"));

        VBox item = new VBox(4, iconBox, label);
        item.setAlignment(Pos.CENTER);
        item.setPrefWidth(104);
        item.setMinWidth(80);
        return item;
    }

    private Region createFooterSeparator() {
        Region sep = new Region();
        sep.setMinWidth(1.2);
        sep.setPrefWidth(1.2);
        sep.setMaxWidth(1.2);
        sep.setPrefHeight(48);
        sep.setMaxHeight(48);
        sep.setBackground(new Background(new BackgroundFill(
                Color.web("#FFFFFF", 0.34), CornerRadii.EMPTY, Insets.EMPTY)));
        HBox.setMargin(sep, new Insets(0, 4, 6, 4));
        return sep;
    }

    // -------------------------------------------------------------------------
    // RIGHT SECTION: RESPONSIVE GLASSMORPHISM PANEL & 2x2 ROLE CARDS
    // -------------------------------------------------------------------------

    private StackPane createRightSelectionSection(StackPane root) {
        StackPane rightOuter = new StackPane();
        rightOuter.setAlignment(Pos.CENTER);
        rightOuter.setMinSize(0, 0);

        StackPane panelContainer = new StackPane();
        panelContainer.setMinSize(0, 0);
        panelContainer.setMaxWidth(880);
        panelContainer.setMaxHeight(790);

        StackPane glassBackdrop = createGlassBackdrop(panelContainer);

        VBox panelContent = new VBox(16);
        panelContent.setAlignment(Pos.CENTER);
        panelContent.setMinSize(0, 0);

        VBox header = createSelectionHeader();
        GridPane cardGrid = createRoleCardGrid(root);
        VBox.setVgrow(cardGrid, Priority.ALWAYS);

        panelContent.getChildren().addAll(header, cardGrid);
        panelContainer.getChildren().addAll(glassBackdrop, panelContent);
        rightOuter.getChildren().add(panelContainer);

        // Adjust outer padding & panel gap cleanly across 1280x720 to 1920x1080
        Runnable rescaleRight = () -> {
            double w = root.getWidth();
            double h = root.getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            double padV = clamp(h * 0.036, 14, 36);
            double padR = clamp(w * 0.026, 16, 44);
            double padL = clamp(w * 0.008, 6, 14);
            rightOuter.setPadding(new Insets(padV, padR, padV, padL));

            double innerPadH = clamp(w * 0.020, 16, 36);
            double innerPadV = clamp(h * 0.026, 14, 28);
            panelContent.setPadding(new Insets(innerPadV, innerPadH, innerPadV + 4, innerPadH));
            panelContent.setSpacing(clamp(h * 0.020, 10, 22));

            double gap = clamp(Math.min(w, h) * 0.022, 12, 24);
            cardGrid.setHgap(gap);
            cardGrid.setVgap(gap);

            double headingSize = clamp(h * 0.038, 22, 34);
            for (Node n : header.getChildren()) {
                if (n instanceof Text t) {
                    t.setFont(Font.font("Segoe UI", FontWeight.BOLD, headingSize));
                }
            }
        };

        root.widthProperty().addListener((obs, o, n) -> rescaleRight.run());
        root.heightProperty().addListener((obs, o, n) -> rescaleRight.run());
        Platform.runLater(rescaleRight);

        return rightOuter;
    }

    private StackPane createGlassBackdrop(StackPane owner) {
        StackPane backdrop = new StackPane();
        backdrop.setMouseTransparent(true);

        Region body = new Region();
        body.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 0.9, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#3D6E2A", 0.56)),
                        new Stop(0.18, Color.web("#1C4D21", 0.58)),
                        new Stop(0.60, Color.web("#0D3415", 0.64)),
                        new Stop(1.0, Color.web("#1A4E1F", 0.62))),
                new CornerRadii(PANEL_RADIUS), Insets.EMPTY)));

        Region bottomGlow = new Region();
        bottomGlow.setBackground(new Background(new BackgroundFill(
                new RadialGradient(0, 0, 0.45, 1.0, 0.42, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#FFF27A", 0.48)),
                        new Stop(0.35, Color.web("#95E042", 0.16)),
                        new Stop(1.0, Color.TRANSPARENT)),
                new CornerRadii(PANEL_RADIUS), Insets.EMPTY)));

        Region topSheen = new Region();
        topSheen.setBackground(new Background(new BackgroundFill(
                new RadialGradient(0, 0, 0.08, 0.04, 0.48, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#FFFFFF", 0.24)),
                        new Stop(0.45, Color.web("#D4F7B8", 0.08)),
                        new Stop(1.0, Color.TRANSPARENT)),
                new CornerRadii(PANEL_RADIUS), Insets.EMPTY)));

        SVGPath panelPaw = createSvgIcon(SVG_PAW, 82, Color.web("#FFFFFF", 0.16));
        panelPaw.setRotate(24);
        StackPane.setAlignment(panelPaw, Pos.TOP_RIGHT);
        StackPane.setMargin(panelPaw, new Insets(24, 28, 0, 0));

        Region borderFrame = new Region();
        borderFrame.setBorder(new Border(new BorderStroke(
                new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#EEFFD8", 0.72)),
                        new Stop(0.30, Color.web("#C2F0A8", 0.42)),
                        new Stop(0.75, Color.web("#9CE085", 0.48)),
                        new Stop(1.0, Color.web("#E6FFC4", 0.68))),
                BorderStrokeStyle.SOLID,
                new CornerRadii(PANEL_RADIUS),
                new BorderWidths(1.8))));

        owner.setEffect(new DropShadow(34, 0, 12, Color.web("#021606", 0.46)));

        Rectangle clip = new Rectangle();
        clip.setArcWidth(PANEL_RADIUS * 2);
        clip.setArcHeight(PANEL_RADIUS * 2);
        clip.widthProperty().bind(backdrop.widthProperty());
        clip.heightProperty().bind(backdrop.heightProperty());
        backdrop.setClip(clip);

        backdrop.getChildren().addAll(body, bottomGlow, topSheen, panelPaw, borderFrame);
        return backdrop;
    }

    private VBox createSelectionHeader() {
        SVGPath pawIcon = createSvgIcon(SVG_PAW, 32, Color.web("#66F23E"));
        pawIcon.setEffect(new DropShadow(12, 0, 2, Color.web("#144D18", 0.55)));

        HBox pawDivider = new HBox(16, makeHeaderRule(), pawIcon, makeHeaderRule());
        pawDivider.setAlignment(Pos.CENTER);

        Text heading = new Text("Choose your login type");
        heading.setFont(Font.font("Segoe UI", FontWeight.BOLD, 30));
        heading.setFill(Color.WHITE);
        heading.setEffect(new DropShadow(14, 0, 3, Color.web("#032109", 0.55)));

        VBox header = new VBox(6, pawDivider, heading);
        header.setAlignment(Pos.CENTER);
        return header;
    }

    private Region makeHeaderRule() {
        Region line = new Region();
        line.setPrefHeight(1.5);
        line.setMinHeight(1.5);
        line.setMaxHeight(1.5);
        HBox.setHgrow(line, Priority.ALWAYS);
        line.setBackground(new Background(new BackgroundFill(
                Color.web("#FFFFFF", 0.28), new CornerRadii(1), Insets.EMPTY)));
        return line;
    }

    private GridPane createRoleCardGrid(StackPane root) {
        GridPane grid = new GridPane();
        grid.setAlignment(Pos.CENTER);
        grid.setMinSize(0, 0);
        grid.setHgap(20);
        grid.setVgap(20);

        ColumnConstraints col1 = new ColumnConstraints();
        col1.setPercentWidth(50);
        col1.setHgrow(Priority.ALWAYS);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setPercentWidth(50);
        col2.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(col1, col2);

        RowConstraints row1 = new RowConstraints();
        row1.setPercentHeight(50);
        row1.setVgrow(Priority.ALWAYS);
        RowConstraints row2 = new RowConstraints();
        row2.setPercentHeight(50);
        row2.setVgrow(Priority.ALWAYS);
        grid.getRowConstraints().addAll(row1, row2);

        // Route all navigation through NavigationManager on the SINGLE persistent Stage
        // & Scene
        StackPane userCard = createRoleCard(
                root, "User",
                "Adoption, appointments\nand pet care",
                SVG_USERS,
                "#FAFDFA", "#ECF7EC", "#C5ECC5", "#B7CEB7",
                "#08AE46", "#007F2F",
                "#0FA63E", "#036B2A",
                "#1CC44F", "#058234",
                "#045221",
                () -> {
                    user us = new user();
                    NavigationManager.navigateTo(us.getfromScene(NavigationManager::goBack));
                });

        StackPane doctorCard = createRoleCard(
                root, "Doctor",
                "Health checks and\nappointments",
                SVG_STETHOSCOPE,
                "#FAFDFE", "#EAF3FC", "#C5DFFA", "#B8CCE0",
                "#1385FA", "#045CC8",
                "#1680F6", "#0456BC",
                "#2C96FF", "#0868D6",
                "#043C85",
                () -> {
                    DoctorPage doctor = new DoctorPage();
                    NavigationManager.navigateTo(doctor.getfromScene(NavigationManager::goBack));
                });

        StackPane rescueCard = createRoleCard(
                root, "Rescue",
                "Manage rescue reports\nand cases",
                SVG_AMBULANCE,
                "#FFFDF9", "#FDEFE0", "#FCE0C0", "#E3CEBC",
                "#FF7B00", "#EA4E00",
                "#FF8208", "#EB5200",
                "#FF982A", "#F7630C",
                "#9C3400",
                () -> {
                    RescuePage rescue = new RescuePage();
                    NavigationManager.navigateTo(rescue.getfromScene(NavigationManager::goBack));
                });

        StackPane adminCard = createRoleCard(
                root, "Admin",
                "Manage users and\nplatform activities",
                SVG_GEAR,
                "#FCFBFF", "#EFE9FA", "#DCD0F7", "#CBC2DE",
                "#7A3BE9", "#4F18C2",
                "#7536E2", "#4D17BD",
                "#8A4BF5", "#5F24D4",
                "#360D8A",
                () -> {
                    AdminPage admin = new AdminPage();
                    NavigationManager.navigateTo(admin.getfromScene(NavigationManager::goBack));
                });

        grid.add(userCard, 0, 0);
        grid.add(doctorCard, 1, 0);
        grid.add(rescueCard, 0, 1);
        grid.add(adminCard, 1, 1);

        return grid;
    }

    private StackPane createRoleCard(
            StackPane root,
            String role,
            String description,
            String iconSvgPath,
            String cardBgTop,
            String cardBgBottom,
            String cornerTint,
            String pawTint,
            String iconGradTop,
            String iconGradBottom,
            String btnGradLeft,
            String btnGradRight,
            String btnHoverLeft,
            String btnHoverRight,
            String btnShadowColor,
            Runnable action) {

        StackPane cardWrapper = new StackPane();
        cardWrapper.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        cardWrapper.setMinSize(0, 0); // NEVER push grid wider/taller than viewport

        DropShadow restingShadow = new DropShadow(20, 0, 7, Color.web("#031F08", 0.22));
        DropShadow hoverShadow = new DropShadow(28, 0, 12, Color.web("#021606", 0.36));
        cardWrapper.setEffect(restingShadow);

        Pane cardBgLayer = new Pane();
        cardBgLayer.setMouseTransparent(true);

        Region baseFill = new Region();
        baseFill.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 0.25, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web(cardBgTop)),
                        new Stop(1.0, Color.web(cardBgBottom))),
                new CornerRadii(CARD_RADIUS), Insets.EMPTY)));
        baseFill.prefWidthProperty().bind(cardBgLayer.widthProperty());
        baseFill.prefHeightProperty().bind(cardBgLayer.heightProperty());

        SVGPath cornerBlob = new SVGPath();
        cornerBlob.setContent("M0 0 L124 0 C110 40 94 64 58 88 C34 104 18 120 0 144 Z");
        cornerBlob.setFill(Color.web(cornerTint, 0.72));

        SVGPath pawDecor = createSvgIcon(SVG_PAW, 38, Color.web(pawTint, 0.52));
        pawDecor.setRotate(22);

        cardBgLayer.widthProperty().addListener((obs, oldV, newV) -> {
            pawDecor.setLayoutX(Math.max(12, newV.doubleValue() - 58));
            pawDecor.setLayoutY(16);
        });
        cardBgLayer.getChildren().addAll(baseFill, cornerBlob, pawDecor);

        Rectangle cardClip = new Rectangle();
        cardClip.setArcWidth(CARD_RADIUS * 2);
        cardClip.setArcHeight(CARD_RADIUS * 2);
        cardClip.widthProperty().bind(cardBgLayer.widthProperty());
        cardClip.heightProperty().bind(cardBgLayer.heightProperty());
        cardBgLayer.setClip(cardClip);

        Region cardBorder = new Region();
        cardBorder.setMouseTransparent(true);
        cardBorder.setBorder(new Border(new BorderStroke(
                Color.web("#FFFFFF", 0.85),
                BorderStrokeStyle.SOLID,
                new CornerRadii(CARD_RADIUS),
                new BorderWidths(1.4))));

        StackPane iconBadge = createRoleIconBadge(iconSvgPath, iconGradTop, iconGradBottom);

        Label titleLabel = new Label(role);
        titleLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 28));
        titleLabel.setTextFill(Color.web("#0A1F13"));

        Label descLabel = new Label(description);
        descLabel.setFont(Font.font("Segoe UI", FontWeight.MEDIUM, 15.5));
        descLabel.setTextFill(Color.web("#1D2C22"));
        descLabel.setTextAlignment(TextAlignment.CENTER);
        descLabel.setWrapText(true);
        descLabel.setAlignment(Pos.CENTER);

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        Button continueBtn = createGradientButton(
                "Continue as " + role + "  →",
                btnGradLeft, btnGradRight,
                btnHoverLeft, btnHoverRight,
                btnShadowColor,
                action);

        VBox content = new VBox(6, iconBadge, titleLabel, descLabel, spacer, continueBtn);
        content.setAlignment(Pos.TOP_CENTER);
        content.setPadding(new Insets(16, 18, 16, 18));

        // Smoothly scale badge, typography, padding, and button for 1280x720 ->
        // 1920x1080
        Runnable rescaleCard = () -> {
            double h = root.getHeight();
            if (h <= 0) {
                return;
            }
            double s = clamp(h / 880.0, 0.74, 1.08);
            double badgeSize = clamp(96 * s, 66, 104);
            iconBadge.setPrefSize(badgeSize, badgeSize);
            iconBadge.setMinSize(badgeSize, badgeSize);
            iconBadge.setMaxSize(badgeSize, badgeSize);
            if (iconBadge.getChildren().get(0) instanceof Circle c) {
                c.setRadius(badgeSize / 2.0);
            }
            if (iconBadge.getChildren().get(1) instanceof SVGPath icon) {
                scaleSvgTo(icon, badgeSize * 0.48);
            }

            titleLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, clamp(30 * s, 21, 32)));
            descLabel.setFont(Font.font("Segoe UI", FontWeight.MEDIUM, clamp(17 * s, 13, 18)));
            continueBtn.setFont(Font.font("Segoe UI", FontWeight.BOLD, clamp(16.5 * s, 13.5, 18)));
            continueBtn.setPrefHeight(clamp(50 * s, 38, 54));
            continueBtn.setMinHeight(clamp(44 * s, 36, 48));

            double padV = clamp(18 * s, 12, 22);
            double padH = clamp(20 * s, 14, 24);
            content.setPadding(new Insets(padV, padH, padV, padH));
            content.setSpacing(clamp(7 * s, 3, 9));
        };

        root.heightProperty().addListener((obs, o, n) -> rescaleCard.run());
        Platform.runLater(rescaleCard);

        cardWrapper.getChildren().addAll(cardBgLayer, cardBorder, content);
        applyCardHoverEffect(cardWrapper, restingShadow, hoverShadow);

        return cardWrapper;
    }

    private StackPane createRoleIconBadge(String svgContent, String gradTop, String gradBottom) {
        StackPane badge = new StackPane();
        badge.setPrefSize(92, 92);
        badge.setMinSize(66, 66);
        badge.setMaxSize(104, 104);

        Circle circle = new Circle(46);
        circle.setFill(new LinearGradient(0.15, 0, 0.85, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web(gradTop)),
                new Stop(1.0, Color.web(gradBottom))));
        circle.setEffect(new DropShadow(16, 0, 5, Color.web(gradBottom, 0.36)));

        SVGPath icon = createSvgIcon(svgContent, 44, Color.WHITE);
        badge.getChildren().addAll(circle, icon);
        return badge;
    }

    private Button createGradientButton(
            String text,
            String leftColor,
            String rightColor,
            String hoverLeftColor,
            String hoverRightColor,
            String shadowColor,
            Runnable action) {

        Button btn = new Button(text);
        btn.setFont(Font.font("Segoe UI", FontWeight.BOLD, 16));
        btn.setTextFill(Color.WHITE);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setPrefHeight(48);
        btn.setMinHeight(36);
        btn.setCursor(Cursor.HAND);
        btn.setPadding(new Insets(6, 14, 6, 14));

        Background normalBg = makeGradientBackground(leftColor, rightColor, 26);
        Background hoverBg = makeGradientBackground(hoverLeftColor, hoverRightColor, 26);
        DropShadow normalShadow = new DropShadow(12, 0, 4, Color.web(shadowColor, 0.34));
        DropShadow hoverShadow = new DropShadow(16, 0, 6, Color.web(shadowColor, 0.48));

        btn.setBackground(normalBg);
        btn.setEffect(normalShadow);

        btn.setOnMouseEntered(e -> {
            btn.setBackground(hoverBg);
            btn.setEffect(hoverShadow);
            ScaleTransition scale = new ScaleTransition(Duration.millis(140), btn);
            scale.setToX(1.018);
            scale.setToY(1.018);
            scale.setInterpolator(Interpolator.EASE_OUT);
            scale.play();
        });

        btn.setOnMouseExited(e -> {
            btn.setBackground(normalBg);
            btn.setEffect(normalShadow);
            ScaleTransition scale = new ScaleTransition(Duration.millis(140), btn);
            scale.setToX(1.0);
            scale.setToY(1.0);
            scale.setInterpolator(Interpolator.EASE_OUT);
            scale.play();
        });

        btn.setOnAction(e -> action.run());
        return btn;
    }

    private void applyCardHoverEffect(
            Node card,
            DropShadow restingShadow,
            DropShadow hoverShadow) {

        card.setOnMouseEntered(e -> {
            card.setEffect(hoverShadow);
            ScaleTransition scale = new ScaleTransition(Duration.millis(160), card);
            scale.setToX(1.016);
            scale.setToY(1.016);
            scale.setInterpolator(Interpolator.EASE_OUT);

            TranslateTransition lift = new TranslateTransition(Duration.millis(160), card);
            lift.setToY(-4);
            lift.setInterpolator(Interpolator.EASE_OUT);

            new ParallelTransition(scale, lift).play();
        });

        card.setOnMouseExited(e -> {
            card.setEffect(restingShadow);
            ScaleTransition scale = new ScaleTransition(Duration.millis(160), card);
            scale.setToX(1.0);
            scale.setToY(1.0);
            scale.setInterpolator(Interpolator.EASE_OUT);

            TranslateTransition lift = new TranslateTransition(Duration.millis(160), card);
            lift.setToY(0);
            lift.setInterpolator(Interpolator.EASE_OUT);

            new ParallelTransition(scale, lift).play();
        });
    }

    // -------------------------------------------------------------------------
    // HELPERS
    // -------------------------------------------------------------------------

    private static double clamp(double val, double min, double max) {
        return Math.max(min, Math.min(max, val));
    }

    private SVGPath createSvgIcon(String svgPathData, double targetSize, Color fillColor) {
        SVGPath path = new SVGPath();
        path.setContent(svgPathData);
        path.setFill(fillColor);
        scaleSvgTo(path, targetSize);
        return path;
    }

    private void scaleSvgTo(SVGPath path, double targetSize) {
        var bounds = path.getBoundsInLocal();
        double maxDim = Math.max(bounds.getWidth(), bounds.getHeight());
        if (maxDim > 0) {
            double scale = targetSize / maxDim;
            path.setScaleX(scale);
            path.setScaleY(scale);
        }
    }

    private Background makeGradientBackground(String startHex, String endHex, double radius) {
        return new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web(startHex)),
                        new Stop(1.0, Color.web(endHex))),
                new CornerRadii(radius), Insets.EMPTY));
    }

    private String pickFont(String... candidates) {
        var available = Font.getFamilies();
        for (String candidate : candidates) {
            if (available.contains(candidate)) {
                return candidate;
            }
        }
        return "Arial";
    }

    private Image loadImage(String path) {
        try {
            var resourceUrl = getClass().getResource(path);
            if (resourceUrl == null) {
                System.out.println("IMAGE NOT FOUND: " + path);
                return null;
            }
            Image image = new Image(resourceUrl.toExternalForm());
            if (image.isError()) {
                System.out.println("IMAGE ERROR: " + path);
                return null;
            }
            return image;
        } catch (Exception e) {
            System.out.println("IMAGE LOADING ERROR: " + path);
            return null;
        }
    }
}
