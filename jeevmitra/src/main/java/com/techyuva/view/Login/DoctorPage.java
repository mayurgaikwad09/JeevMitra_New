package com.techyuva.view.Login;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.Services.RoleAuthGuard;
import com.techyuva.Services.SessionManager;
import com.techyuva.model.UserProfile;
import com.techyuva.view.Doctor.Dashboard;

import javafx.animation.Interpolator;
import javafx.animation.ScaleTransition;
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
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Polyline;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.util.prefs.Preferences;

public class DoctorPage {

    public Scene DocScene;

    private static final double DEFAULT_WIDTH = 1366;
    private static final double DEFAULT_HEIGHT = 768;

    private static final String PREF_REMEMBER_ENABLED = "jeevmitra.doctor.rememberEnabled";
    private static final String PREF_REMEMBERED_EMAIL = "jeevmitra.doctor.rememberedEmail";

    // Exact JeevMitra veterinary color palette
    private static final String DARK_GREEN = "#075C36";
    private static final String TEXT_DARK_GREEN = "#064E35";
    private static final String SECONDARY_GREEN = "#008A45";
    private static final String BRIGHT_GREEN = "#20D447";
    private static final String LIGHT_GREEN = "#E9F8E9";
    private static final String MUTED_TEXT = "#66756D";

    // Crisp vector icon paths
    private static final String SVG_PAW =
            "M12 10.8c-2.6 0-4.9 2.3-4.9 4.9 0 1.8 1.2 3.1 2.7 3.1.9 0 1.5-.4 2.2-.4s1.3.4 2.2.4"
                    + "c1.5 0 2.7-1.3 2.7-3.1 0-2.6-2.3-4.9-4.9-4.9z"
                    + "M6.1 11.4c1.2 0 2.2-1.2 2.2-2.7S7.3 6 6.1 6 3.9 7.2 3.9 8.7s1 2.7 2.2 2.7z"
                    + "M9.6 7.9c1.2 0 2.1-1.3 2.1-2.9S10.8 2.1 9.6 2.1 7.5 3.4 7.5 5s.9 2.9 2.1 2.9z"
                    + "M14.4 7.9c1.2 0 2.1-1.3 2.1-2.9S15.6 2.1 14.4 2.1s-2.1 1.3-2.1 2.9.9 2.9 2.1 2.9z"
                    + "M17.9 11.4c1.2 0 2.2-1.2 2.2-2.7S19.1 6 17.9 6s-2.2 1.2-2.2 2.7 1 2.7 2.2 2.7z";

    private static final String SVG_STETHOSCOPE =
            "M5 3a1.2 1.2 0 0 0-1.2 1.2v4.3a5.2 5.2 0 0 0 4.2 5.1V15.5a5.5 5.5 0 0 0 11 0v-2.1"
                    + "a3.2 3.2 0 1 0-2.2 0v2.1a3.3 3.3 0 0 1-6.6 0v-1.9a5.2 5.2 0 0 0 4.2-5.1V4.2"
                    + "A1.2 1.2 0 1 0 12 4.2v4.3a3 3 0 0 1-6 0V4.2A1.2 1.2 0 0 0 5 3z"
                    + "M17.9 8.8a1.5 1.5 0 1 1 0 3 1.5 1.5 0 0 1 0-3z"
                    + "M3.2 2.4h2.8v2H3.2zM11.6 2.4h2.8v2h-2.8z";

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

    private static final String SVG_PLUS =
            "M9.4 3h5.2v6.4H21v5.2h-6.4V21H9.4v-6.4H3V9.4h6.4z";

    private final FirebaseAuthService authService = new FirebaseAuthService();
    private final FirestoreUserService userService = new FirestoreUserService();
    private final Preferences prefs = Preferences.userNodeForPackage(DoctorPage.class);

