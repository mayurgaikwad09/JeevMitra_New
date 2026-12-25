package com.techyuva.view.Login;

import com.techyuva.Services.ApprovalService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.model.DoctorRequest;
import com.techyuva.model.RescueRequest;
import com.techyuva.model.UserProfile;

import javafx.animation.FadeTransition;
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
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.effect.DropShadow;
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
import javafx.util.Duration;

import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * Unified registration page shared by User, Doctor, and Rescue roles.
 * Admin is intentionally excluded from public registration.
 */
public class RegisterPage {

    private static final double DEFAULT_WIDTH = 1366;
    private static final double DEFAULT_HEIGHT = 768;

    private static final String DARK_GREEN = "#075B36";
    private static final String PRIMARY_GREEN = "#078A45";
    private static final String BRIGHT_GREEN = "#20D447";
    private static final String LIGHT_MINT = "#E9F9E9";
    private static final String BG_COLOR = "#F8FFF8";
    private static final String MUTED_TEXT = "#5F7067";

    private static final Pattern MOBILE_PATTERN = Pattern.compile("^[0-9]{10,15}$");

    public static final String ROLE_OPTION_USER = "User";
    public static final String ROLE_OPTION_DOCTOR = "Doctor";
    public static final String ROLE_OPTION_RESCUE = "Rescue";

    // Crisp vector icon paths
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

    private static final String SVG_USER =
            "M12 12a4.2 4.2 0 1 0 0-8.4 4.2 4.2 0 0 0 0 8.4zm0 2.1c-4.3 0-7.8 2.2-7.8 4.9v1h15.6v-1"
                    + "c0-2.7-3.5-4.9-7.8-4.9z";

    private static final String SVG_PHONE =
            "M6.6 10.8a15.3 15.3 0 0 0 6.6 6.6l2.2-2.2a1 1 0 0 1 1-.24 11.4 11.4 0 0 0 3.6.57"
                    + " 1 1 0 0 1 1 1V20a1 1 0 0 1-1 1A17 17 0 0 1 3 4a1 1 0 0 1 1-1h3.5a1 1 0 0 1 1 1"
                    + "c0 1.25.2 2.45.57 3.57a1 1 0 0 1-.25 1.02l-2.22 2.21z";

    private static final String SVG_BADGE =
            "M12 2L4 5.6v5.8c0 5.3 3.4 10.1 8 11.6 4.6-1.5 8-6.3 8-11.6V5.6L12 2z"
                    + "m-1.1 14.3l-3.6-3.6 1.4-1.4 2.2 2.2 4.6-4.6 1.4 1.4-6 6z";

    private static final String SVG_BUILDING =
            "M4 21V5a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v16h-6v-4h-4v4H4z"
                    + "m4-12h2v2H8V9zm6 0h2v2h-2V9zm-6 4h2v2H8v-2zm6 0h2v2h-2v-2z";

    private static final String SVG_LOCATION =
            "M12 2a7 7 0 0 0-7 7c0 5.25 7 13 7 13s7-7.75 7-13a7 7 0 0 0-7-7z"
                    + "m0 9.5a2.5 2.5 0 1 1 0-5 2.5 2.5 0 0 1 0 5z";

    private static final String SVG_EYE =
            "M12 5C6.5 5 2 9.2 1 12c1 2.8 5.5 7 11 7s10-4.2 11-7c-1-2.8-5.5-7-11-7z"
                    + "m0 11.5A4.5 4.5 0 1 1 12 7.5a4.5 4.5 0 0 1 0 9zm0-7a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z";

    private static final String SVG_EYE_OFF =
            "M2.4 3.8L3.8 2.4l17.8 17.8-1.4 1.4-2.8-2.8A11.8 11.8 0 0 1 12 20c-5.5 0-10-4.2-11-7"
                    + " .6-1.7 2.2-3.9 4.5-5.4L2.4 3.8zm5.9 5.9l1.5 1.5a2.5 2.5 0 0 0 3 3l1.5 1.5"
                    + "A4.4 4.4 0 0 1 8.3 9.7zM12 5c5.5 0 10 4.2 11 7-.5 1.5-1.8 3.3-3.6 4.7l-1.5-1.5"
                    + "c1.4-1 2.5-2.3 3-3.2-1-2.1-4.6-5-8.9-5-1.1 0-2.1.2-3.1.5L7.3 5.9A11.3 11.3 0 0 1 12 5z";

    private static final String SVG_ARROW_LEFT =
            "M19 11H7.8l4.9-4.9-1.4-1.4L4 12l7.3 7.3 1.4-1.4L7.8 13H19v-2z";

    private static final String SVG_USER_PLUS =
            "M15 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zm-9-1V8H4v3H1v2h3v3h2v-3h3v-2H6z"
                    + "m9 3c-3.8 0-7 2-7 4.5V20h14v-1.5c0-2.5-3.2-4.5-7-4.5z";

    private final FirebaseAuthService authService = new FirebaseAuthService();
    private final FirestoreUserService userService = new FirestoreUserService();
    private final ApprovalService approvalService = new ApprovalService();

    // Holds in-memory Auth response ONLY while retrying a failed Firestore profile write
    // during the same registration screen attempt (prevents EMAIL_EXISTS lockout).
    private FirebaseAuthService.AuthResponse pendingAuthForRetry;
    private String pendingEmailForRetry;

    /**
     * Opens the unified registration page preselected to User.
     */
    public Scene getRegisterScene(Runnable backToLogin) {
        return getRegisterScene(ROLE_OPTION_USER, backToLogin);
    }

