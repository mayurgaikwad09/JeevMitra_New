package com.techyuva.view.Login;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.RoleAuthGuard;
import com.techyuva.Services.SessionManager;
import com.techyuva.model.UserProfile;
import com.techyuva.view.User.Home;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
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
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.util.prefs.Preferences;

public class user {

    public Scene fromScene;

    private static final double DEFAULT_WIDTH = 1366;
    private static final double DEFAULT_HEIGHT = 768;

    private static final String PREF_REMEMBER_ENABLED = "jeevmitra.user.rememberEnabled";
    private static final String PREF_REMEMBERED_EMAIL = "jeevmitra.user.rememberedEmail";

    // Palette matching the JeevMitra reference
    private static final String DARK_GREEN = "#064E3B";
    private static final String PRIMARY_GREEN = "#008F50";
    private static final String BRIGHT_GREEN = "#20C85A";
    private static final String LIGHT_GREEN = "#E9F7E9";
    private static final String BG_COLOR = "#F8FCF8";

    // Vector icon SVG paths
    private static final String SVG_PAW =
            "M12 10.8c-2.6 0-4.9 2.3-4.9 4.9 0 1.8 1.2 3.1 2.7 3.1.9 0 1.5-.4 2.2-.4s1.3.4 2.2.4"
                    + "c1.5 0 2.7-1.3 2.7-3.1 0-2.6-2.3-4.9-4.9-4.9z"
                    + "M6.1 11.4c1.2 0 2.2-1.2 2.2-2.7S7.3 6 6.1 6 3.9 7.2 3.9 8.7s1 2.7 2.2 2.7z"
                    + "M9.6 7.9c1.2 0 2.1-1.3 2.1-2.9S10.8 2.1 9.6 2.1 7.5 3.4 7.5 5s.9 2.9 2.1 2.9z"
                    + "M14.4 7.9c1.2 0 2.1-1.3 2.1-2.9S15.6 2.1 14.4 2.1s-2.1 1.3-2.1 2.9.9 2.9 2.1 2.9z"
                    + "M17.9 11.4c1.2 0 2.2-1.2 2.2-2.7S19.1 6 17.9 6s-2.2 1.2-2.2 2.7 1 2.7 2.2 2.7z";

    private static final String SVG_ENVELOPE =
            "M3 5h18c1.1 0 2 .9 2 2v10c0 1.1-.9 2-2 2H3c-1.1 0-2-.9-2-2V7c0-1.1.9-2 2-2z"
                    + "m0 2.1l9 5.6 9-5.6V7H3v.1zm18 9.9V9.4l-9 5.6-9-5.6V17h18z";

    private static final String SVG_LOCK =
            "M18 9h-1V7a5 5 0 0 0-10 0v2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-8"
                    + "a2 2 0 0 0-2-2zm-9-2a3 3 0 0 1 6 0v2H9V7zm3 10a1.8 1.8 0 1 1 0-3.6 1.8 1.8 0 0 1 0 3.6z";

    private static final String SVG_EYE =
            "M12 5C6.5 5 2 9.2 1 12c1 2.8 5.5 7 11 7s10-4.2 11-7c-1-2.8-5.5-7-11-7z"
                    + "m0 11.5A4.5 4.5 0 1 1 12 7.5a4.5 4.5 0 0 1 0 9zm0-7a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z";

    private static final String SVG_EYE_OFF =
            "M2.4 3.8L3.8 2.4l17.8 17.8-1.4 1.4-2.8-2.8A11.8 11.8 0 0 1 12 20c-5.5 0-10-4.2-11-7"
                    + " .6-1.7 2.2-3.9 4.5-5.4L2.4 3.8zm5.9 5.9l1.5 1.5a2.5 2.5 0 0 0 3 3l1.5 1.5"
                    + "A4.4 4.4 0 0 1 8.3 9.7zM12 5c5.5 0 10 4.2 11 7-.5 1.5-1.8 3.3-3.6 4.7l-1.5-1.5"
                    + "c1.4-1 2.5-2.3 3-3.2-1-2.1-4.6-5-8.9-5-1.1 0-2.1.2-3.1.5L7.3 5.9A11.3 11.3 0 0 1 12 5z";

    private static final String SVG_LOGIN_ARROW =
            "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm1.2 5.4l4.6 4.6-4.6 4.6-1.4-1.4"
                    + " 2.2-2.2H6.5v-2H14l-2.2-2.2 1.4-1.4z";

    private static final String SVG_HOME =
            "M12 3L3 10.6h2.4V20h4.9v-5.6h3.4V20h4.9v-9.4H21L12 3z";

    private final FirebaseAuthService authService = new FirebaseAuthService();
    private final FirestoreUserService userService = new FirestoreUserService();
    private final Preferences prefs = Preferences.userNodeForPackage(user.class);