    public Scene getfromScene(Runnable backTO) {
        System.out.println("[DoctorLogin] Opening Doctor Login page (staying open until credentials submitted).");
        StackPane root = new StackPane();
        root.setMinSize(0, 0);
        root.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        root.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.WHITE),
                        new Stop(0.55, Color.web("#F4FBF4")),
                        new Stop(1.0, Color.web(LIGHT_GREEN))),
                CornerRadii.EMPTY, Insets.EMPTY)));

        Rectangle rootClip = new Rectangle();
        rootClip.widthProperty().bind(root.widthProperty());
        rootClip.heightProperty().bind(root.heightProperty());
        root.setClip(rootClip);

        // Layer 1: Background ambient glow, paw prints, leaf clusters & curved green waves
        Node decorativeBg = createDecorativeBackground(root);

        // Layer 2: Responsive split-screen layout (50% branding & vet illustration / 50% card)
        HBox splitLayout = new HBox();
        splitLayout.setAlignment(Pos.CENTER);
        splitLayout.setMinSize(0, 0);

        StackPane leftSection = createLeftSection(root);
        StackPane rightSection = createRightLoginCardSection(backTO);

        leftSection.prefWidthProperty().bind(root.widthProperty().multiply(0.50));
        leftSection.maxWidthProperty().bind(root.widthProperty().multiply(0.50));
        leftSection.minWidthProperty().set(0);
        rightSection.prefWidthProperty().bind(root.widthProperty().multiply(0.50));
        rightSection.maxWidthProperty().bind(root.widthProperty().multiply(0.50));
        rightSection.minWidthProperty().set(0);

        HBox.setHgrow(leftSection, Priority.NEVER);
        HBox.setHgrow(rightSection, Priority.ALWAYS);

        splitLayout.getChildren().addAll(leftSection, rightSection);
        root.getChildren().addAll(decorativeBg, splitLayout);

        // Ensure card & illustration never clip on smaller laptop screens (e.g., 1280x720)
        Runnable fitScale = () -> {
            double h = root.getHeight();
            double w = root.getWidth();
            if (w <= 0 || h <= 0) {
                return;
            }
            double s = Math.min(1.0, Math.min(w / 1280.0, h / 740.0));
            rightSection.setScaleX(s);
            rightSection.setScaleY(s);
            leftSection.setScaleX(Math.min(1.0, Math.min(w / 1280.0, h / 730.0)));
            leftSection.setScaleY(Math.min(1.0, Math.min(w / 1280.0, h / 730.0)));
        };
        root.widthProperty().addListener((obs, o, n) -> fitScale.run());
        root.heightProperty().addListener((obs, o, n) -> fitScale.run());
        Platform.runLater(fitScale);

        DocScene = new Scene(root, DEFAULT_WIDTH, DEFAULT_HEIGHT);
        return DocScene;
    }

    // -------------------------------------------------------------------------
    // DECORATIVE BACKGROUND (PAWS, LEAVES, AMBIENT GLOW, LAYERED WAVES)
    // -------------------------------------------------------------------------

    private Pane createDecorativeBackground(StackPane root) {
        Pane layer = new Pane();
        layer.setMouseTransparent(true);
        layer.setManaged(false);

        // Soft mint ambient light behind upper-right card corner
        Region topGlow = new Region();
        topGlow.setPrefSize(620, 480);
        topGlow.setBackground(new Background(new BackgroundFill(
                new RadialGradient(0, 0, 0.55, 0.4, 0.5, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#CCF1CC", 0.72)),
                        new Stop(0.55, Color.web("#E9F8E9", 0.30)),
                        new Stop(1.0, Color.TRANSPARENT)),
                CornerRadii.EMPTY, Insets.EMPTY)));

        Region leftGlow = new Region();
        leftGlow.setPrefSize(520, 460);
        leftGlow.setBackground(new Background(new BackgroundFill(
                new RadialGradient(0, 0, 0.25, 0.75, 0.52, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#D4F4D4", 0.55)),
                        new Stop(1.0, Color.TRANSPARENT)),
                CornerRadii.EMPTY, Insets.EMPTY)));

        // Subtle scattered paw prints matching reference positions
        SVGPath paw1 = createBgPaw(54, -22, 0.32);
        SVGPath paw2 = createBgPaw(50, -16, 0.30);
        SVGPath paw3 = createBgPaw(54, -18, 0.28);
        SVGPath paw4 = createBgPaw(56, 20, 0.28);
        SVGPath paw5 = createBgPaw(54, 16, 0.26);
        SVGPath paw6 = createBgPaw(52, 22, 0.26);

        // Leaf branches: upper-right and lower-left
        Pane topRightLeaves = createTopRightLeaves();
        Pane bottomLeftSprig = createBottomLeftLeaves();

        // Bottom layered curved green waves spanning full width
        Path rightSoftWave = new Path();
        rightSoftWave.setStroke(Color.TRANSPARENT);
        rightSoftWave.setFill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#D2F3C4", 0.75)),
                new Stop(1.0, Color.web("#92E05D", 0.65))));

        Path backWave = new Path();
        backWave.setStroke(Color.TRANSPARENT);
        backWave.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#95E34B")),
                new Stop(0.45, Color.web("#58CA3E")),
                new Stop(1.0, Color.web("#8EE04F"))));

        Path midWave = new Path();
        midWave.setStroke(Color.TRANSPARENT);
        midWave.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#25C34B")),
                new Stop(0.5, Color.web("#0FA446")),
                new Stop(1.0, Color.web("#25BC45"))));

        Path frontWave = new Path();
        frontWave.setStroke(Color.TRANSPARENT);
        frontWave.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#054A28")),
                new Stop(0.45, Color.web("#007D3E")),
                new Stop(1.0, Color.web("#045A2D"))));

        Runnable layout = () -> {
            double w = root.getWidth();
            double h = root.getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }

            topGlow.setLayoutX(w * 0.50);
            topGlow.setLayoutY(-h * 0.08);
            leftGlow.setLayoutX(-w * 0.05);
            leftGlow.setLayoutY(h * 0.35);

            paw1.setLayoutX(w * 0.032);
            paw1.setLayoutY(h * 0.045);
            paw2.setLayoutX(w * 0.015);
            paw2.setLayoutY(h * 0.28);
            paw3.setLayoutX(w * 0.435);
            paw3.setLayoutY(h * 0.055);
            paw4.setLayoutX(w * 0.425);
            paw4.setLayoutY(h * 0.455);
            paw5.setLayoutX(w * 0.440);
            paw5.setLayoutY(h * 0.855);
            paw6.setLayoutX(w * 0.942);
            paw6.setLayoutY(h * 0.35);

            topRightLeaves.setLayoutX(w - 285);
            topRightLeaves.setLayoutY(-18);

            bottomLeftSprig.setLayoutX(-12);
            bottomLeftSprig.setLayoutY(h - 245);

            // Soft wave accent sweeping up the far-right edge
            rightSoftWave.getElements().setAll(
                    new MoveTo(w * 0.78, h),
                    new CubicCurveTo(
                            w * 0.88, h - h * 0.14,
                            w * 0.94, h - h * 0.34,
                            w, h - h * 0.44),
                    new LineTo(w, h),
                    new ClosePath());

            backWave.getElements().setAll(
                    new MoveTo(0, h - h * 0.145),
                    new CubicCurveTo(
                            w * 0.14, h - h * 0.185,
                            w * 0.32, h - h * 0.085,
                            w * 0.56, h - h * 0.055),
                    new CubicCurveTo(
                            w * 0.76, h - h * 0.03,
                            w * 0.90, h - h * 0.11,
                            w, h - h * 0.22),
                    new LineTo(w, h),
                    new LineTo(0, h),
                    new ClosePath());

            midWave.getElements().setAll(
                    new MoveTo(0, h - h * 0.115),
                    new CubicCurveTo(
                            w * 0.16, h - h * 0.145,
                            w * 0.34, h - h * 0.06,
                            w * 0.58, h - h * 0.035),
                    new CubicCurveTo(
                            w * 0.78, h - h * 0.015,
                            w * 0.90, h - h * 0.09,
                            w, h - h * 0.17),
                    new LineTo(w, h),
                    new LineTo(0, h),
                    new ClosePath());

            frontWave.getElements().setAll(
                    new MoveTo(0, h - h * 0.09),
                    new CubicCurveTo(
                            w * 0.17, h - h * 0.11,
                            w * 0.36, h - h * 0.035,
                            w * 0.60, h - h * 0.025),
                    new CubicCurveTo(
                            w * 0.80, h - h * 0.012,
                            w * 0.91, h - h * 0.075,
                            w, h - h * 0.11),
                    new LineTo(w, h),
                    new LineTo(0, h),
                    new ClosePath());
        };

        root.widthProperty().addListener((obs, o, n) -> layout.run());
        root.heightProperty().addListener((obs, o, n) -> layout.run());
        Platform.runLater(layout);

        layer.getChildren().addAll(
                topGlow, leftGlow,
                paw1, paw2, paw3, paw4, paw5, paw6,
                rightSoftWave, backWave, midWave, frontWave,
                topRightLeaves, bottomLeftSprig
        );
        return layer;
    }

    private SVGPath createBgPaw(double size, double rotateDeg, double opacity) {
        SVGPath paw = createSvgIcon(SVG_PAW, size, Color.web("#9AD09C", opacity));
        paw.setRotate(rotateDeg);
        return paw;
    }

    private Pane createTopRightLeaves() {
        Pane cluster = new Pane();
        cluster.setPrefSize(310, 250);
        cluster.getChildren().addAll(
                makeLeaf(122, -32, 108, 48, 136, "#6AD428", "#2B8A14"),
                makeLeaf(178, 8, 122, 52, 152, "#9CE83C", "#399F1A"),
                makeLeaf(224, 58, 106, 46, 118, "#7BD92D", "#227811"),
                makeLeaf(162, 72, 98, 42, 132, "#A8EC45", "#43AA1D"),
                makeLeaf(96, 10, 88, 38, 165, "#83DC31", "#2B8C15")
        );
        return cluster;
    }

    private Pane createBottomLeftLeaves() {
        Pane sprig = new Pane();
        sprig.setPrefSize(150, 210);

        Path stem = new Path(
                new MoveTo(24, 175),
                new CubicCurveTo(38, 125, 42, 75, 46, 28)
        );
        stem.setStroke(Color.web("#2B8A14"));
        stem.setStrokeWidth(3.2);
        stem.setStrokeLineCap(StrokeLineCap.ROUND);
        stem.setFill(Color.TRANSPARENT);

        sprig.getChildren().addAll(
                stem,
                makeLeaf(42, 34, 48, 19, -78, "#70D82A", "#2C8E14"),
                makeLeaf(38, 66, 48, 19, -135, "#9BE63C", "#3AA11A"),
                makeLeaf(42, 78, 52, 20, -32, "#7AD92F", "#2B8A14"),
                makeLeaf(34, 108, 54, 21, -142, "#5EC825", "#1F7410"),
                makeLeaf(36, 116, 56, 22, -26, "#93E338", "#359A18")
        );
        return sprig;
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
        leaf.setEffect(new DropShadow(8, 0, 2, Color.web("#144D18", 0.20)));
        return leaf;
    }

    // -------------------------------------------------------------------------
    // LEFT SECTION: BRANDING, HEADING, TAGLINE & VET ILLUSTRATION
    // -------------------------------------------------------------------------

    private StackPane createLeftSection(StackPane root) {
        StackPane leftPane = new StackPane();
        leftPane.setAlignment(Pos.TOP_CENTER);

        VBox layout = new VBox();
        layout.setAlignment(Pos.TOP_CENTER);
        layout.setPadding(new Insets(58, 12, 46, 52));

        HBox brandRow = createBrandHeader();

        Text mainHeading = new Text("Doctor Login");
        mainHeading.setFont(Font.font("Segoe UI", FontWeight.BOLD, 48));
        mainHeading.setFill(Color.web(TEXT_DARK_GREEN));
        VBox.setMargin(mainHeading, new Insets(18, 0, 4, 0));

        VBox taglineBox = createTaglineBlock();

        Region flexSpacer = new Region();
        VBox.setVgrow(flexSpacer, Priority.ALWAYS);

        Node illustration = createVetIllustrationRow(root);
        VBox.setMargin(illustration, new Insets(8, 0, 0, 18));

        layout.getChildren().addAll(brandRow, mainHeading, taglineBox, flexSpacer, illustration);
        leftPane.getChildren().add(layout);
        return leftPane;
    }

    private HBox createBrandHeader() {
        Node heartLogo = createJeevMitraHeartLogo(104);

        Region divider = new Region();
        divider.setMinWidth(2.0);
        divider.setPrefWidth(2.0);
        divider.setMaxWidth(2.0);
        divider.setPrefHeight(86);
        divider.setMaxHeight(86);
        divider.setBackground(new Background(new BackgroundFill(
                Color.web(TEXT_DARK_GREEN, 0.78), CornerRadii.EMPTY, Insets.EMPTY)));

        Text jeevText = new Text("Jeev");
        jeevText.setFont(Font.font("Segoe UI", FontWeight.BOLD, 56));
        jeevText.setFill(Color.web(TEXT_DARK_GREEN));

        Text mitraText = new Text("Mitra");
        mitraText.setFont(Font.font("Segoe UI", FontWeight.BOLD, 56));
        mitraText.setFill(Color.web(BRIGHT_GREEN));

        HBox titleRow = new HBox(0, jeevText, mitraText);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        Text tagline = new Text("Animal Rescue & Care");
        tagline.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 22));
        tagline.setFill(Color.web("#1D3328"));

        VBox textGroup = new VBox(-6, titleRow, tagline);
        textGroup.setAlignment(Pos.CENTER_LEFT);

        HBox row = new HBox(18, heartLogo, divider, textGroup);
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
        outerHeart.setFill(Color.web(TEXT_DARK_GREEN));
        outerHeart.setScaleX(s);
        outerHeart.setScaleY(s);

        SVGPath innerHeart = new SVGPath();
        innerHeart.setContent(
                "M50 86 C45 80 14 56 14 32 C14 18 24 9.5 36 9.5 C43 9.5 47 13.5 50 19 "
                        + "C53 13.5 57 9.5 64 9.5 C76 9.5 86 18 86 32 C86 56 55 80 50 86 Z");
        innerHeart.setFill(new LinearGradient(0.1, 0, 0.9, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#54F038")),
                new Stop(0.45, Color.web("#16B83C")),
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

    private VBox createTaglineBlock() {
        String scriptFont = pickFont("Segoe Script", "Segoe Print", "Bradley Hand ITC", "Arial");

        Text line1 = new Text("Your care makes");
        line1.setFont(Font.font(scriptFont, FontWeight.BOLD, 30));
        line1.setFill(Color.web(TEXT_DARK_GREEN));

        Text line2 = new Text("a difference");
        line2.setFont(Font.font(scriptFont, FontWeight.BOLD, 30));
        line2.setFill(Color.web(TEXT_DARK_GREEN));

        SVGPath underline = new SVGPath();
        underline.setContent("M0 16 Q105 4 218 0");
        underline.setStroke(Color.web("#3CE047"));
        underline.setStrokeWidth(4.0);
        underline.setStrokeLineCap(StrokeLineCap.ROUND);
        underline.setFill(Color.TRANSPARENT);
        VBox.setMargin(underline, new Insets(2, 0, 0, 12));

        VBox box = new VBox(-8, line1, line2, underline);
        box.setAlignment(Pos.CENTER);
        box.setRotate(-3.5);
        return box;
    }

    private Node createVetIllustrationRow(StackPane root) {
        HBox row = new HBox(4);
        row.setAlignment(Pos.BOTTOM_CENTER);

        Image vetImg = loadImage("/assets/Image/vet-dog-silhouette.png");
        if (vetImg != null) {
            ImageView iv = new ImageView(vetImg);
            iv.setPreserveRatio(true);
            iv.setSmooth(true);
            iv.setFitHeight(278);
            root.heightProperty().addListener((obs, o, n) -> {
                double targetH = Math.max(255, Math.min(390, n.doubleValue() * 0.37));
                iv.setFitHeight(targetH);
            });
            row.getChildren().add(iv);
        }

        // Medical heart with plus symbol sitting above an ECG heartbeat pulse line
        StackPane heartWithPlus = createMedicalHeartPlus();

        Polyline ecg = new Polyline(
                0, 38,
                32, 38,
                40, 26,
                48, 38,
                64, 38,
                72, 48,
                83, 2,
                96, 68,
                108, 22,
                118, 38,
                138, 38,
                148, 26,
                156, 38,
                194, 38
        );
        ecg.setStroke(Color.web("#1AA84A"));
        ecg.setStrokeWidth(3.0);
        ecg.setStrokeLineCap(StrokeLineCap.ROUND);
        ecg.setStrokeLineJoin(StrokeLineJoin.ROUND);
        ecg.setFill(Color.TRANSPARENT);

        VBox pulseGroup = new VBox(10, heartWithPlus, ecg);
        pulseGroup.setAlignment(Pos.CENTER);
        HBox.setMargin(pulseGroup, new Insets(0, 0, 62, -24));

        row.getChildren().add(pulseGroup);
        return row;
    }

    private StackPane createMedicalHeartPlus() {
        StackPane badge = new StackPane();
        badge.setPrefSize(88, 80);

        SVGPath heart = new SVGPath();
        heart.setContent(
                "M44 74 C38 68 8 44 8 24 C8 11 18 4 29 4 C36 4 41 8 44 13 "
                        + "C47 8 52 4 59 4 C70 4 80 11 80 24 C80 44 50 68 44 74 Z");
        heart.setFill(Color.web("#E9F8E9", 0.65));
        heart.setStroke(Color.web("#1AA84A"));
        heart.setStrokeWidth(4.5);
        heart.setStrokeLineJoin(StrokeLineJoin.ROUND);

        SVGPath plus = createSvgIcon(SVG_PLUS, 32, Color.web(DARK_GREEN));
        StackPane.setMargin(plus, new Insets(-4, 0, 0, 0));

        badge.getChildren().addAll(heart, plus);
        return badge;
    }

    // -------------------------------------------------------------------------
    // RIGHT SECTION: WHITE ROUNDED LOGIN CARD
    // -------------------------------------------------------------------------

    private StackPane createRightLoginCardSection(Runnable backTO) {
        StackPane rightPane = new StackPane();
        rightPane.setAlignment(Pos.CENTER);
        rightPane.setPadding(new Insets(44, 52, 56, 12));

        StackPane cardWithBadge = new StackPane();
        cardWithBadge.setAlignment(Pos.TOP_CENTER);
        cardWithBadge.setMaxWidth(545);
        cardWithBadge.setPrefWidth(525);
        cardWithBadge.setMaxHeight(Region.USE_PREF_SIZE);

        // White rounded card surface
        VBox card = new VBox(12);
        card.setAlignment(Pos.TOP_CENTER);
        card.setPadding(new Insets(66, 44, 24, 44));
        card.setMaxWidth(545);
        card.setPrefWidth(525);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.WHITE),
                        new Stop(0.85, Color.web("#FCFDFC")),
                        new Stop(1.0, Color.web("#F3FAF3"))),
                new CornerRadii(36), Insets.EMPTY)));
        card.setBorder(new Border(new BorderStroke(
                Color.web("#D4EDD8"),
                BorderStrokeStyle.SOLID,
                new CornerRadii(36),
                new BorderWidths(1.4))));
        card.setEffect(new DropShadow(36, 0, 14, Color.web("#064E35", 0.14)));
        StackPane.setMargin(card, new Insets(44, 0, 0, 0));

        // Decorative thin green horizontal lines flanking the overlapping stethoscope badge
        HBox topRuleRow = new HBox(132, makeThinRule("#9DD0A6"), makeThinRule("#9DD0A6"));
        topRuleRow.setAlignment(Pos.CENTER);
        topRuleRow.setMaxHeight(Region.USE_PREF_SIZE);
        topRuleRow.setPrefHeight(2);
        topRuleRow.setMouseTransparent(true);
        StackPane.setAlignment(topRuleRow, Pos.TOP_CENTER);
        StackPane.setMargin(topRuleRow, new Insets(72, 48, 0, 48));

        // Card Heading & Subtitle
        Text heading = new Text("Doctor Login");
        heading.setFont(Font.font("Segoe UI", FontWeight.BOLD, 37));
        heading.setFill(Color.web(TEXT_DARK_GREEN));

        Text subtitle = new Text("Sign in to continue your journey");
        subtitle.setFont(Font.font("Segoe UI", FontWeight.MEDIUM, 17));
        subtitle.setFill(Color.web("#253A2F"));
        VBox.setMargin(subtitle, new Insets(-8, 0, 6, 0));

        // Email field
        TextField emailField = new TextField();
        emailField.setPromptText("Email Address");
        emailField.setFocusTraversable(false);
        HBox emailRow = createIconInputRow(SVG_ENVELOPE, emailField, null);

        // Password field with secure visibility toggle
        PasswordField passField = new PasswordField();
        passField.setPromptText("Password");
        passField.setFocusTraversable(false);

        TextField visiblePassField = new TextField();
        visiblePassField.setPromptText("Password");
        visiblePassField.setFocusTraversable(false);
        visiblePassField.setVisible(false);
        visiblePassField.setManaged(false);
        visiblePassField.textProperty().bindBidirectional(passField.textProperty());

        SVGPath eyeIcon = createSvgIcon(SVG_EYE_OFF, 22, Color.web("#2A4136"));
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

        StackPane passStack = new StackPane(passField, visiblePassField);
        passStack.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(passStack, Priority.ALWAYS);
        HBox passRow = createIconInputRow(SVG_LOCK, passStack, togglePassBtn);

        // Remember Me (email only — never password) & Forgot Password?
        CheckBox rememberCheck = new CheckBox("Remember Me");
        rememberCheck.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 14));
        rememberCheck.setTextFill(Color.web("#1D3328"));
        rememberCheck.setCursor(Cursor.HAND);
        rememberCheck.setStyle("-fx-focus-color: #008A45; -fx-faint-focus-color: transparent;");

        try {
            if (prefs.getBoolean(PREF_REMEMBER_ENABLED, false)) {
                rememberCheck.setSelected(true);
                emailField.setText(prefs.get(PREF_REMEMBERED_EMAIL, ""));
            }
        } catch (Exception prefEx) {
            System.err.println("[DoctorLogin] Could not load Remember Me preference: " + prefEx.getMessage());
        }

        Hyperlink forgotLink = new Hyperlink("Forgot Password?");
        forgotLink.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
        forgotLink.setTextFill(Color.web(SECONDARY_GREEN));
        forgotLink.setBorder(Border.EMPTY);
        forgotLink.setPadding(Insets.EMPTY);

        Region optSpacer = new Region();
        HBox.setHgrow(optSpacer, Priority.ALWAYS);
        HBox optionsRow = new HBox(rememberCheck, optSpacer, forgotLink);
        optionsRow.setAlignment(Pos.CENTER);
        VBox.setMargin(optionsRow, new Insets(2, 6, 0, 6));

        // Inline status / error message
        Label statusLabel = new Label();
        statusLabel.setWrapText(true);
        statusLabel.setMaxWidth(Double.MAX_VALUE);
        statusLabel.setAlignment(Pos.CENTER);
        statusLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13));
        statusLabel.setTextFill(Color.web("#C62828"));
        statusLabel.setMinHeight(18);
        VBox.setMargin(statusLabel, new Insets(-6, 0, -4, 0));

        // Login pill gradient button
        Button loginBtn = createLoginButton();

        // Divider with small green paw icon
        HBox pawDivider = new HBox(12,
                makeThinRule("#C5DEC9"),
                createSvgIcon(SVG_PAW, 19, Color.web(DARK_GREEN)),
                makeThinRule("#C5DEC9"));
        pawDivider.setAlignment(Pos.CENTER);
        VBox.setMargin(pawDivider, new Insets(4, 0, 0, 0));

        // Common registration link (preselects Doctor)
        Label noAccountLbl = new Label("Don't have an account?");
        noAccountLbl.setFont(Font.font("Segoe UI", FontWeight.MEDIUM, 14));
        noAccountLbl.setTextFill(Color.web("#2B3D34"));

        Hyperlink registerLink = new Hyperlink("Register as Doctor");
        registerLink.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
        registerLink.setTextFill(Color.web(SECONDARY_GREEN));
        registerLink.setBorder(Border.EMPTY);
        registerLink.setPadding(Insets.EMPTY);

        HBox registerRow = new HBox(4, noAccountLbl, registerLink);
        registerRow.setAlignment(Pos.CENTER);

        // Back to Home outlined rounded button
        Button backBtn = createBackButton();

        card.getChildren().addAll(
                heading,
                subtitle,
                emailRow,
                passRow,
                optionsRow,
                statusLabel,
                loginBtn,
                pawDivider,
                registerRow,
                backBtn
        );

        // Top overlapping circular green stethoscope badge
        Node stethoscopeBadge = createStethoscopeBadge();
        StackPane.setAlignment(stethoscopeBadge, Pos.TOP_CENTER);

        cardWithBadge.getChildren().addAll(card, topRuleRow, stethoscopeBadge);

        // ---- Existing Firebase authentication & navigation wiring ----
        forgotLink.setOnAction(e -> handleForgotPassword(emailField.getText().trim(), statusLabel));

        registerLink.setOnAction(e -> {
            RegisterPage registerPage = new RegisterPage();
            Runnable returnToLogin = () -> {
                statusLabel.setText("");
                NavigationManager.goBack();
            };
            NavigationManager.navigateTo(
                    registerPage.getRegisterScene(RegisterPage.ROLE_OPTION_DOCTOR, returnToLogin));
        });

        // Allow pressing Enter inside the password field to submit login cleanly
        passField.setOnAction(e -> loginBtn.fire());
        visiblePassField.setOnAction(e -> loginBtn.fire());

        loginBtn.setOnAction(e -> {
            String email = emailField.getText() == null ? "" : emailField.getText().trim();
            String password = passField.getText() == null ? "" : passField.getText();
            System.out.println("[DoctorLogin] Submitting login for email=" + email);

            String validationError = FirebaseAuthService.validateCredentials(email, password, false);
            if (validationError != null) {
                System.out.println("[DoctorLogin] Validation failed: " + validationError);
                statusLabel.setTextFill(Color.web("#C62828"));
                statusLabel.setText(validationError);
                return;
            }

            statusLabel.setTextFill(Color.web(SECONDARY_GREEN));
            statusLabel.setText("Signing in...");
            loginBtn.setDisable(true);
            registerLink.setDisable(true);
            backBtn.setDisable(true);
            forgotLink.setDisable(true);

            RoleAuthGuard.authenticateAndAuthorize(
                    authService, userService, email, password, UserProfile.ROLE_DOCTOR)
                    .whenComplete((authorized, error) -> Platform.runLater(() -> {
                        loginBtn.setDisable(false);
                        registerLink.setDisable(false);
                        backBtn.setDisable(false);
                        forgotLink.setDisable(false);

                        if (error != null) {
                            System.err.println("[DoctorLogin] Auth/authorization failed: "
                                    + FirebaseAuthService.extractUserMessage(error));
                            SessionManager.getInstance().clearSession();
                            statusLabel.setTextFill(Color.web("#C62828"));
                            statusLabel.setText(FirebaseAuthService.extractUserMessage(error));
                            return;
                        }

                        if (authorized == null || authorized.authResponse() == null || authorized.userProfile() == null) {
                            System.err.println("[DoctorLogin] Incomplete authorization response.");
                            SessionManager.getInstance().clearSession();
                            statusLabel.setTextFill(Color.web("#C62828"));
                            statusLabel.setText("Login response was incomplete. Please try again.");
                            return;
                        }

                        try {
                            if (rememberCheck.isSelected()) {
                                prefs.putBoolean(PREF_REMEMBER_ENABLED, true);
                                prefs.put(PREF_REMEMBERED_EMAIL, email);
                            } else {
                                prefs.putBoolean(PREF_REMEMBER_ENABLED, false);
                                prefs.remove(PREF_REMEMBERED_EMAIL);
                            }
                        } catch (Exception prefEx) {
                            System.err.println("[DoctorLogin] Could not persist Remember Me: " + prefEx.getMessage());
                        }

                        UserProfile profile = authorized.userProfile();
                        System.out.println("[DoctorLogin] Authenticated doctor UID=" + profile.getUid()
                                + " | role=" + profile.getRole()
                                + " | status=" + profile.getAccountStatus());

                        statusLabel.setText("");
                        passField.clear();

                        SessionManager session = SessionManager.getInstance();
                        session.setSession(authorized.authResponse(), profile);

                        String displayUser = profile.getDisplayName();
                        Dashboard.currentUser = displayUser != null ? displayUser : email;

                        Stage targetStage = LoginPage.primStage != null
                                ? LoginPage.primStage
                                : NavigationManager.getStage();
                        if (targetStage == null) {
                            System.err.println("[DoctorLogin] ERROR: No active JavaFX Stage found!");
                            statusLabel.setTextFill(Color.web("#C62828"));
                            statusLabel.setText("Unable to open Veterinarian Dashboard (window unavailable).");
                            return;
                        }

                        try {
                            System.out.println("[DoctorLogin] Navigating to Veterinarian Dashboard...");
                            Dashboard dashboard = new Dashboard(null);
                            dashboard.openDashboard(targetStage);
                        } catch (Throwable launchEx) {
                            launchEx.printStackTrace();
                            System.err.println("[DoctorLogin] Failed to open Dashboard: " + launchEx.getMessage());
                            statusLabel.setTextFill(Color.web("#C62828"));
                            statusLabel.setText("Could not open Veterinarian Dashboard: " + launchEx.getMessage());
                        }
                    }));
        });

        backBtn.setOnAction(e -> {
            if (backTO != null) {
                backTO.run();
            }
        });

        rightPane.getChildren().add(cardWithBadge);
        return rightPane;
    }

    private Node createStethoscopeBadge() {
        StackPane badge = new StackPane();
        badge.setPrefSize(96, 96);
        badge.setMaxSize(96, 96);
        badge.setMouseTransparent(true);

        Circle circle = new Circle(48);
        circle.setFill(new LinearGradient(0.15, 0, 0.85, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#1EC445")),
                new Stop(0.55, Color.web(SECONDARY_GREEN)),
                new Stop(1.0, Color.web(DARK_GREEN))));
        circle.setEffect(new DropShadow(16, 0, 5, Color.web(DARK_GREEN, 0.30)));

        SVGPath icon = createSvgIcon(SVG_STETHOSCOPE, 50, Color.WHITE);
        badge.getChildren().addAll(circle, icon);
        return badge;
    }

    private HBox createIconInputRow(String svgIcon, Node inputNode, Node trailingNode) {
        SVGPath icon = createSvgIcon(svgIcon, 23, Color.web(DARK_GREEN));
        StackPane iconWrap = new StackPane(icon);
        iconWrap.setPrefSize(32, 32);
        iconWrap.setMinSize(32, 32);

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
                Color.web(SECONDARY_GREEN), BorderStrokeStyle.SOLID, new CornerRadii(28), new BorderWidths(1.8)));

        row.setBackground(normalBg);
        row.setBorder(normalBorder);
        row.setEffect(new DropShadow(8, 0, 2, Color.web(TEXT_DARK_GREEN, 0.05)));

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
        field.setStyle("-fx-text-fill: #1A2E25; -fx-prompt-text-fill: #66756D;");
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
                        new Stop(0.0, Color.web("#0FA844")),
                        new Stop(0.45, Color.web(BRIGHT_GREEN)),
                        new Stop(1.0, Color.web(DARK_GREEN))),
                new CornerRadii(29), Insets.EMPTY));
        Background hoverBg = new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#18BD4F")),
                        new Stop(0.5, Color.web("#33E35C")),
                        new Stop(1.0, Color.web("#096D40"))),
                new CornerRadii(29), Insets.EMPTY));

        DropShadow normalShadow = new DropShadow(18, 0, 6, Color.web(SECONDARY_GREEN, 0.36));
        DropShadow hoverShadow = new DropShadow(24, 0, 8, Color.web(SECONDARY_GREEN, 0.50));

        btn.setBackground(normalBg);
        btn.setEffect(normalShadow);

        btn.setOnMouseEntered(e -> {
            btn.setBackground(hoverBg);
            btn.setEffect(hoverShadow);
            animateScale(btn, 1.018);
        });
        btn.setOnMouseExited(e -> {
            btn.setBackground(normalBg);
            btn.setEffect(normalShadow);
            animateScale(btn, 1.0);
        });
        btn.setOnMousePressed(e -> animateScale(btn, 0.985));
        btn.setOnMouseReleased(e -> animateScale(btn, btn.isHover() ? 1.018 : 1.0));
        return btn;
    }

    private Button createBackButton() {
        SVGPath homeIcon = createSvgIcon(SVG_HOME, 19, Color.web(TEXT_DARK_GREEN));
        Button btn = new Button("Back to Home", homeIcon);
        btn.setGraphicTextGap(10);
        btn.setFont(Font.font("Segoe UI", FontWeight.BOLD, 16));
        btn.setTextFill(Color.web(TEXT_DARK_GREEN));
        btn.setPrefSize(290, 48);
        btn.setMinHeight(46);
        btn.setCursor(Cursor.HAND);

        Background normalBg = new Background(new BackgroundFill(
                Color.WHITE, new CornerRadii(24), Insets.EMPTY));
        Background hoverBg = new Background(new BackgroundFill(
                Color.web(LIGHT_GREEN), new CornerRadii(24), Insets.EMPTY));
        Border border = new Border(new BorderStroke(
                Color.web(SECONDARY_GREEN), BorderStrokeStyle.SOLID, new CornerRadii(24), new BorderWidths(1.5)));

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
                new Label("Enter your JeevMitra doctor account email to receive a Firebase password reset link:"),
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

            statusLabel.setTextFill(Color.web(SECONDARY_GREEN));
            statusLabel.setText("Sending password reset email...");

            authService.sendPasswordResetEmail(resetEmail)
                    .whenComplete((ignored, error) -> Platform.runLater(() -> {
                        if (error != null) {
                            statusLabel.setTextFill(Color.web("#C62828"));
                            statusLabel.setText(FirebaseAuthService.extractUserMessage(error));
                            return;
                        }
                        statusLabel.setTextFill(Color.web(SECONDARY_GREEN));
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

    private void animateScale(Node node, double target) {
        ScaleTransition s = new ScaleTransition(Duration.millis(120), node);
        s.setToX(target);
        s.setToY(target);
        s.setInterpolator(Interpolator.EASE_OUT);
        s.play();
    }

    private Region makeThinRule(String hexColor) {
        Region r = new Region();
        r.setPrefHeight(1.3);
        r.setMinHeight(1.3);
        r.setMaxHeight(1.3);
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