    /**
     * Opens the unified registration page preselected to User, Doctor, or Rescue.
     * Any unrecognized or privileged value (such as Admin) is safely coerced to User.
     */
    public Scene getRegisterScene(String preselectedRole, Runnable backToLogin) {
        String initialRole = sanitizeRoleSelection(preselectedRole);

        StackPane root = new StackPane();
        root.setMinSize(0, 0);
        root.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        root.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.WHITE),
                        new Stop(0.55, Color.web(BG_COLOR)),
                        new Stop(1.0, Color.web(LIGHT_MINT))),
                CornerRadii.EMPTY, Insets.EMPTY)));

        Rectangle rootClip = new Rectangle();
        rootClip.widthProperty().bind(root.widthProperty());
        rootClip.heightProperty().bind(root.heightProperty());
        root.setClip(rootClip);

        Node decorativeBg = createDecorativeBackground(root);

        HBox splitLayout = new HBox();
        splitLayout.setAlignment(Pos.CENTER);
        splitLayout.setMinSize(0, 0);

        Label roleNoteTitle = new Label();
        Label roleNoteBody = new Label();
        StackPane roleNoteBadge = new StackPane();

        StackPane leftSection = createLeftBrandingSection(roleNoteBadge, roleNoteTitle, roleNoteBody);
        StackPane rightSection = createRightFormSection(
                initialRole, backToLogin, roleNoteBadge, roleNoteTitle, roleNoteBody);

        leftSection.prefWidthProperty().bind(root.widthProperty().multiply(0.36));
        leftSection.maxWidthProperty().bind(root.widthProperty().multiply(0.36));
        leftSection.minWidthProperty().set(0);
        rightSection.prefWidthProperty().bind(root.widthProperty().multiply(0.64));
        rightSection.maxWidthProperty().bind(root.widthProperty().multiply(0.64));
        rightSection.minWidthProperty().set(0);

        HBox.setHgrow(leftSection, Priority.NEVER);
        HBox.setHgrow(rightSection, Priority.ALWAYS);

        splitLayout.getChildren().addAll(leftSection, rightSection);
        root.getChildren().addAll(decorativeBg, splitLayout);

        // Scale down gracefully on compact laptop screens (e.g., 1280x720) with zero clipping
        Runnable fitScale = () -> {
            double h = root.getHeight();
            double w = root.getWidth();
            if (w <= 0 || h <= 0) {
                return;
            }
            double s = Math.min(1.0, Math.min(w / 1320.0, h / 790.0));
            rightSection.setScaleX(s);
            rightSection.setScaleY(s);
            leftSection.setScaleX(Math.min(1.0, Math.min(w / 1300.0, h / 740.0)));
            leftSection.setScaleY(Math.min(1.0, Math.min(w / 1300.0, h / 740.0)));
        };
        root.widthProperty().addListener((obs, o, n) -> fitScale.run());
        root.heightProperty().addListener((obs, o, n) -> fitScale.run());
        Platform.runLater(fitScale);

        return new Scene(root, DEFAULT_WIDTH, DEFAULT_HEIGHT);
    }

    // -------------------------------------------------------------------------
    // DECORATIVE BACKGROUND
    // -------------------------------------------------------------------------

    private Pane createDecorativeBackground(StackPane root) {
        Pane layer = new Pane();
        layer.setMouseTransparent(true);
        layer.setManaged(false);

        Region topGlow = new Region();
        topGlow.setPrefSize(660, 500);
        topGlow.setBackground(new Background(new BackgroundFill(
                new RadialGradient(0, 0, 0.52, 0.35, 0.52, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#CCF1CC", 0.65)),
                        new Stop(0.55, Color.web(LIGHT_MINT, 0.30)),
                        new Stop(1.0, Color.TRANSPARENT)),
                CornerRadii.EMPTY, Insets.EMPTY)));

        SVGPath paw1 = createBgPaw(54, -22, 0.32);
        SVGPath paw2 = createBgPaw(48, 18, 0.28);
        SVGPath paw3 = createBgPaw(52, -16, 0.28);
        SVGPath paw4 = createBgPaw(52, 22, 0.26);

        Pane topRightLeaves = createTopRightLeaves();

        Path backWave = new Path();
        backWave.setStroke(Color.TRANSPARENT);
        backWave.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#90DF49")),
                new Stop(0.5, Color.web("#58CA3E")),
                new Stop(1.0, Color.web("#8EE04F"))));

        Path midWave = new Path();
        midWave.setStroke(Color.TRANSPARENT);
        midWave.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#25D366")),
                new Stop(0.5, Color.web(PRIMARY_GREEN)),
                new Stop(1.0, Color.web("#21BA50"))));

        Path frontWave = new Path();
        frontWave.setStroke(Color.TRANSPARENT);
        frontWave.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#044C2B")),
                new Stop(0.5, Color.web(DARK_GREEN)),
                new Stop(1.0, Color.web("#045430"))));

        Runnable layout = () -> {
            double w = root.getWidth();
            double h = root.getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            topGlow.setLayoutX(w * 0.45);
            topGlow.setLayoutY(-h * 0.08);
            paw1.setLayoutX(w * 0.025);
            paw1.setLayoutY(h * 0.06);
            paw2.setLayoutX(w * 0.29);
            paw2.setLayoutY(h * 0.12);
            paw3.setLayoutX(w * 0.02);
            paw3.setLayoutY(h * 0.62);
            paw4.setLayoutX(w * 0.94);
            paw4.setLayoutY(h * 0.36);

            topRightLeaves.setLayoutX(w - 280);
            topRightLeaves.setLayoutY(-18);

            backWave.getElements().setAll(
                    new MoveTo(0, h - h * 0.13),
                    new CubicCurveTo(w * 0.16, h - h * 0.16, w * 0.35, h - h * 0.075, w * 0.56, h - h * 0.05),
                    new CubicCurveTo(w * 0.76, h - h * 0.025, w * 0.90, h - h * 0.095, w, h - h * 0.18),
                    new LineTo(w, h), new LineTo(0, h), new ClosePath());

            midWave.getElements().setAll(
                    new MoveTo(0, h - h * 0.10),
                    new CubicCurveTo(w * 0.18, h - h * 0.125, w * 0.36, h - h * 0.05, w * 0.58, h - h * 0.03),
                    new CubicCurveTo(w * 0.78, h - h * 0.012, w * 0.90, h - h * 0.07, w, h - h * 0.13),
                    new LineTo(w, h), new LineTo(0, h), new ClosePath());

            frontWave.getElements().setAll(
                    new MoveTo(0, h - h * 0.072),
                    new CubicCurveTo(w * 0.18, h - h * 0.09, w * 0.38, h - h * 0.028, w * 0.60, h - h * 0.018),
                    new CubicCurveTo(w * 0.80, h - h * 0.008, w * 0.92, h - h * 0.058, w, h - h * 0.088),
                    new LineTo(w, h), new LineTo(0, h), new ClosePath());
        };

        root.widthProperty().addListener((obs, o, n) -> layout.run());
        root.heightProperty().addListener((obs, o, n) -> layout.run());
        Platform.runLater(layout);

        layer.getChildren().addAll(topGlow, paw1, paw2, paw3, paw4, backWave, midWave, frontWave, topRightLeaves);
        return layer;
    }

    private SVGPath createBgPaw(double size, double rotateDeg, double opacity) {
        SVGPath paw = createSvgIcon(SVG_PAW, size, Color.web("#9AD09C", opacity));
        paw.setRotate(rotateDeg);
        return paw;
    }

    private Pane createTopRightLeaves() {
        Pane cluster = new Pane();
        cluster.setPrefSize(300, 250);
        cluster.getChildren().addAll(
                makeLeaf(120, -30, 106, 46, 136, "#6AD428", "#2B8A14"),
                makeLeaf(174, 8, 120, 52, 152, "#9CE83C", "#399F1A"),
                makeLeaf(220, 56, 104, 44, 118, "#7BD92D", "#227811"),
                makeLeaf(160, 68, 94, 40, 132, "#A8EC45", "#43AA1D")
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
        leaf.setEffect(new DropShadow(8, 0, 2, Color.web("#144D18", 0.20)));
        return leaf;
    }

    // -------------------------------------------------------------------------
    // LEFT BRANDING COLUMN
    // -------------------------------------------------------------------------

    private StackPane createLeftBrandingSection(
            StackPane roleNoteBadge, Label roleNoteTitle, Label roleNoteBody) {

        StackPane leftPane = new StackPane();
        leftPane.setAlignment(Pos.CENTER);

        VBox content = new VBox(18);
        content.setAlignment(Pos.CENTER);
        content.setPadding(new Insets(36, 18, 72, 42));

        HBox brandRow = createBrandHeader();

        String scriptFont = pickFont("Segoe Script", "Segoe Print", "Bradley Hand ITC", "Arial");
        Text slogan1 = new Text("Join our mission");
        slogan1.setFont(Font.font(scriptFont, FontWeight.BOLD, 28));
        slogan1.setFill(Color.web(DARK_GREEN));
        Text slogan2 = new Text("for every life");
        slogan2.setFont(Font.font(scriptFont, FontWeight.BOLD, 28));
        slogan2.setFill(Color.web(DARK_GREEN));

        SVGPath underline = new SVGPath();
        underline.setContent("M0 14 Q98 2 198 5");
        underline.setStroke(Color.web("#3CE047"));
        underline.setStrokeWidth(3.6);
        underline.setStrokeLineCap(StrokeLineCap.ROUND);
        underline.setFill(Color.TRANSPARENT);

        VBox sloganStack = new VBox(-6, slogan1, slogan2, underline);
        sloganStack.setAlignment(Pos.CENTER);
        sloganStack.setRotate(-3.0);

        // Dynamic role-info card
        roleNoteBadge.setPrefSize(48, 48);
        roleNoteBadge.setMinSize(48, 48);
        roleNoteBadge.setMaxSize(48, 48);

        roleNoteTitle.setFont(Font.font("Segoe UI", FontWeight.BOLD, 17));
        roleNoteTitle.setTextFill(Color.web(DARK_GREEN));

        roleNoteBody.setFont(Font.font("Segoe UI", FontWeight.MEDIUM, 13.5));
        roleNoteBody.setTextFill(Color.web(MUTED_TEXT));
        roleNoteBody.setWrapText(true);
        roleNoteBody.setTextAlignment(TextAlignment.CENTER);

        VBox noteCard = new VBox(8, roleNoteBadge, roleNoteTitle, roleNoteBody);
        noteCard.setAlignment(Pos.CENTER);
        noteCard.setMaxWidth(340);
        noteCard.setPadding(new Insets(18, 22, 18, 22));
        noteCard.setBackground(new Background(new BackgroundFill(
                Color.web("#FFFFFF", 0.90), new CornerRadii(22), Insets.EMPTY)));
        noteCard.setBorder(new Border(new BorderStroke(
                Color.web("#CDE8D1"), BorderStrokeStyle.SOLID, new CornerRadii(22), new BorderWidths(1.2))));
        noteCard.setEffect(new DropShadow(18, 0, 6, Color.web(DARK_GREEN, 0.08)));

        Label adminNotice = new Label("Admin accounts are provisioned privately\nand cannot be registered here.");
        adminNotice.setFont(Font.font("Segoe UI", FontWeight.MEDIUM, 12));
        adminNotice.setTextFill(Color.web("#5B6E63"));
        adminNotice.setTextAlignment(TextAlignment.CENTER);

        content.getChildren().addAll(brandRow, sloganStack, noteCard, adminNotice);
        leftPane.getChildren().add(content);
        return leftPane;
    }

    private HBox createBrandHeader() {
        Node heartLogo = createJeevMitraHeartLogo(84);

        Region divider = new Region();
        divider.setMinWidth(1.8);
        divider.setPrefWidth(1.8);
        divider.setMaxWidth(1.8);
        divider.setPrefHeight(70);
        divider.setMaxHeight(70);
        divider.setBackground(new Background(new BackgroundFill(
                Color.web(DARK_GREEN, 0.78), CornerRadii.EMPTY, Insets.EMPTY)));

        Text jeev = new Text("Jeev");
        jeev.setFont(Font.font("Segoe UI", FontWeight.BOLD, 44));
        jeev.setFill(Color.web(DARK_GREEN));
        Text mitra = new Text("Mitra");
        mitra.setFont(Font.font("Segoe UI", FontWeight.BOLD, 44));
        mitra.setFill(Color.web(BRIGHT_GREEN));

        HBox titleRow = new HBox(0, jeev, mitra);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        Text sub = new Text("Animal Rescue & Care");
        sub.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 17));
        sub.setFill(Color.web("#1D3328"));

        VBox textGroup = new VBox(-5, titleRow, sub);
        HBox row = new HBox(14, heartLogo, divider, textGroup);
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
                new Stop(0.0, Color.web("#54F038")),
                new Stop(0.5, Color.web(BRIGHT_GREEN)),
                new Stop(1.0, Color.web(PRIMARY_GREEN))));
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

    // -------------------------------------------------------------------------
    // RIGHT REGISTRATION FORM CARD (DYNAMIC FIELDS PER ROLE)
    // -------------------------------------------------------------------------

    private StackPane createRightFormSection(
            String initialRole,
            Runnable backToLogin,
            StackPane roleNoteBadge,
            Label roleNoteTitle,
            Label roleNoteBody
    ) {
        StackPane outer = new StackPane();
        outer.setAlignment(Pos.CENTER);
        outer.setPadding(new Insets(26, 46, 36, 10));

        VBox card = new VBox(12);
        card.setAlignment(Pos.TOP_CENTER);
        card.setMaxWidth(760);
        card.setPrefWidth(720);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.setPadding(new Insets(24, 34, 22, 34));
        card.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.WHITE),
                        new Stop(0.92, Color.web("#FCFDFC")),
                        new Stop(1.0, Color.web("#F2FAF2"))),
                new CornerRadii(34), Insets.EMPTY)));
        card.setBorder(new Border(new BorderStroke(
                Color.web("#D4EDD8"), BorderStrokeStyle.SOLID, new CornerRadii(34), new BorderWidths(1.4))));
        card.setEffect(new DropShadow(32, 0, 12, Color.web(DARK_GREEN, 0.14)));

        // Card header
        HBox headerRow = new HBox(12);
        headerRow.setAlignment(Pos.CENTER);
        StackPane headerBadge = new StackPane(
                new Circle(24, new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web(BRIGHT_GREEN)),
                        new Stop(1.0, Color.web(DARK_GREEN)))),
                createSvgIcon(SVG_USER_PLUS, 24, Color.WHITE));
        Text heading = new Text("Create Account");
        heading.setFont(Font.font("Segoe UI", FontWeight.BOLD, 30));
        heading.setFill(Color.web(DARK_GREEN));
        headerRow.getChildren().addAll(headerBadge, heading);

        Label subHeading = new Label("Register once and access your dedicated JeevMitra portal");
        subHeading.setFont(Font.font("Segoe UI", FontWeight.MEDIUM, 13.5));
        subHeading.setTextFill(Color.web(MUTED_TEXT));

        // Account Type dropdown — ONLY User, Doctor, Rescue (NEVER Admin)
        Label typeLabel = new Label("Select Account Type");
        typeLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        typeLabel.setTextFill(Color.web(DARK_GREEN));

        ComboBox<String> roleCombo = new ComboBox<>();
        roleCombo.getItems().addAll(ROLE_OPTION_USER, ROLE_OPTION_DOCTOR, ROLE_OPTION_RESCUE);
        roleCombo.setValue(initialRole);
        roleCombo.setMaxWidth(Double.MAX_VALUE);
        roleCombo.setPrefHeight(42);
        roleCombo.setCursor(Cursor.HAND);
        roleCombo.setStyle(
                "-fx-background-color: #F4FBF4;"
                        + "-fx-border-color: #B7DEC0;"
                        + "-fx-border-radius: 14;"
                        + "-fx-background-radius: 14;"
                        + "-fx-font-family: 'Segoe UI';"
                        + "-fx-font-size: 14px;"
                        + "-fx-font-weight: bold;"
                        + "-fx-text-fill: #075B36;");

        HBox roleRow = new HBox(12, typeLabel, roleCombo);
        roleRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(roleCombo, Priority.ALWAYS);

        // Common input fields
        TextField fullNameField = new TextField();
        fullNameField.setPromptText("Full Name");
        HBox fullNameRow = createCompactInputRow(SVG_USER, fullNameField, null);

        TextField mobileField = new TextField();
        mobileField.setPromptText("Mobile Number (10-15 digits)");
        HBox mobileRow = createCompactInputRow(SVG_PHONE, mobileField, null);

        TextField emailField = new TextField();
        emailField.setPromptText("Email Address");
        HBox emailRow = createCompactInputRow(SVG_ENVELOPE, emailField, null);

        PasswordField passField = new PasswordField();
        passField.setPromptText("Password (min 6 chars)");
        HBox passRow = createPasswordInputRow(passField);

        PasswordField confirmField = new PasswordField();
        confirmField.setPromptText("Confirm Password");
        HBox confirmRow = createPasswordInputRow(confirmField);

        // Doctor-specific fields
        TextField specializationField = new TextField();
        specializationField.setPromptText("Specialization (e.g., Small Animals, Surgery)");
        HBox specializationRow = createCompactInputRow(SVG_BADGE, specializationField, null);

        TextField qualificationField = new TextField();
        qualificationField.setPromptText("Veterinary Qualification (e.g., BVSc & AH)");
        HBox qualificationRow = createCompactInputRow(SVG_BADGE, qualificationField, null);

        TextField experienceField = new TextField();
        experienceField.setPromptText("Experience (e.g., 5 years)");
        HBox experienceRow = createCompactInputRow(SVG_BADGE, experienceField, null);

        TextField regNumberField = new TextField();
        regNumberField.setPromptText("Medical Registration Number");
        HBox regNumberRow = createCompactInputRow(SVG_BADGE, regNumberField, null);

        TextField clinicField = new TextField();
        clinicField.setPromptText("Clinic / Hospital Name");
        HBox clinicRow = createCompactInputRow(SVG_BUILDING, clinicField, null);

        // Rescue-specific fields
        TextField orgNameField = new TextField();
        orgNameField.setPromptText("Organization / Rescue Team Name");
        HBox orgNameRow = createCompactInputRow(SVG_BUILDING, orgNameField, null);

        TextField contactPersonField = new TextField();
        contactPersonField.setPromptText("Contact Person Name");
        HBox contactPersonRow = createCompactInputRow(SVG_USER, contactPersonField, null);

        TextField orgAddressField = new TextField();
        orgAddressField.setPromptText("Organization Address");
        HBox orgAddressRow = createCompactInputRow(SVG_LOCATION, orgAddressField, null);

        TextField rescueExperienceField = new TextField();
        rescueExperienceField.setPromptText("Rescue Experience (e.g., 3 years)");
        HBox rescueExperienceRow = createCompactInputRow(SVG_BADGE, rescueExperienceField, null);

        // Dynamic container rebuilt cleanly with fade transition when role changes
        VBox dynamicFieldsContainer = new VBox(8);
        dynamicFieldsContainer.setFillWidth(true);
        dynamicFieldsContainer.setPadding(new Insets(2, 4, 2, 4));
        dynamicFieldsContainer.setStyle("-fx-background-color: transparent;");

        java.util.function.Consumer<Boolean> rebuildFields = animate -> {
            String role = roleCombo.getValue();
            dynamicFieldsContainer.getChildren().clear();

            GridPane grid = createTwoColumnGrid();
            if (ROLE_OPTION_USER.equals(role)) {
                grid.add(labeled("Full Name", fullNameRow), 0, 0);
                grid.add(labeled("Mobile Number", mobileRow), 1, 0);
                grid.add(labeled("Email Address", emailRow), 0, 1, 2, 1);
                grid.add(labeled("Password", passRow), 0, 2);
                grid.add(labeled("Confirm Password", confirmRow), 1, 2);
                dynamicFieldsContainer.getChildren().add(grid);
            } else if (ROLE_OPTION_DOCTOR.equals(role)) {
                grid.add(labeled("Full Name", fullNameRow), 0, 0);
                grid.add(labeled("Mobile Number", mobileRow), 1, 0);
                grid.add(labeled("Email Address", emailRow), 0, 1, 2, 1);
                grid.add(labeled("Specialization", specializationRow), 0, 2);
                grid.add(labeled("Qualification", qualificationRow), 1, 2);
                grid.add(labeled("Clinic / Hospital Name", clinicRow), 0, 3);
                grid.add(labeled("Experience", experienceRow), 1, 3);
                grid.add(labeled("Medical Registration Number", regNumberRow), 0, 4, 2, 1);
                grid.add(labeled("Password", passRow), 0, 5);
                grid.add(labeled("Confirm Password", confirmRow), 1, 5);
                dynamicFieldsContainer.getChildren().add(grid);
            } else {
                grid.add(labeled("Organization / Rescue Team Name", orgNameRow), 0, 0);
                grid.add(labeled("Contact Person / Full Name", contactPersonRow), 1, 0);
                grid.add(labeled("Email Address", emailRow), 0, 1);
                grid.add(labeled("Mobile Number", mobileRow), 1, 1);
                grid.add(labeled("Organization Address", orgAddressRow), 0, 2, 2, 1);
                grid.add(labeled("Rescue Experience", rescueExperienceRow), 0, 3, 2, 1);
                grid.add(labeled("Password", passRow), 0, 4);
                grid.add(labeled("Confirm Password", confirmRow), 1, 4);
                dynamicFieldsContainer.getChildren().add(grid);
            }

            updateRoleNote(role, roleNoteBadge, roleNoteTitle, roleNoteBody);

            if (animate) {
                FadeTransition fade = new FadeTransition(Duration.millis(200), dynamicFieldsContainer);
                fade.setFromValue(0.35);
                fade.setToValue(1.0);
                fade.play();
            } else {
                dynamicFieldsContainer.setOpacity(1.0);
            }
        };

        // Status label
        Label statusLabel = new Label();
        statusLabel.setWrapText(true);
        statusLabel.setMaxWidth(Double.MAX_VALUE);
        statusLabel.setAlignment(Pos.CENTER);
        statusLabel.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 12.5));
        statusLabel.setTextFill(Color.web("#C62828"));
        statusLabel.setMinHeight(18);

        // Action buttons
        Button registerBtn = createPrimaryButton("Create Account");
        Button backBtn = createBackButton();
        HBox actionRow = new HBox(14, backBtn, registerBtn);
        actionRow.setAlignment(Pos.CENTER);
        HBox.setHgrow(registerBtn, Priority.ALWAYS);

        // Initialize dynamic fields for the preselected role (no initial fade lag)
        rebuildFields.accept(false);
        roleCombo.setOnAction(e -> {
            statusLabel.setText("");
            clearPendingRetry(registerBtn);
            rebuildFields.accept(true);
        });

        // Submit registration -> Firebase Auth -> role-appropriate Firestore collection
        // User -> users/{uid} (immediately active)
        // Doctor -> doctor_requests/{uid} (approvalStatus = pending)
        // Rescue -> rescue_requests/{uid} (approvalStatus = pending)
        registerBtn.setOnAction(e -> {
            String selectedRole = sanitizeRoleSelection(roleCombo.getValue());
            String fullName = ROLE_OPTION_RESCUE.equals(selectedRole)
                    ? contactPersonField.getText().trim()
                    : fullNameField.getText().trim();
            String mobile = mobileField.getText().trim();
            String email = emailField.getText().trim().toLowerCase(Locale.ROOT);
            String password = passField.getText();
            String confirmPassword = confirmField.getText();

            String specialization = specializationField.getText().trim();
            String qualification = qualificationField.getText().trim();
            String experience = experienceField.getText().trim();
            String regNumber = regNumberField.getText().trim();
            String clinic = clinicField.getText().trim();

            String orgName = orgNameField.getText().trim();
            String contactPerson = contactPersonField.getText().trim();
            String orgAddress = orgAddressField.getText().trim();
            String rescueExperience = rescueExperienceField.getText().trim();

            String validationError = validateRegistrationInputForRequests(
                    selectedRole, fullName, email, mobile, password, confirmPassword,
                    specialization, qualification, experience, regNumber, clinic,
                    orgName, contactPerson, orgAddress, rescueExperience
            );
            if (validationError != null) {
                statusLabel.setTextFill(Color.web("#C62828"));
                statusLabel.setText(validationError);
                return;
            }

            boolean isRetryProfileOnly = pendingAuthForRetry != null
                    && email.equals(pendingEmailForRetry);

            statusLabel.setTextFill(Color.web(PRIMARY_GREEN));
            statusLabel.setText(isRetryProfileOnly
                    ? "Retrying database submission..."
                    : (ROLE_OPTION_USER.equals(selectedRole)
                            ? "Creating account and saving profile..."
                            : "Submitting registration request for Admin approval..."));
            registerBtn.setDisable(true);
            backBtn.setDisable(true);
            roleCombo.setDisable(true);

            String displayName = ROLE_OPTION_RESCUE.equals(selectedRole) ? orgName : fullName;
            String createdAt = Instant.now().toString();

            CompletableFuture<FirebaseAuthService.AuthResponse> authStep = isRetryProfileOnly
                    ? CompletableFuture.completedFuture(pendingAuthForRetry)
                    : authService.register(displayName, email, password);

            authStep.thenCompose(auth -> {
                        if (auth == null || isBlank(auth.getLocalId()) || isBlank(auth.getIdToken())) {
                            return CompletableFuture.failedFuture(
                                    new FirestoreUserService.ProfileException(
                                            "MISSING_UID",
                                            "Firebase Authentication succeeded, but the UID or authentication token was missing."));
                        }
                        // Remember Auth result in memory ONLY in case the Firestore write fails
                        pendingAuthForRetry = auth;
                        pendingEmailForRetry = email;
                        String canonicalEmail = auth.getEmail() != null
                                ? auth.getEmail().trim().toLowerCase(Locale.ROOT)
                                : email;

                        if (ROLE_OPTION_DOCTOR.equals(selectedRole)) {
                            DoctorRequest req = DoctorRequest.newPending(
                                    auth.getLocalId(), fullName, canonicalEmail, mobile,
                                    specialization, qualification, clinic, experience, regNumber, createdAt);
                            return approvalService.submitDoctorRequest(req, auth.getIdToken())
                                    .thenApply(saved -> "DOCTOR");
                        }
                        if (ROLE_OPTION_RESCUE.equals(selectedRole)) {
                            RescueRequest req = RescueRequest.newPending(
                                    auth.getLocalId(), contactPerson, canonicalEmail, mobile,
                                    orgName, orgAddress, rescueExperience, createdAt);
                            return approvalService.submitRescueRequest(req, auth.getIdToken())
                                    .thenApply(saved -> "RESCUE");
                        }
                        UserProfile profile = UserProfile.forUser(
                                auth.getLocalId(), fullName, canonicalEmail, mobile, createdAt);
                        return userService.saveUserProfile(profile, auth.getIdToken())
                                .thenApply(saved -> "USER");
                    })
                    .whenComplete((savedRole, error) -> Platform.runLater(() -> {
                        registerBtn.setDisable(false);
                        backBtn.setDisable(false);
                        roleCombo.setDisable(false);

                        if (error != null) {
                            statusLabel.setTextFill(Color.web("#C62828"));
                            String msg = FirebaseAuthService.extractUserMessage(error);
                            if (pendingAuthForRetry != null) {
                                registerBtn.setText("Retry Submitting Request");
                                statusLabel.setText(
                                        "Auth account created, but registration details could not be saved: " + msg);
                            } else {
                                statusLabel.setText(msg);
                            }
                            return;
                        }

                        clearPendingRetry(registerBtn);
                        statusLabel.setText("");
                        passField.clear();
                        confirmField.clear();

                        Alert alert = new Alert(Alert.AlertType.INFORMATION);
                        alert.setTitle("Registration Successful");
                        if ("DOCTOR".equals(savedRole)) {
                            alert.setHeaderText("Doctor Registration Submitted");
                            alert.setContentText(
                                    "Your Doctor registration has been submitted successfully. Please wait for Admin approval.");
                        } else if ("RESCUE".equals(savedRole)) {
                            alert.setHeaderText("Rescue Registration Submitted");
                            alert.setContentText(
                                    "Your Rescue registration request has been submitted successfully. Please wait for Admin approval.");
                        } else {
                            alert.setHeaderText("Account Activated");
                            alert.setContentText(
                                    "Your JeevMitra User account has been created and is ready to use. Please log in.");
                        }
                        alert.showAndWait();

                        if (backToLogin != null) {
                            backToLogin.run();
                        }
                    }));
        });

        backBtn.setOnAction(e -> {
            clearPendingRetry(registerBtn);
            if (backToLogin != null) {
                backToLogin.run();
            }
        });

        // Keep dynamic fields clean without ScrollPane chrome on desktop resolutions
        card.getChildren().addAll(
                headerRow,
                subHeading,
                roleRow,
                dynamicFieldsContainer,
                statusLabel,
                actionRow
        );

        outer.getChildren().add(card);
        return outer;
    }

    private void updateRoleNote(
            String role, StackPane badge, Label title, Label body) {

        badge.getChildren().clear();
        String colorHex;
        if (ROLE_OPTION_DOCTOR.equals(role)) {
            colorHex = "#0D6EFD";
            title.setText("Doctor Verification");
            body.setText("Doctor registrations start as PENDING_APPROVAL.\n"
                    + "An authorized administrator must verify your credentials before Doctor Dashboard access is granted.");
        } else if (ROLE_OPTION_RESCUE.equals(role)) {
            colorHex = "#F56A00";
            title.setText("Rescue Team Verification");
            body.setText("Rescue registrations start as PENDING_APPROVAL.\n"
                    + "An authorized administrator must approve your organization before Rescue Dashboard access is granted.");
        } else {
            colorHex = PRIMARY_GREEN;
            title.setText("User Account");
            body.setText("User accounts are activated immediately after registration.\n"
                    + "Use User Login to access adoption, appointments, and rescue reporting.");
        }

        Circle c = new Circle(24, Color.web(colorHex));
        SVGPath icon = createSvgIcon(SVG_BADGE, 24, Color.WHITE);
        badge.getChildren().addAll(c, icon);
    }

    private static UserProfile buildProfileForRole(
            String selectedRole, String uid, String fullName, String email, String mobile, String createdAt,
            String qualification, String regNumber, String clinic,
            String orgName, String contactPerson, String orgAddress, String verification
    ) {
        if (ROLE_OPTION_DOCTOR.equals(selectedRole)) {
            return UserProfile.forDoctor(uid, fullName, email, mobile, createdAt, qualification, regNumber, clinic);
        }
        if (ROLE_OPTION_RESCUE.equals(selectedRole)) {
            return UserProfile.forRescue(uid, orgName, contactPerson, email, mobile, createdAt, orgAddress, verification);
        }
        return UserProfile.forUser(uid, fullName, email, mobile, createdAt);
    }

    // -------------------------------------------------------------------------
    // PUBLIC VALIDATION HELPERS (REUSED & UNIT-TESTABLE)
    // -------------------------------------------------------------------------

    public static String sanitizeRoleSelection(String role) {
        if (role == null) {
            return ROLE_OPTION_USER;
        }
        String normalized = role.trim();
        if (normalized.equalsIgnoreCase(ROLE_OPTION_DOCTOR)) {
            return ROLE_OPTION_DOCTOR;
        }
        if (normalized.equalsIgnoreCase(ROLE_OPTION_RESCUE)) {
            return ROLE_OPTION_RESCUE;
        }
        return ROLE_OPTION_USER;
    }

    public static boolean isValidMobile(String mobile) {
        if (mobile == null) {
            return false;
        }
        String digits = mobile.replaceAll("[\\s\\-+()]", "");
        return MOBILE_PATTERN.matcher(digits).matches();
    }

    /**
     * Backwards-compatible User registration validation overload.
     */
    public static String validateRegistrationInput(
            String fullName, String email, String password, String confirmPassword
    ) {
        if (isBlank(fullName)) {
            return "Please enter your full name.";
        }
        String credError = FirebaseAuthService.validateCredentials(email, password, true);
        if (credError != null) {
            return credError;
        }
        if (isBlank(confirmPassword)) {
            return "Please confirm your password.";
        }
        if (!password.equals(confirmPassword)) {
            return "Password and Confirm Password do not match.";
        }
        return null;
    }

    /**
     * Full role-aware registration validation for the approval-request workflow
     * (Doctor: specialization, qualification, clinic, experience, registrationNumber;
     * Rescue: organizationName, fullName/contactPerson, organizationAddress, rescueExperience).
     */
    public static String validateRegistrationInputForRequests(
            String selectedRole,
            String fullName,
            String email,
            String mobile,
            String password,
            String confirmPassword,
            String specialization,
            String qualification,
            String experience,
            String medicalRegNumber,
            String clinicName,
            String orgName,
            String contactPerson,
            String orgAddress,
            String rescueExperience
    ) {
        if (selectedRole != null && selectedRole.trim().equalsIgnoreCase(UserProfile.ROLE_ADMIN)) {
            return "Admin accounts cannot be created through public registration.";
        }
        String role = sanitizeRoleSelection(selectedRole);

        if (ROLE_OPTION_RESCUE.equals(role)) {
            if (isBlank(orgName)) {
                return "Please enter your organization or rescue team name.";
            }
            if (isBlank(contactPerson)) {
                return "Please enter the contact person name.";
            }
        } else if (isBlank(fullName)) {
            return "Please enter your full name.";
        }

        if (isBlank(email)) {
            return "Please enter your email address.";
        }
        if (!FirebaseAuthService.isValidEmail(email)) {
            return "Please enter a valid email address.";
        }
        if (isBlank(mobile)) {
            return "Please enter your mobile number.";
        }
        if (!isValidMobile(mobile)) {
            return "Please enter a valid mobile number (10 to 15 digits).";
        }

        if (ROLE_OPTION_DOCTOR.equals(role)) {
            if (isBlank(specialization)) {
                return "Please enter your veterinary specialization.";
            }
            if (isBlank(qualification)) {
                return "Please enter your veterinary qualification.";
            }
            if (isBlank(clinicName)) {
                return "Please enter your clinic or hospital name.";
            }
            if (isBlank(experience)) {
                return "Please enter your years of experience.";
            }
            if (isBlank(medicalRegNumber)) {
                return "Please enter your medical registration number.";
            }
        } else if (ROLE_OPTION_RESCUE.equals(role)) {
            if (isBlank(orgAddress)) {
                return "Please enter your organization address.";
            }
            if (isBlank(rescueExperience)) {
                return "Please enter your rescue experience.";
            }
        }

        if (password == null || password.isEmpty()) {
            return "Please enter your password.";
        }
        if (password.length() < 6) {
            return "Password must be at least 6 characters long.";
        }
        if (confirmPassword == null || confirmPassword.isEmpty()) {
            return "Please confirm your password.";
        }
        if (!password.equals(confirmPassword)) {
            return "Password and Confirm Password do not match.";
        }
        return null;
    }

    /**
     * Full role-aware registration validation covering User, Doctor, and Rescue.
     */
    public static String validateRegistrationInput(
            String selectedRole,
            String fullName,
            String email,
            String mobile,
            String password,
            String confirmPassword,
            String qualification,
            String medicalRegNumber,
            String clinicName,
            String orgName,
            String contactPerson,
            String orgAddress,
            String verificationDetails
    ) {
        if (selectedRole != null && selectedRole.trim().equalsIgnoreCase(UserProfile.ROLE_ADMIN)) {
            return "Admin accounts cannot be created through public registration.";
        }

        String role = sanitizeRoleSelection(selectedRole);

        if (ROLE_OPTION_RESCUE.equals(role)) {
            if (isBlank(orgName)) {
                return "Please enter your organization or rescue team name.";
            }
            if (isBlank(contactPerson)) {
                return "Please enter the contact person name.";
            }
        } else if (isBlank(fullName)) {
            return "Please enter your full name.";
        }

        if (isBlank(email)) {
            return "Please enter your email address.";
        }
        if (!FirebaseAuthService.isValidEmail(email)) {
            return "Please enter a valid email address.";
        }
        if (isBlank(mobile)) {
            return "Please enter your mobile number.";
        }
        if (!isValidMobile(mobile)) {
            return "Please enter a valid mobile number (10 to 15 digits).";
        }

        if (ROLE_OPTION_DOCTOR.equals(role)) {
            if (isBlank(qualification)) {
                return "Please enter your veterinary qualification.";
            }
            if (isBlank(medicalRegNumber)) {
                return "Please enter your medical registration number.";
            }
            if (isBlank(clinicName)) {
                return "Please enter your clinic or hospital name.";
            }
        } else if (ROLE_OPTION_RESCUE.equals(role)) {
            if (isBlank(orgAddress)) {
                return "Please enter your organization address.";
            }
            if (isBlank(verificationDetails)) {
                return "Please enter your registration or verification details.";
            }
        }

        if (password == null || password.isEmpty()) {
            return "Please enter your password.";
        }
        if (password.length() < 6) {
            return "Password must be at least 6 characters long.";
        }
        if (confirmPassword == null || confirmPassword.isEmpty()) {
            return "Please confirm your password.";
        }
        if (!password.equals(confirmPassword)) {
            return "Password and Confirm Password do not match.";
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // UI COMPONENT HELPERS
    // -------------------------------------------------------------------------

    private GridPane createTwoColumnGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(10);

        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        c1.setHgrow(Priority.ALWAYS);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        c2.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(c1, c2);
        return grid;
    }

    private VBox labeled(String title, Node field) {
        Label lbl = new Label(title);
        lbl.setStyle(
                "-fx-text-fill: #075B36;"
                        + "-fx-font-family: 'Segoe UI';"
                        + "-fx-font-size: 12.5px;"
                        + "-fx-font-weight: bold;");
        return new VBox(4, lbl, field);
    }

    private HBox createPasswordInputRow(PasswordField passField) {
        TextField plain = new TextField();
        plain.setPromptText(passField.getPromptText());
        plain.setVisible(false);
        plain.setManaged(false);
        plain.textProperty().bindBidirectional(passField.textProperty());

        SVGPath eye = createSvgIcon(SVG_EYE_OFF, 18, Color.web("#2E463A"));
        Button toggle = new Button();
        toggle.setGraphic(eye);
        toggle.setBackground(Background.EMPTY);
        toggle.setCursor(Cursor.HAND);
        toggle.setPadding(new Insets(2, 4, 2, 4));
        toggle.setFocusTraversable(false);
        toggle.setOnAction(e -> {
            boolean showing = plain.isVisible();
            plain.setVisible(!showing);
            plain.setManaged(!showing);
            passField.setVisible(showing);
            passField.setManaged(showing);
            eye.setContent(showing ? SVG_EYE_OFF : SVG_EYE);
            scaleSvgTo(eye, 18);
        });

        StackPane stack = new StackPane(passField, plain);
        stack.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(stack, Priority.ALWAYS);
        return createCompactInputRow(SVG_LOCK, stack, toggle);
    }

    private HBox createCompactInputRow(String svgIcon, Node inputNode, Node trailingNode) {
        SVGPath icon = createSvgIcon(svgIcon, 18, Color.web(DARK_GREEN));
        StackPane iconWrap = new StackPane(icon);
        iconWrap.setPrefSize(26, 26);
        iconWrap.setMinSize(26, 26);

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

        HBox row = new HBox(8, iconWrap, inputNode);
        if (trailingNode != null) {
            row.getChildren().add(trailingNode);
        }
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPrefHeight(42);
        row.setMinHeight(40);
        row.setPadding(new Insets(0, 12, 0, 12));

        Border normalBorder = new Border(new BorderStroke(
                Color.web("#D4E4D6"), BorderStrokeStyle.SOLID, new CornerRadii(14), new BorderWidths(1.2)));
        Border focusedBorder = new Border(new BorderStroke(
                Color.web(PRIMARY_GREEN), BorderStrokeStyle.SOLID, new CornerRadii(14), new BorderWidths(1.6)));

        row.setBackground(new Background(new BackgroundFill(
                Color.web("#F8FAF8"), new CornerRadii(14), Insets.EMPTY)));
        row.setBorder(normalBorder);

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
        field.setFont(Font.font("Segoe UI", FontWeight.MEDIUM, 13.5));
        field.setStyle(
                "-fx-background-color: transparent;"
                        + "-fx-background-insets: 0;"
                        + "-fx-border-color: transparent;"
                        + "-fx-border-width: 0;"
                        + "-fx-padding: 0 4 0 0;"
                        + "-fx-focus-color: transparent;"
                        + "-fx-faint-focus-color: transparent;"
                        + "-fx-text-fill: #1A2E25;"
                        + "-fx-prompt-text-fill: #6E7E76;");
        field.setMaxWidth(Double.MAX_VALUE);
        field.setPrefHeight(36);
    }

    private Button createPrimaryButton(String text) {
        SVGPath icon = createSvgIcon(SVG_USER_PLUS, 20, Color.WHITE);
        Button btn = new Button(text, icon);
        btn.setGraphicTextGap(10);
        btn.setFont(Font.font("Segoe UI", FontWeight.BOLD, 16));
        btn.setTextFill(Color.WHITE);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setPrefHeight(48);
        btn.setCursor(Cursor.HAND);

        Background normalBg = new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#0FA844")),
                        new Stop(0.5, Color.web(BRIGHT_GREEN)),
                        new Stop(1.0, Color.web(DARK_GREEN))),
                new CornerRadii(24), Insets.EMPTY));
        Background hoverBg = new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                        new Stop(0.0, Color.web("#18BD4F")),
                        new Stop(0.5, Color.web("#33E36C")),
                        new Stop(1.0, Color.web("#076B3E"))),
                new CornerRadii(24), Insets.EMPTY));

        btn.setBackground(normalBg);
        btn.setEffect(new DropShadow(14, 0, 5, Color.web(PRIMARY_GREEN, 0.34)));

        btn.setOnMouseEntered(e -> {
            btn.setBackground(hoverBg);
            animateScale(btn, 1.015);
        });
        btn.setOnMouseExited(e -> {
            btn.setBackground(normalBg);
            animateScale(btn, 1.0);
        });
        return btn;
    }

    private Button createBackButton() {
        SVGPath backIcon = createSvgIcon(SVG_ARROW_LEFT, 17, Color.web(DARK_GREEN));
        Button btn = new Button("Back to Login", backIcon);
        btn.setGraphicTextGap(8);
        btn.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14.5));
        btn.setTextFill(Color.web(DARK_GREEN));
        btn.setPrefSize(185, 48);
        btn.setMinWidth(165);
        btn.setCursor(Cursor.HAND);

        Background normalBg = new Background(new BackgroundFill(
                Color.WHITE, new CornerRadii(24), Insets.EMPTY));
        Background hoverBg = new Background(new BackgroundFill(
                Color.web(LIGHT_MINT), new CornerRadii(24), Insets.EMPTY));
        Border border = new Border(new BorderStroke(
                Color.web(PRIMARY_GREEN), BorderStrokeStyle.SOLID, new CornerRadii(24), new BorderWidths(1.5)));

        btn.setBackground(normalBg);
        btn.setBorder(border);
        btn.setOnMouseEntered(e -> btn.setBackground(hoverBg));
        btn.setOnMouseExited(e -> btn.setBackground(normalBg));
        return btn;
    }

    private void animateScale(Node node, double target) {
        ScaleTransition s = new ScaleTransition(Duration.millis(120), node);
        s.setToX(target);
        s.setToY(target);
        s.setInterpolator(Interpolator.EASE_OUT);
        s.play();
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

    private void clearPendingRetry(Button registerBtn) {
        pendingAuthForRetry = null;
        pendingEmailForRetry = null;
        registerBtn.setText("Create Account");
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