    public Scene getfromScene(Runnable goToUser) {
        StackPane root = new StackPane();
        root.setMinSize(0, 0);
        root.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        root.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#F7FCF7")),
                        new Stop(0.55, Color.web(BG_COLOR)),
                        new Stop(1.0, Color.web("#EFF9EF"))),
                CornerRadii.EMPTY, Insets.EMPTY)));

        Rectangle rootClip = new Rectangle();
        rootClip.widthProperty().bind(root.widthProperty());
        rootClip.heightProperty().bind(root.heightProperty());
        root.setClip(rootClip);

        // Layer 1: Decorative ambient glow, paw prints, top-right leaves & layered bottom waves
        Node decorativeLayer = createDecorativeBackground(root);

        // Layer 2: Two-section responsive horizontal layout (48% left / 52% right)
        HBox splitLayout = new HBox();
        splitLayout.setAlignment(Pos.CENTER);
        splitLayout.setMinSize(0, 0);

        StackPane leftSection = createLeftSection();
        StackPane rightSection = createRightLoginSection(goToUser);

        leftSection.prefWidthProperty().bind(root.widthProperty().multiply(0.48));
        leftSection.maxWidthProperty().bind(root.widthProperty().multiply(0.48));
        leftSection.minWidthProperty().set(0);
        rightSection.prefWidthProperty().bind(root.widthProperty().multiply(0.52));
        rightSection.maxWidthProperty().bind(root.widthProperty().multiply(0.52));
        rightSection.minWidthProperty().set(0);

        HBox.setHgrow(leftSection, Priority.NEVER);
        HBox.setHgrow(rightSection, Priority.ALWAYS);

        splitLayout.getChildren().addAll(leftSection, rightSection);
        root.getChildren().addAll(decorativeLayer, splitLayout);

        // Compact-screen safe scale (keeps 1366x768+ pixel-identical while preventing 1280x720 clipping)
        Runnable fitScale = () -> {
            double h = root.getHeight();
            double w = root.getWidth();
            if (w <= 0 || h <= 0) {
                return;
            }
            double s = Math.min(1.0, Math.min(w / 1280.0, h / 720.0));
            leftSection.setScaleX(s);
            leftSection.setScaleY(s);
            rightSection.setScaleX(s);
            rightSection.setScaleY(s);
        };
        root.widthProperty().addListener((obs, o, n) -> fitScale.run());
        root.heightProperty().addListener((obs, o, n) -> fitScale.run());
        Platform.runLater(fitScale);

        Scene sc = new Scene(root, DEFAULT_WIDTH, DEFAULT_HEIGHT);
        this.fromScene = sc;
        return sc;
    }

    // -------------------------------------------------------------------------
    // BACKGROUND DECORATIONS (PAW PRINTS, LEAVES, LAYERED GREEN WAVES)
    // -------------------------------------------------------------------------

    private Pane createDecorativeBackground(StackPane root) {
        Pane layer = new Pane();
        layer.setMouseTransparent(true);
        layer.setManaged(false);

        // Soft pale-green glow behind upper-right card edge
        Region ambientGlow = new Region();
        ambientGlow.setPrefSize(560, 460);
        ambientGlow.setBackground(new Background(new BackgroundFill(
                new RadialGradient(0, 0, 0.5, 0.45, 0.5, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#D4F4D4", 0.72)),
                        new Stop(0.55, Color.web("#E9F7E9", 0.35)),
                        new Stop(1.0, Color.TRANSPARENT)),
                CornerRadii.EMPTY, Insets.EMPTY)));

        // Subtle background paw prints
        SVGPath paw1 = createBgPaw(56, -24, 0.28);
        SVGPath paw2 = createBgPaw(52, -16, 0.24);
        SVGPath paw3 = createBgPaw(50, -32, 0.22);
        SVGPath paw4 = createBgPaw(54, 18, 0.26);
        SVGPath paw5 = createBgPaw(52, 24, 0.24);

        // Top-right green leaf branch decoration
        Pane leafCluster = createTopRightLeaves();

        // Bottom layered curved green waves
        Path backWave = new Path();
        backWave.setStroke(Color.TRANSPARENT);
        backWave.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#8EE05A", 0.90)),
                new Stop(0.35, Color.web("#55CC3B", 0.75)),
                new Stop(0.75, Color.web("#8EE05A", 0.72)),
                new Stop(1.0, Color.web("#74D445", 0.92))));

        Path midWave = new Path();
        midWave.setStroke(Color.TRANSPARENT);
        midWave.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#2CC74D")),
                new Stop(0.5, Color.web("#18A84B")),
                new Stop(1.0, Color.web("#2FC147"))));

        Path frontWave = new Path();
        frontWave.setStroke(Color.TRANSPARENT);
        frontWave.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#045A29")),
                new Stop(0.45, Color.web("#00823E")),
                new Stop(1.0, Color.web("#0A6C30"))));

        // Small dark-green paw prints nestled into the waves
        SVGPath wavePawLeftBig = createSvgIcon(SVG_PAW, 44, Color.web("#053D21", 0.78));
        wavePawLeftBig.setRotate(-18);
        SVGPath wavePawLeftSmall = createSvgIcon(SVG_PAW, 28, Color.web("#053D21", 0.75));
        wavePawLeftSmall.setRotate(14);
        SVGPath wavePawRight = createSvgIcon(SVG_PAW, 30, Color.web("#053D21", 0.72));
        wavePawRight.setRotate(-12);

        Runnable layout = () -> {
            double w = root.getWidth();
            double h = root.getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }

            ambientGlow.setLayoutX(w * 0.44);
            ambientGlow.setLayoutY(h * -0.06);

            // Position subtle paw prints around margins
            paw1.setLayoutX(w * 0.032);
            paw1.setLayoutY(h * 0.075);
            paw2.setLayoutX(w * 0.015);
            paw2.setLayoutY(h * 0.27);
            paw3.setLayoutX(w * 0.006);
            paw3.setLayoutY(h * 0.62);
            paw4.setLayoutX(w * 0.405);
            paw4.setLayoutY(h * 0.075);
            paw5.setLayoutX(w * 0.935);
            paw5.setLayoutY(h * 0.31);

            leafCluster.setLayoutX(w - 285);
            leafCluster.setLayoutY(-22);

            // Layered curved green wave geometry
            double base = h;
            backWave.getElements().setAll(
                    new MoveTo(0, base - h * 0.24),
                    new CubicCurveTo(
                            w * 0.14, base - h * 0.15,
                            w * 0.32, base - h * 0.07,
                            w * 0.50, base - h * 0.045),
                    new CubicCurveTo(
                            w * 0.72, base - h * 0.015,
                            w * 0.88, base - h * 0.11,
                            w * 0.93, base - h * 0.26),
                    new CubicCurveTo(
                            w * 0.955, base - h * 0.34,
                            w * 0.985, base - h * 0.36,
                            w, base - h * 0.42),
                    new LineTo(w, base),
                    new LineTo(0, base),
                    new ClosePath());

            midWave.getElements().setAll(
                    new MoveTo(0, base - h * 0.18),
                    new CubicCurveTo(
                            w * 0.16, base - h * 0.08,
                            w * 0.34, base - h * 0.06,
                            w * 0.52, base - h * 0.03),
                    new CubicCurveTo(
                            w * 0.72, base - h * 0.002,
                            w * 0.88, base - h * 0.08,
                            w, base - h * 0.23),
                    new LineTo(w, base),
                    new LineTo(0, base),
                    new ClosePath());

            frontWave.getElements().setAll(
                    new MoveTo(0, base - h * 0.13),
                    new CubicCurveTo(
                            w * 0.17, base - h * 0.10,
                            w * 0.34, base - h * 0.045,
                            w * 0.53, base - h * 0.025),
                    new CubicCurveTo(
                            w * 0.72, base - h * 0.005,
                            w * 0.86, base - h * 0.075,
                            w, base - h * 0.115),
                    new LineTo(w, base),
                    new LineTo(0, base),
                    new ClosePath());

            wavePawLeftBig.setLayoutX(w * 0.014);
            wavePawLeftBig.setLayoutY(h - 78);
            wavePawLeftSmall.setLayoutX(w * 0.068);
            wavePawLeftSmall.setLayoutY(h - 46);
            wavePawRight.setLayoutX(w * 0.945);
            wavePawRight.setLayoutY(h - 56);
        };

        root.widthProperty().addListener((obs, o, n) -> layout.run());
        root.heightProperty().addListener((obs, o, n) -> layout.run());
        Platform.runLater(layout);

        layer.getChildren().addAll(
                ambientGlow, paw1, paw2, paw3, paw4, paw5,
                leafCluster, backWave, midWave, frontWave,
                wavePawLeftBig, wavePawLeftSmall, wavePawRight);
        return layer;
    }

    private SVGPath createBgPaw(double size, double rotateDeg, double opacity) {
        SVGPath paw = createSvgIcon(SVG_PAW, size, Color.web("#9AD09C", opacity));
        paw.setRotate(rotateDeg);
        return paw;
    }

    private Pane createTopRightLeaves() {
        Pane cluster = new Pane();
        cluster.setPrefSize(310, 260);

        cluster.getChildren().addAll(
                makeLeaf(125, -34, 108, 48, 136, "#6AD428", "#2B8A14"),
                makeLeaf(178, 8, 120, 54, 152, "#9CE83C", "#399F1A"),
                makeLeaf(224, 58, 106, 46, 118, "#7BD92D", "#227811"),
                makeLeaf(162, 72, 98, 42, 132, "#A8EC45", "#43AA1D"),
                makeLeaf(96, 10, 88, 38, 165, "#83DC31", "#2B8C15")
        );
        return cluster;
    }

    private Node makeLeaf(double x, double y, double len, double wid, double angle, String c1, String c2) {
        SVGPath leaf = new SVGPath();
        leaf.setContent("M0 0 C" + (len * 0.35) + " " + (-wid) + " "
                + (len * 0.78) + " " + (-wid * 0.55) + " " + len + " 0 C"
                + (len * 0.78) + " " + (wid * 0.55) + " "
                + (len * 0.35) + " " + wid + " 0 0 Z");
        leaf.setFill(new LinearGradient(0, 0, 1, 0.5, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web(c2)),
                new Stop(0.55, Color.web(c1)),
                new Stop(1.0, Color.web("#D4F872"))));
        leaf.setLayoutX(x);
        leaf.setLayoutY(y);
        leaf.setRotate(angle);
        leaf.setEffect(new DropShadow(10, 0, 3, Color.web("#144D18", 0.22)));
        return leaf;
    }

    // -------------------------------------------------------------------------
    // LEFT SECTION: PAW-SHAPED ANIMAL PHOTO, LOGO, BRAND, SLOGAN
    // -------------------------------------------------------------------------

    private StackPane createLeftSection() {
        StackPane leftPane = new StackPane();
        leftPane.setAlignment(Pos.CENTER);

        VBox content = new VBox(16);
        content.setAlignment(Pos.CENTER);
        content.setPadding(new Insets(18, 16, 48, 42));

        Node pawFrame = createPawAnimalFrame(468, 408);
        HBox brandRow = createBrandHeader();
        VBox sloganBox = createSloganBlock();

        VBox.setMargin(brandRow, new Insets(-6, 0, 0, 0));
        VBox.setMargin(sloganBox, new Insets(2, 0, 0, 32));

        content.getChildren().addAll(pawFrame, brandRow, sloganBox);
        leftPane.getChildren().add(content);
        return leftPane;
    }

    private Node createPawAnimalFrame(double width, double height) {
        Pane frame = new Pane();
        frame.setPrefSize(width, height);
        frame.setMinSize(width, height);
        frame.setMaxSize(width, height);

        // Build clean concentric paw silhouette (outer white border & inner photo clip)
        Shape pawOutlineOuter = buildPawSilhouette(width, height, 0.0);
        pawOutlineOuter.setFill(Color.WHITE);
        pawOutlineOuter.setEffect(new DropShadow(22, 0, 9, Color.web("#064E3B", 0.16)));

        Shape pawClipShape = buildPawSilhouette(width, height, 11.0);

        StackPane photoLayer = new StackPane();
        photoLayer.setPrefSize(width, height);
        photoLayer.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0, Color.web("#48B82A")),
                        new Stop(1, Color.web("#146218"))),
                CornerRadii.EMPTY, Insets.EMPTY)));

        // Load 4 local offline animal-care images (fallback to original hero image if any missing)
        String[] slidePaths = {
                "/images/slideshow/animal1.jpg",
                "/images/slideshow/animal2.jpg",
                "/images/slideshow/animal3.jpg",
                "/images/slideshow/animal4.jpg"
        };
        java.util.List<Image> slides = new java.util.ArrayList<>();
        for (String p : slidePaths) {
            Image img = loadImage(p);
            if (img != null && !img.isError() && img.getWidth() > 0 && img.getHeight() > 0) {
                slides.add(img);
            }
        }
        if (slides.isEmpty()) {
            Image fallback = loadImage("/assets/Image/login-hero-bg.jpg");
            if (fallback != null && !fallback.isError()) {
                slides.add(fallback);
            }
        }

        if (!slides.isEmpty()) {
            ColorAdjust tone = new ColorAdjust(0.0, 0.12, 0.08, 0.0);

            ImageView viewA = new ImageView();
            viewA.setSmooth(true);
            viewA.setPreserveRatio(true);
            viewA.setEffect(tone);

            ImageView viewB = new ImageView();
            viewB.setSmooth(true);
            viewB.setPreserveRatio(true);
            viewB.setEffect(tone);
            viewB.setOpacity(0.0);

            fitSlideToPawFrame(viewA, slides.get(0), width, height);
            Pane imgHolder = new Pane(viewA, viewB);
            imgHolder.setPrefSize(width, height);
            photoLayer.getChildren().add(imgHolder);

            if (slides.size() > 1) {
                final ImageView[] front = {viewA};
                final ImageView[] back = {viewB};
                final int[] currentIndex = {0};

                Timeline slideshow = new Timeline(new KeyFrame(Duration.seconds(3.5), ev -> {
                    int nextIndex = (currentIndex[0] + 1) % slides.size();
                    Image nextImg = slides.get(nextIndex);
                    currentIndex[0] = nextIndex;

                    ImageView incoming = back[0];
                    ImageView outgoing = front[0];
                    fitSlideToPawFrame(incoming, nextImg, width, height);
                    incoming.setOpacity(0.0);
                    incoming.toFront();

                    FadeTransition fadeIn = new FadeTransition(Duration.millis(850), incoming);
                    fadeIn.setFromValue(0.0);
                    fadeIn.setToValue(1.0);
                    fadeIn.setInterpolator(Interpolator.EASE_BOTH);

                    FadeTransition fadeOut = new FadeTransition(Duration.millis(850), outgoing);
                    fadeOut.setFromValue(outgoing.getOpacity());
                    fadeOut.setToValue(0.0);
                    fadeOut.setInterpolator(Interpolator.EASE_BOTH);

                    ParallelTransition crossFade = new ParallelTransition(fadeIn, fadeOut);
                    crossFade.setOnFinished(done -> {
                        front[0] = incoming;
                        back[0] = outgoing;
                    });
                    crossFade.play();
                }));
                slideshow.setCycleCount(Timeline.INDEFINITE);
                slideshow.play();

                // Lifecycle safety: stop slideshow when leaving User Login, resume if re-attached
                frame.sceneProperty().addListener((obs, oldScene, newScene) -> {
                    if (newScene == null) {
                        slideshow.stop();
                    } else if (slideshow.getStatus() != Timeline.Status.RUNNING) {
                        slideshow.play();
                    }
                });
            }
        }

        photoLayer.setClip(pawClipShape);

        frame.getChildren().addAll(pawOutlineOuter, photoLayer);
        return frame;
    }

    /** Scales & centers a slideshow photo cleanly inside the paw frame with zero distortion. */
    private void fitSlideToPawFrame(ImageView iv, Image img, double frameW, double frameH) {
        if (iv == null || img == null || img.getWidth() <= 0 || img.getHeight() <= 0) return;
        double scale = Math.max(frameW / img.getWidth(), frameH / img.getHeight()) * 1.06;
        double drawW = img.getWidth() * scale;
        double drawH = img.getHeight() * scale;
        iv.setImage(img);
        iv.setFitWidth(drawW);
        iv.setFitHeight(drawH);
        iv.setLayoutX((frameW - drawW) / 2.0);
        // Slightly anchor toward bottom so pets sit inside the main paw pad and greenery fills the 4 toes
        iv.setLayoutY((frameH - drawH) * 0.85);
    }

    private Shape buildPawSilhouette(double w, double h, double insetPx) {
        double cx = w * 0.50;
        double cy = h * 0.50;

        // Main broad kidney/bean pad centered in lower-center of the paw frame
        Ellipse mainCenter = new Ellipse(cx - w * 0.015, cy + h * 0.145,
                Math.max(10, w * 0.258 - insetPx), Math.max(10, h * 0.238 - insetPx));
        Ellipse mainLeft = new Ellipse(cx - w * 0.195, cy + h * 0.195,
                Math.max(10, w * 0.168 - insetPx), Math.max(10, h * 0.180 - insetPx));
        Ellipse mainRight = new Ellipse(cx + w * 0.145, cy + h * 0.195,
                Math.max(10, w * 0.168 - insetPx), Math.max(10, h * 0.180 - insetPx));

        // Four upper toe pads fanning cleanly above the main pad (same centers -> concentric border!)
        Ellipse toe1 = new Ellipse(cx - w * 0.305, cy - h * 0.125,
                Math.max(10, w * 0.106 - insetPx), Math.max(10, h * 0.128 - insetPx));
        toe1.setRotate(-28);

        Ellipse toe2 = new Ellipse(cx - w * 0.115, cy - h * 0.315,
                Math.max(10, w * 0.109 - insetPx), Math.max(10, h * 0.136 - insetPx));
        toe2.setRotate(-12);

        Ellipse toe3 = new Ellipse(cx + w * 0.125, cy - h * 0.305,
                Math.max(10, w * 0.109 - insetPx), Math.max(10, h * 0.136 - insetPx));
        toe3.setRotate(14);

        Ellipse toe4 = new Ellipse(cx + w * 0.305, cy - h * 0.105,
                Math.max(10, w * 0.105 - insetPx), Math.max(10, h * 0.126 - insetPx));
        toe4.setRotate(30);

        Shape union = Shape.union(mainCenter, mainLeft);
        union = Shape.union(union, mainRight);
        union = Shape.union(union, toe1);
        union = Shape.union(union, toe2);
        union = Shape.union(union, toe3);
        union = Shape.union(union, toe4);
        return union;
    }

    private HBox createBrandHeader() {
        Node heartLogo = createJeevMitraHeartLogo(92);

        Region divider = new Region();
        divider.setMinWidth(1.8);
        divider.setPrefWidth(1.8);
        divider.setMaxWidth(1.8);
        divider.setPrefHeight(78);
        divider.setMaxHeight(78);
        divider.setBackground(new Background(new BackgroundFill(
                Color.web("#183226", 0.72), CornerRadii.EMPTY, Insets.EMPTY)));

        Text jeevText = new Text("Jeev");
        jeevText.setFont(Font.font("Segoe UI", FontWeight.BOLD, 52));
        jeevText.setFill(Color.web(DARK_GREEN));

        Text mitraText = new Text("Mitra");
        mitraText.setFont(Font.font("Segoe UI", FontWeight.BOLD, 52));
        mitraText.setFill(Color.web(BRIGHT_GREEN));

        HBox titleRow = new HBox(0, jeevText, mitraText);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        Text tagline = new Text("Animal Rescue & Care");
        tagline.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 21));
        tagline.setFill(Color.web("#1D3328"));

        VBox textGroup = new VBox(-6, titleRow, tagline);
        textGroup.setAlignment(Pos.CENTER_LEFT);

        HBox row = new HBox(16, heartLogo, divider, textGroup);
        row.setAlignment(Pos.CENTER);
        return row;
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
        outerHeart.setFill(Color.web(DARK_GREEN));
        outerHeart.setScaleX(s);
        outerHeart.setScaleY(s);

        SVGPath innerHeart = new SVGPath();
        innerHeart.setContent(
                "M50 86 C45 80 14 56 14 32 C14 18 24 9.5 36 9.5 C43 9.5 47 13.5 50 19 "
                        + "C53 13.5 57 9.5 64 9.5 C76 9.5 86 18 86 32 C86 56 55 80 50 86 Z");
        innerHeart.setFill(new LinearGradient(0.1, 0, 0.9, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#52EE36")),
                new Stop(0.5, Color.web("#16B83C")),
                new Stop(1.0, Color.web("#00823E"))));
        innerHeart.setScaleX(s);
        innerHeart.setScaleY(s);

        SVGPath whiteInner = new SVGPath();
        whiteInner.setContent(
                "M50 86 C37 74 22 60 22 44 C22 36 28 31 35 31 C39 31 41 25 46 25 "
                        + "C50 25 54 27 57 32 C60 37 59 42 54 44 C50 46 49 52 50 61 "
                        + "C54 55 60 47 68 45 C74 44 79 47 80 54 C74 66 60 77 50 86 Z");
        whiteInner.setFill(Color.WHITE);
        whiteInner.setScaleX(s);
        whiteInner.setScaleY(s);

        SVGPath pawAccent = createSvgIcon(SVG_PAW, 18 * s, Color.WHITE);
        pawAccent.setLayoutX(62 * s);
        pawAccent.setLayoutY(22 * s);
        pawAccent.setRotate(22);

        logo.getChildren().addAll(outerHeart, innerHeart, whiteInner, pawAccent);

        outerHeart.setLayoutX((size - outerHeart.getBoundsInLocal().getWidth()) / 2.0 - outerHeart.getBoundsInLocal().getMinX());
        outerHeart.setLayoutY((size * 0.94 - outerHeart.getBoundsInLocal().getHeight()) / 2.0 - outerHeart.getBoundsInLocal().getMinY());
        innerHeart.setLayoutX((size - innerHeart.getBoundsInLocal().getWidth()) / 2.0 - innerHeart.getBoundsInLocal().getMinX());
        innerHeart.setLayoutY((size * 0.94 - innerHeart.getBoundsInLocal().getHeight()) / 2.0 - innerHeart.getBoundsInLocal().getMinY());
        whiteInner.setLayoutX(outerHeart.getLayoutX() + 1 * s);
        whiteInner.setLayoutY(outerHeart.getLayoutY() + 12 * s);

        return logo;
    }

    private VBox createSloganBlock() {
        String scriptFont = pickFont("Segoe Script", "Segoe Print", "Bradley Hand ITC", "Arial");

        Text line1 = new Text("Care today...");
        line1.setFont(Font.font(scriptFont, FontWeight.BOLD, 30));
        line1.setFill(Color.web(DARK_GREEN));

        Text line2 = new Text("Hope tomorrow...");
        line2.setFont(Font.font(scriptFont, FontWeight.BOLD, 30));
        line2.setFill(Color.web(DARK_GREEN));

        SVGPath underline = new SVGPath();
        underline.setContent("M2 6 Q92 0 198 3");
        underline.setStroke(Color.web("#25BD3F"));
        underline.setStrokeWidth(3.0);
        underline.setStrokeLineCap(StrokeLineCap.ROUND);
        underline.setFill(Color.TRANSPARENT);
        VBox.setMargin(underline, new Insets(2, 0, 0, 56));

        VBox lines = new VBox(-6, line1, line2, underline);
        lines.setRotate(-2.5);

        SVGPath smallHeart = new SVGPath();
        smallHeart.setContent(
                "M22 40 C17 35 2 22 2 12 C2 5.8 7 2 13 2 C17 2 19.5 4.6 22 7.8 "
                        + "C24.5 4.6 27 2 31 2 C37 2 42 5.8 42 12 C42 22 27 35 22 40 Z");
        smallHeart.setFill(Color.TRANSPARENT);
        smallHeart.setStroke(Color.web("#25BD3F"));
        smallHeart.setStrokeWidth(3.4);
        smallHeart.setStrokeLineJoin(StrokeLineJoin.ROUND);
        smallHeart.setRotate(14);
        HBox.setMargin(smallHeart, new Insets(34, 0, 0, 12));

        HBox row = new HBox(4, lines, smallHeart);
        row.setAlignment(Pos.CENTER);

        return new VBox(row);
    }

    // -------------------------------------------------------------------------
    // RIGHT SECTION: WHITE ROUNDED LOGIN CARD
    // -------------------------------------------------------------------------

    private StackPane createRightLoginSection(Runnable goToUser) {
        StackPane rightPane = new StackPane();
        rightPane.setAlignment(Pos.CENTER);
        rightPane.setPadding(new Insets(56, 56, 52, 16));

        StackPane cardWithHeader = new StackPane();
        cardWithHeader.setAlignment(Pos.TOP_CENTER);
        cardWithHeader.setMaxWidth(560);
        cardWithHeader.setPrefWidth(540);
        cardWithHeader.setMaxHeight(Region.USE_PREF_SIZE);

        // White rounded card surface (fixed vertical fit so 1920x1080 centers cleanly!)
        VBox card = new VBox(15);
        card.setAlignment(Pos.TOP_CENTER);
        card.setPadding(new Insets(90, 44, 30, 44));
        card.setMaxWidth(560);
        card.setPrefWidth(540);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.setBackground(new Background(new BackgroundFill(
                Color.WHITE, new CornerRadii(32), Insets.EMPTY)));
        card.setBorder(new Border(new BorderStroke(
                Color.web("#D4EDD8"),
                BorderStrokeStyle.SOLID,
                new CornerRadii(32),
                new BorderWidths(1.4))));
        card.setEffect(new DropShadow(36, 0, 14, Color.web("#064E3B", 0.14)));
        StackPane.setMargin(card, new Insets(36, 0, 0, 0));

        // Subtle lines flanking subtitle
        Region leftRule = makeThinRule("#D3DFD6");
        Region rightRule = makeThinRule("#D3DFD6");
        Text subtitle = new Text("Enter your details to continue");
        subtitle.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 17));
        subtitle.setFill(Color.web("#1D3328"));
        HBox subtitleRow = new HBox(12, leftRule, subtitle, rightRule);
        subtitleRow.setAlignment(Pos.CENTER);
        VBox.setMargin(subtitleRow, new Insets(4, 0, 6, 0));

        // Email field with green envelope icon
        TextField emailField = new TextField();
        emailField.setPromptText("Email Address");
        emailField.setFocusTraversable(false);
        HBox emailContainer = createIconInputRow(SVG_ENVELOPE, emailField, null);

        // Password field + toggleable plain TextField synced bidirectionally
        PasswordField passField = new PasswordField();
        passField.setPromptText("Password");
        passField.setFocusTraversable(false);

        TextField visiblePassField = new TextField();
        visiblePassField.setPromptText("Password");
        visiblePassField.setFocusTraversable(false);
        visiblePassField.setVisible(false);
        visiblePassField.setManaged(false);
        visiblePassField.textProperty().bindBidirectional(passField.textProperty());

        SVGPath eyeIcon = createSvgIcon(SVG_EYE_OFF, 22, Color.web("#2B4138"));
        Button togglePassBtn = new Button();
        togglePassBtn.setGraphic(eyeIcon);
        togglePassBtn.setBackground(Background.EMPTY);
        togglePassBtn.setCursor(Cursor.HAND);
        togglePassBtn.setPadding(new Insets(4, 6, 4, 6));
        togglePassBtn.setFocusTraversable(false);
        togglePassBtn.setOnAction(e -> {
            boolean showing = visiblePassField.isVisible();
            if (showing) {
                visiblePassField.setVisible(false);
                visiblePassField.setManaged(false);
                passField.setVisible(true);
                passField.setManaged(true);
                eyeIcon.setContent(SVG_EYE_OFF);
                passField.requestFocus();
                passField.positionCaret(passField.getText().length());
            } else {
                passField.setVisible(false);
                passField.setManaged(false);
                visiblePassField.setVisible(true);
                visiblePassField.setManaged(true);
                eyeIcon.setContent(SVG_EYE);
                visiblePassField.requestFocus();
                visiblePassField.positionCaret(visiblePassField.getText().length());
            }
            scaleSvgTo(eyeIcon, 22);
        });

        StackPane passwordStack = new StackPane(passField, visiblePassField);
        passwordStack.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(passwordStack, Priority.ALWAYS);
        HBox passwordContainer = createIconInputRow(SVG_LOCK, passwordStack, togglePassBtn);

        // Remember Me (persists email only, never password) & Forgot Password?
        CheckBox rememberCheck = new CheckBox("Remember Me");
        rememberCheck.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 14));
        rememberCheck.setTextFill(Color.web("#1D3328"));
        rememberCheck.setCursor(Cursor.HAND);
        rememberCheck.setStyle("-fx-focus-color: #008F50; -fx-faint-focus-color: transparent;");

        boolean remembered = prefs.getBoolean(PREF_REMEMBER_ENABLED, false);
        if (remembered) {
            rememberCheck.setSelected(true);
            emailField.setText(prefs.get(PREF_REMEMBERED_EMAIL, ""));
        }

        Hyperlink forgotLink = new Hyperlink("Forgot Password?");
        forgotLink.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
        forgotLink.setTextFill(Color.web("#007D42"));
        forgotLink.setBorder(Border.EMPTY);
        forgotLink.setPadding(Insets.EMPTY);
        forgotLink.setUnderline(true);

        Region optionsSpacer = new Region();
        HBox.setHgrow(optionsSpacer, Priority.ALWAYS);
        HBox optionsRow = new HBox(rememberCheck, optionsSpacer, forgotLink);
        optionsRow.setAlignment(Pos.CENTER);
        VBox.setMargin(optionsRow, new Insets(2, 6, 2, 6));

        // Inline status / error message
        Label statusLabel = new Label();
        statusLabel.setWrapText(true);
        statusLabel.setMaxWidth(Double.MAX_VALUE);
        statusLabel.setAlignment(Pos.CENTER);
        statusLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        statusLabel.setTextFill(Color.web("#C62828"));
        statusLabel.setMinHeight(18);
        VBox.setMargin(statusLabel, new Insets(-6, 0, -4, 0));

        // Full-width rounded green gradient Login button
        Button loginBtn = createLoginButton();

        // Divider with small centered paw icon
        Region divLeft = makeThinRule("#D3DFD6");
        SVGPath smallPaw = createSvgIcon(SVG_PAW, 19, Color.web(DARK_GREEN));
        Region divRight = makeThinRule("#D3DFD6");
        HBox pawDivider = new HBox(12, divLeft, smallPaw, divRight);
        pawDivider.setAlignment(Pos.CENTER);
        VBox.setMargin(pawDivider, new Insets(2, 0, 0, 0));

        // Registration prompt linking to existing RegisterPage
        Label noAccountLbl = new Label("Don't have an account?");
        noAccountLbl.setFont(Font.font("Segoe UI", FontWeight.MEDIUM, 14));
        noAccountLbl.setTextFill(Color.web("#2B3D34"));

        Hyperlink registerLink = new Hyperlink("Create Account");
        registerLink.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
        registerLink.setTextFill(Color.web("#007D42"));
        registerLink.setBorder(Border.EMPTY);
        registerLink.setPadding(Insets.EMPTY);

        HBox registerRow = new HBox(4, noAccountLbl, registerLink);
        registerRow.setAlignment(Pos.CENTER);

        // Back to Home outlined pill button
        Button backBtn = createBackButton();

        card.getChildren().addAll(
                subtitleRow,
                emailContainer,
                passwordContainer,
                optionsRow,
                statusLabel,
                loginBtn,
                pawDivider,
                registerRow,
                backBtn
        );

        // Top green dome + pill header overlapping top edge of white card
        Node headerBadge = createCardHeaderBadge();
        StackPane.setAlignment(headerBadge, Pos.TOP_CENTER);

        // Subtle 3-dash decorative burst inside upper-right corner of the card
        Node cornerBurst = createAccentBurst();
        StackPane.setAlignment(cornerBurst, Pos.TOP_RIGHT);
        StackPane.setMargin(cornerBurst, new Insets(86, 26, 0, 0));

        cardWithHeader.getChildren().addAll(card, headerBadge, cornerBurst);

        // ---- Wire exact Firebase authentication & navigation handlers ----
        forgotLink.setOnAction(e -> handleForgotPassword(emailField.getText().trim(), statusLabel));

        loginBtn.setOnAction(e -> {
            String email = emailField.getText().trim();
            String password = passField.getText();

            String validationError = FirebaseAuthService.validateCredentials(email, password, false);
            if (validationError != null) {
                statusLabel.setTextFill(Color.web("#C62828"));
                statusLabel.setText(validationError);
                return;
            }

            statusLabel.setTextFill(Color.web(PRIMARY_GREEN));
            statusLabel.setText("Signing in...");
            loginBtn.setDisable(true);
            registerLink.setDisable(true);
            backBtn.setDisable(true);
            forgotLink.setDisable(true);

            RoleAuthGuard.authenticateAndAuthorize(
                    authService, userService, email, password, UserProfile.ROLE_USER)
                    .whenComplete((authorized, error) -> Platform.runLater(() -> {
                        loginBtn.setDisable(false);
                        registerLink.setDisable(false);
                        backBtn.setDisable(false);
                        forgotLink.setDisable(false);

                        if (error != null) {
                            SessionManager.getInstance().clearSession();
                            String friendlyError = FirebaseAuthService.extractUserMessage(error);
                            statusLabel.setTextFill(Color.web("#C62828"));
                            statusLabel.setText(friendlyError);
                            return;
                        }

                        // Save email only (never password) if Remember Me is selected
                        if (rememberCheck.isSelected()) {
                            prefs.putBoolean(PREF_REMEMBER_ENABLED, true);
                            prefs.put(PREF_REMEMBERED_EMAIL, email);
                        } else {
                            prefs.putBoolean(PREF_REMEMBER_ENABLED, false);
                            prefs.remove(PREF_REMEMBERED_EMAIL);
                        }

                        statusLabel.setText("");
                        passField.clear();

                        UserProfile profile = authorized.userProfile();
                        SessionManager session = SessionManager.getInstance();
                        session.setSession(authorized.authResponse(), profile);

                        String displayUser = profile.getDisplayName();
                        Home.currentUser = displayUser != null ? displayUser : email;
                        Home.homeScene = null;
                        Home.primaryStage = LoginPage.primStage;

                        Home homeobj = new Home(null);
                        homeobj.showDashboard();
                    }));
        });

        registerLink.setOnAction(e -> {
            RegisterPage registerPage = new RegisterPage();
            Runnable returnToLogin = () -> {
                statusLabel.setText("");
                NavigationManager.goBack();
            };
            NavigationManager.navigateTo(
                    registerPage.getRegisterScene(RegisterPage.ROLE_OPTION_USER, returnToLogin));
        });

        backBtn.setOnAction(e -> {
            if (goToUser != null) {
                goToUser.run();
            }
        });

        rightPane.getChildren().add(cardWithHeader);
        return rightPane;
    }

    private Node createCardHeaderBadge() {
        StackPane container = new StackPane();
        container.setAlignment(Pos.TOP_CENTER);
        container.setMouseTransparent(true);
        container.setMaxSize(340, 118);

        // Top green dome arc holding the white paw icon
        Circle dome = new Circle(54);
        dome.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#20C85A")),
                new Stop(1.0, Color.web("#008F50"))));
        StackPane.setMargin(dome, new Insets(0, 0, 0, 0));

        SVGPath topPaw = createSvgIcon(SVG_PAW, 30, Color.WHITE);
        StackPane.setMargin(topPaw, new Insets(10, 0, 0, 0));

        // Pill capsule banner displaying "User Login"
        Label title = new Label("User Login");
        title.setFont(Font.font("Segoe UI", FontWeight.BOLD, 34));
        title.setTextFill(Color.WHITE);

        StackPane pill = new StackPane(title);
        pill.setPrefSize(320, 68);
        pill.setMaxSize(320, 68);
        pill.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#008843")),
                        new Stop(0.5, Color.web("#19B84F")),
                        new Stop(1.0, Color.web("#007D3D"))),
                new CornerRadii(34), Insets.EMPTY)));
        pill.setEffect(new DropShadow(16, 0, 6, Color.web("#064E3B", 0.30)));
        StackPane.setMargin(pill, new Insets(44, 0, 0, 0));

        container.getChildren().addAll(dome, pill, topPaw);
        return container;
    }

    private Node createAccentBurst() {
        Pane burst = new Pane();
        burst.setPrefSize(38, 34);
        burst.setMaxSize(38, 34);
        burst.setMouseTransparent(true);

        burst.getChildren().addAll(
                makeBurstDash(8, 2, 16, -68),
                makeBurstDash(16, 10, 18, -32),
                makeBurstDash(20, 22, 16, -8)
        );
        return burst;
    }

    private Region makeBurstDash(double x, double y, double w, double angle) {
        Region r = new Region();
        r.setPrefSize(w, 4.2);
        r.setLayoutX(x);
        r.setLayoutY(y);
        r.setRotate(angle);
        r.setBackground(new Background(new BackgroundFill(
                Color.web(DARK_GREEN), new CornerRadii(3), Insets.EMPTY)));
        return r;
    }

    private HBox createIconInputRow(String svgIcon, Node inputNode, Node trailingNode) {
        SVGPath icon = createSvgIcon(svgIcon, 24, Color.web(DARK_GREEN));
        StackPane iconWrap = new StackPane(icon);
        iconWrap.setPrefSize(34, 34);
        iconWrap.setMinSize(34, 34);

        if (inputNode instanceof TextField tf) {
            styleInnerInput(tf);
            HBox.setHgrow(tf, Priority.ALWAYS);
        } else if (inputNode instanceof StackPane sp) {
            for (Node child : sp.getChildren()) {
                if (child instanceof TextField tf) {
                    styleInnerInput(tf);
                }
            }
        }

        HBox row = new HBox(12, iconWrap, inputNode);
        if (trailingNode != null) {
            row.getChildren().add(trailingNode);
        }
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPrefHeight(56);
        row.setMinHeight(54);
        row.setPadding(new Insets(0, 16, 0, 16));

        Background normalBg = new Background(new BackgroundFill(
                Color.web("#F8FAF8"), new CornerRadii(28), Insets.EMPTY));
        Border normalBorder = new Border(new BorderStroke(
                Color.web("#DCE7DD"), BorderStrokeStyle.SOLID, new CornerRadii(28), new BorderWidths(1.3)));
        Border focusedBorder = new Border(new BorderStroke(
                Color.web(PRIMARY_GREEN), BorderStrokeStyle.SOLID, new CornerRadii(28), new BorderWidths(1.8)));

        row.setBackground(normalBg);
        row.setBorder(normalBorder);
        row.setEffect(new DropShadow(8, 0, 2, Color.web("#064E3B", 0.05)));

        // Highlight outer container border on focus
        if (inputNode instanceof TextField tf) {
            tf.focusedProperty().addListener((obs, o, f) -> row.setBorder(f ? focusedBorder : normalBorder));
        } else if (inputNode instanceof StackPane sp) {
            for (Node child : sp.getChildren()) {
                if (child instanceof TextField tf) {
                    tf.focusedProperty().addListener((obs, o, f) -> row.setBorder(f ? focusedBorder : normalBorder));
                }
            }
        }
        return row;
    }

    private void styleInnerInput(TextField field) {
        field.setFont(Font.font("Segoe UI", FontWeight.MEDIUM, 16));
        field.setBackground(Background.EMPTY);
        field.setBorder(Border.EMPTY);
        field.setStyle("-fx-text-fill: #1A2E25; -fx-prompt-text-fill: #64766E;");
        field.setMaxWidth(Double.MAX_VALUE);
        field.setPrefHeight(48);
    }

    private Button createLoginButton() {
        SVGPath icon = createSvgIcon(SVG_LOGIN_ARROW, 23, Color.WHITE);
        Button btn = new Button("Login", icon);
        btn.setGraphicTextGap(10);
        btn.setFont(Font.font("Segoe UI", FontWeight.BOLD, 22));
        btn.setTextFill(Color.WHITE);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setPrefHeight(58);
        btn.setMinHeight(54);
        btn.setCursor(Cursor.HAND);

        Background normalBg = new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#009446")),
                        new Stop(0.45, Color.web("#20C85A")),
                        new Stop(1.0, Color.web("#008641"))),
                new CornerRadii(29), Insets.EMPTY));
        Background hoverBg = new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#05A951")),
                        new Stop(0.50, Color.web("#2EE069")),
                        new Stop(1.0, Color.web("#009A4C"))),
                new CornerRadii(29), Insets.EMPTY));

        DropShadow normalShadow = new DropShadow(16, 0, 6, Color.web("#008F50", 0.36));
        DropShadow hoverShadow = new DropShadow(22, 0, 8, Color.web("#008F50", 0.50));

        btn.setBackground(normalBg);
        btn.setEffect(normalShadow);

        btn.setOnMouseEntered(e -> {
            btn.setBackground(hoverBg);
            btn.setEffect(hoverShadow);
            ScaleTransition s = new ScaleTransition(Duration.millis(140), btn);
            s.setToX(1.018);
            s.setToY(1.018);
            s.setInterpolator(Interpolator.EASE_OUT);
            s.play();
        });
        btn.setOnMouseExited(e -> {
            btn.setBackground(normalBg);
            btn.setEffect(normalShadow);
            ScaleTransition s = new ScaleTransition(Duration.millis(140), btn);
            s.setToX(1.0);
            s.setToY(1.0);
            s.setInterpolator(Interpolator.EASE_OUT);
            s.play();
        });
        return btn;
    }

    private Button createBackButton() {
        SVGPath homeIcon = createSvgIcon(SVG_HOME, 19, Color.web(DARK_GREEN));
        Button btn = new Button("Back to Home", homeIcon);
        btn.setGraphicTextGap(10);
        btn.setFont(Font.font("Segoe UI", FontWeight.BOLD, 16));
        btn.setTextFill(Color.web(DARK_GREEN));
        btn.setPrefSize(250, 46);
        btn.setMinHeight(44);
        btn.setCursor(Cursor.HAND);

        Background normalBg = new Background(new BackgroundFill(
                Color.WHITE, new CornerRadii(23), Insets.EMPTY));
        Background hoverBg = new Background(new BackgroundFill(
                Color.web(LIGHT_GREEN), new CornerRadii(23), Insets.EMPTY));
        Border border = new Border(new BorderStroke(
                Color.web(PRIMARY_GREEN), BorderStrokeStyle.SOLID, new CornerRadii(23), new BorderWidths(1.5)));

        btn.setBackground(normalBg);
        btn.setBorder(border);
        btn.setOnMouseEntered(e -> btn.setBackground(hoverBg));
        btn.setOnMouseExited(e -> btn.setBackground(normalBg));
        return btn;
    }

    private void handleForgotPassword(String prefillEmail, Label statusLabel) {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Reset Password");
        dialog.setHeaderText("Send Password Reset Link");

        ButtonType sendType = new ButtonType("Send Reset Email", ButtonType.OK.getButtonData());
        dialog.getDialogPane().getButtonTypes().addAll(sendType, ButtonType.CANCEL);

        TextField resetEmailField = new TextField(prefillEmail);
        resetEmailField.setPromptText("Enter your registered email");
        resetEmailField.setPrefWidth(320);

        VBox content = new VBox(10,
                new Label("Enter your JeevMitra account email to receive a Firebase password reset link:"),
                resetEmailField);
        content.setPadding(new Insets(10, 4, 6, 4));
        dialog.getDialogPane().setContent(content);

        dialog.setResultConverter(btn -> btn == sendType ? resetEmailField.getText().trim() : null);

        Stage owner = LoginPage.primStage;
        if (owner != null) {
            dialog.initOwner(owner);
        }

        dialog.showAndWait().ifPresent(resetEmail -> {
            if (!FirebaseAuthService.isValidEmail(resetEmail)) {
                statusLabel.setTextFill(Color.web("#C62828"));
                statusLabel.setText("Please enter a valid email address to reset your password.");
                return;
            }

            statusLabel.setTextFill(Color.web(PRIMARY_GREEN));
            statusLabel.setText("Sending password reset email...");

            authService.sendPasswordResetEmail(resetEmail)
                    .whenComplete((ignored, error) -> Platform.runLater(() -> {
                        if (error != null) {
                            statusLabel.setTextFill(Color.web("#C62828"));
                            statusLabel.setText(FirebaseAuthService.extractUserMessage(error));
                            return;
                        }
                        statusLabel.setTextFill(Color.web(PRIMARY_GREEN));
                        statusLabel.setText("Password reset email sent. Check your inbox.");

                        Alert ok = new Alert(Alert.AlertType.INFORMATION);
                        ok.setTitle("Reset Email Sent");
                        ok.setHeaderText("Check Your Inbox");
                        ok.setContentText("If an account exists for " + resetEmail
                                + ", a password reset link has been sent.");
                        ok.showAndWait();
                    }));
        });
    }

    // -------------------------------------------------------------------------
    // HELPERS
    // -------------------------------------------------------------------------

    private Region makeThinRule(String hexColor) {
        Region r = new Region();
        r.setPrefHeight(1.2);
        r.setMinHeight(1.2);
        r.setMaxHeight(1.2);
        HBox.setHgrow(r, Priority.ALWAYS);
        r.setBackground(new Background(new BackgroundFill(
                Color.web(hexColor), new CornerRadii(1), Insets.EMPTY)));
        return r;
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
            return image.isError() ? null : image;
        } catch (Exception e) {
            return null;
        }
    }
}
