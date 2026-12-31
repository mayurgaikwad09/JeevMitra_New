package com.techyuva.view.User;

import com.techyuva.view.Login.NavigationManager;

import java.io.InputStream;

import javafx.animation.ScaleTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/**
 * Pure native JavaFX "About Us" page accessible from the User Dashboard
 * sidebar.
 * Matches the JeevMitra dark-green, soft-mint, and white User theme.
 */
public class AboutUsPage {

    private static final String PAGE_BG = "#F3FAF5";
    private static final String DARK_GREEN = "#10543F";
    private static final String PRIMARY_GREEN = "#16815F";
    private static final String SOFT_MINT = "#E8F6EF";
    private static final String BORDER = "#D4E9DC";
    private static final String BODY_TEXT = "#26352D";
    private static final String MUTED_TEXT = "#5B7269";
    private static final double PORTRAIT_SIZE = 180;

    public Scene getAboutUsScene(Runnable backToHome) {
        VBox pageContent = new VBox(20);
        pageContent.setPadding(new Insets(26, 30, 36, 30));
        pageContent.setAlignment(Pos.TOP_CENTER);
        pageContent.setMaxWidth(980);
        pageContent.setStyle("-fx-background-color:" + PAGE_BG + ";");

        pageContent.getChildren().addAll(
                buildHeroCard(),
                buildWhyJeevMitraCard(),
                buildCoreValuesCard(),
                buildGuidingInstituteCard(),
                buildMasterCard(),
                buildInstructorCard(),
                buildMentorsCard(),
                buildTeamMembersCard(),
                buildContactCard());

        StackPane centeringWrapper = new StackPane(pageContent);
        centeringWrapper.setAlignment(Pos.TOP_CENTER);
        centeringWrapper.setStyle("-fx-background-color:" + PAGE_BG + ";");

        ScrollPane scrollPane = new ScrollPane(centeringWrapper);
        scrollPane.setFitToWidth(true);
        scrollPane.setPannable(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setStyle("-fx-background:" + PAGE_BG + ";-fx-background-color:" + PAGE_BG
                + ";-fx-border-color:transparent;");
        Sidebar.makeVerticalScrollBarSlim(scrollPane);

        HBox root = new HBox(0, Sidebar.create("About Us"), scrollPane);
        HBox.setHgrow(scrollPane, Priority.ALWAYS);
        root.setStyle("-fx-background-color:" + PAGE_BG + ";");

        return NavigationManager.createSizedScene(root);
    }

    // -------------------------------------------------------------------------
    // 1. HERO HEADER CARD
    // -------------------------------------------------------------------------
    private VBox buildHeroCard() {
        Region topBar = accentBar(PRIMARY_GREEN, 5);

        Label taglinePill = new Label("CARE  •  RESCUE  •  PROTECT");
        taglinePill.setStyle("-fx-background-color:" + SOFT_MINT + ";-fx-text-fill:" + DARK_GREEN
                + ";-fx-border-color:" + BORDER + ";-fx-border-width:1;"
                + "-fx-font-size:11px;-fx-font-weight:bold;-fx-padding:4 14;"
                + "-fx-background-radius:999;-fx-border-radius:999;");

        Image jmImg = loadFirstImage("/assets/imagaes/logo.jpeg", "/assets/Image/logo.png");
        StackPane jmLogoFrame = new StackPane();
        jmLogoFrame.setPrefSize(64, 64);
        jmLogoFrame.setMinSize(64, 64);
        jmLogoFrame.setMaxSize(64, 64);
        jmLogoFrame.setAlignment(Pos.CENTER);
        jmLogoFrame.setStyle("-fx-background-color:" + SOFT_MINT + ";-fx-background-radius:14;"
                + "-fx-border-color:" + BORDER + ";-fx-border-width:1.3;-fx-border-radius:14;");
        if (jmImg != null) {
            ImageView iv = new ImageView(jmImg);
            iv.setFitWidth(54);
            iv.setFitHeight(54);
            iv.setPreserveRatio(true);
            iv.setSmooth(true);
            Rectangle clip = new Rectangle(54, 54);
            clip.setArcWidth(14);
            clip.setArcHeight(14);
            iv.setClip(clip);
            jmLogoFrame.getChildren().add(iv);
        } else {
            Label fallback = new Label("JM");
            fallback.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");
            jmLogoFrame.getChildren().add(fallback);
        }

        Label title = new Label("About JeevMitra");
        title.setStyle("-fx-font-size:30px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");

        HBox headingRow = new HBox(16, jmLogoFrame, new VBox(6, taglinePill, title));
        headingRow.setAlignment(Pos.CENTER_LEFT);

        Label mission = new Label(
                "JeevMitra is a compassionate animal welfare platform built to bridge the gap "
                        + "between caring citizens, dedicated rescue teams, and trusted veterinarians. "
                        + "From rapid emergency rescue coordination to AI-assisted health checks, veterinary "
                        + "appointments, adoptions, and reuniting lost pets, JeevMitra empowers communities "
                        + "to act swiftly and protect every life.");
        mission.setWrapText(true);
        mission.setStyle("-fx-font-size:14px;-fx-text-fill:" + BODY_TEXT + ";-fx-line-spacing:4;");

        VBox body = new VBox(14, headingRow, mission);
        body.setPadding(new Insets(26, 28, 28, 28));
        body.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(topBar, body);
        styleCard(card, "#FFFFFF", BORDER);
        return card;
    }

    // -------------------------------------------------------------------------
    // 2. WHY JEEVMITRA? CARD (Soft Green Tinted)
    // -------------------------------------------------------------------------
    private VBox buildWhyJeevMitraCard() {
        Label heading = sectionHeading("Why JeevMitra?");
        Label sub = sectionSubtitle("Everything citizens and caregivers need for timely, compassionate animal care.");

        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(14);
        for (int i = 0; i < 2; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(50);
            cc.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(cc);
        }

        VBox f1 = featureTile("!", "#D97706", "#FEF3C7",
                "Live Animal Rescue Reports",
                "Report injured or distressed animals with photos and location for fast rescue dispatch.");
        VBox f2 = featureTile("+", "#0F766E", "#CCFBF1",
                "AI Health Scan",
                "Upload pet photos and symptoms for instant AI-assisted preliminary health guidance.");
        VBox f3 = featureTile("★", "#2563EB", "#DBEAFE",
                "Veterinary Appointments",
                "Book in-person or video consultations with approved, caring veterinarians.");
        VBox f4 = featureTile("♥", "#16815F", "#DCFCE7",
                "Adoption & Lost-Found",
                "Reunite missing pets with families and help rescued animals find loving forever homes.");

        grid.add(f1, 0, 0);
        grid.add(f2, 1, 0);
        grid.add(f3, 0, 1);
        grid.add(f4, 1, 1);
        GridPane.setHgrow(f1, Priority.ALWAYS);
        GridPane.setHgrow(f2, Priority.ALWAYS);
        GridPane.setHgrow(f3, Priority.ALWAYS);
        GridPane.setHgrow(f4, Priority.ALWAYS);

        VBox card = new VBox(14, new VBox(4, heading, sub), grid);
        card.setPadding(new Insets(24, 26, 26, 26));
        styleCard(card, SOFT_MINT, "#C5E3D5");
        return card;
    }

    private VBox featureTile(String glyph, String fgHex, String bgHex, String title, String desc) {
        Label icon = new Label(glyph);
        icon.setAlignment(Pos.CENTER);
        icon.setPrefSize(38, 38);
        icon.setMinSize(38, 38);
        icon.setMaxSize(38, 38);
        icon.setStyle("-fx-background-color:" + bgHex + ";-fx-text-fill:" + fgHex
                + ";-fx-font-size:17px;-fx-font-weight:bold;-fx-background-radius:999;");

        Label t = new Label(title);
        t.setWrapText(true);
        t.setStyle("-fx-font-size:14.5px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");

        Label d = new Label(desc);
        d.setWrapText(true);
        d.setStyle("-fx-font-size:12.5px;-fx-text-fill:" + MUTED_TEXT + ";-fx-line-spacing:2;");

        HBox top = new HBox(12, icon, t);
        top.setAlignment(Pos.CENTER_LEFT);

        VBox tile = new VBox(10, top, d);
        tile.setPadding(new Insets(16, 18, 16, 18));
        tile.setMaxWidth(Double.MAX_VALUE);
        tile.setMaxHeight(Double.MAX_VALUE);
        tile.setStyle("-fx-background-color:#FFFFFF;-fx-background-radius:12;"
                + "-fx-border-color:" + BORDER + ";-fx-border-width:1;-fx-border-radius:12;");
        attachHoverScale(tile, 1.018);
        return tile;
    }

    // -------------------------------------------------------------------------
    // 3. OUR CORE VALUES CARD
    // -------------------------------------------------------------------------
    private VBox buildCoreValuesCard() {
        Label heading = sectionHeading("Our Core Values");
        Label sub = sectionSubtitle("The principles guiding every rescue, consultation, and feature we build.");

        VBox rows = new VBox(12,
                valueRow("1", "Compassion First",
                        "Every animal deserves dignity, timely medical care, and a safe environment."),
                valueRow("2", "Fast Response",
                        "Real-time alerts and structured workflows connect distress reports to rescue teams without delay."),
                valueRow("3", "Community Driven",
                        "Citizens, volunteers, shelters, and veterinarians working together build lasting change."));

        VBox card = new VBox(14, new VBox(4, heading, sub), rows);
        card.setPadding(new Insets(24, 26, 26, 26));
        styleCard(card, "#FFFFFF", BORDER);
        return card;
    }

    private HBox valueRow(String num, String title, String desc) {
        Label badge = new Label(num);
        badge.setAlignment(Pos.CENTER);
        badge.setPrefSize(36, 36);
        badge.setMinSize(36, 36);
        badge.setMaxSize(36, 36);
        badge.setStyle("-fx-background-color:" + PRIMARY_GREEN + ";-fx-text-fill:#FFFFFF;"
                + "-fx-font-size:14px;-fx-font-weight:bold;-fx-background-radius:999;");

        Label t = new Label(title);
        t.setStyle("-fx-font-size:14.5px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");

        Label d = new Label(desc);
        d.setWrapText(true);
        d.setStyle("-fx-font-size:13px;-fx-text-fill:" + BODY_TEXT + ";");

        VBox text = new VBox(2, t, d);
        HBox.setHgrow(text, Priority.ALWAYS);

        HBox row = new HBox(14, badge, text);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(12, 16, 12, 16));
        row.setStyle("-fx-background-color:" + SOFT_MINT + ";-fx-background-radius:12;"
                + "-fx-border-color:" + BORDER + ";-fx-border-width:1;-fx-border-radius:12;");
        return row;
    }

    // -------------------------------------------------------------------------
    // 4. GUIDING INSTITUTE CARD
    // -------------------------------------------------------------------------
    private VBox buildGuidingInstituteCard() {
        Label heading = sectionHeading("Guiding Institute");
        heading.setAlignment(Pos.CENTER);
        heading.setMaxWidth(Double.MAX_VALUE);

        StackPane logoFrame = new StackPane();
        logoFrame.setPrefSize(96, 96);
        logoFrame.setMinSize(96, 96);
        logoFrame.setMaxSize(96, 96);
        logoFrame.setAlignment(Pos.CENTER);
        logoFrame.setStyle("-fx-background-color:#0B1320;-fx-background-radius:18;"
                + "-fx-border-color:" + BORDER + ";-fx-border-width:1.4;-fx-border-radius:18;");

        // Core2Web logo only (never fall back to JeevMitra paw logo here)
        Image instImg = loadFirstImage(
                "/images/core2web.png",
                "/images/core2web.jpg",
                "/images/subodh_dada.png",
                "/images/image copy.png");
        if (instImg != null) {
            ImageView iv = new ImageView(instImg);
            iv.setFitWidth(86);
            iv.setFitHeight(86);
            iv.setPreserveRatio(true);
            iv.setSmooth(true);
            Rectangle clip = new Rectangle(86, 86);
            clip.setArcWidth(20);
            clip.setArcHeight(20);
            iv.setClip(clip);
            logoFrame.getChildren().add(iv);
        } else {
            logoFrame.setStyle("-fx-background-color:#0F4C5C;-fx-background-radius:18;"
                    + "-fx-border-color:" + BORDER + ";-fx-border-width:1.4;-fx-border-radius:18;");
            Label fallback = new Label("C2W");
            fallback.setStyle("-fx-font-size:24px;-fx-font-weight:bold;-fx-text-fill:#FFFFFF;");
            logoFrame.getChildren().add(fallback);
        }

        Label instTitle = new Label("Core2web");
        instTitle.setAlignment(Pos.CENTER);
        instTitle.setMaxWidth(Double.MAX_VALUE);
        instTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");

        Label instDesc = new Label(
                "Core2web is an advanced coding institute guiding JeevMitra's developers in real-world, AI-driven project building.");
        instDesc.setWrapText(true);
        instDesc.setMaxWidth(640);
        instDesc.setAlignment(Pos.CENTER);
        instDesc.setStyle("-fx-font-size:13.5px;-fx-text-fill:" + BODY_TEXT
                + ";-fx-text-alignment:center;-fx-line-spacing:3;");

        VBox centeredLogoAndCaption = new VBox(12, logoFrame, instTitle, instDesc);
        centeredLogoAndCaption.setAlignment(Pos.CENTER);
        centeredLogoAndCaption.setMaxWidth(Double.MAX_VALUE);

        VBox card = new VBox(14, heading, centeredLogoAndCaption);
        card.setAlignment(Pos.CENTER);
        card.setPadding(new Insets(24, 26, 26, 26));
        styleCard(card, "#FFFFFF", BORDER);
        return card;
    }

    // -------------------------------------------------------------------------
    // 5. MASTER — SHASHI BAGAL SIR CARD
    // -------------------------------------------------------------------------
    private VBox buildMasterCard() {
        Region topBar = accentBar(DARK_GREEN, 5);

        Label heading = new Label("Master — Shashi Bagal Sir");
        heading.setAlignment(Pos.CENTER);
        heading.setMaxWidth(Double.MAX_VALUE);
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");

        StackPane portrait = buildCircularPortrait(
                PORTRAIT_SIZE,
                "SB",
                "/images/shashi_sir.png",
                "/images/image.png");

        Label bio = new Label(
                "With deep technical insight, patience, and unwavering dedication to student growth, "
                        + "Shashi Bagal Sir has inspired us to think beyond textbooks and engineer practical, "
                        + "impactful software like JeevMitra. His mentorship turned ideas into a working, "
                        + "purpose-driven application.");
        bio.setWrapText(true);
        bio.setMaxWidth(650);
        bio.setAlignment(Pos.CENTER);
        bio.setStyle("-fx-font-size:13.5px;-fx-text-fill:" + BODY_TEXT
                + ";-fx-text-alignment:center;-fx-line-spacing:4;");

        VBox body = new VBox(16, heading, portrait, bio);
        body.setAlignment(Pos.CENTER);
        body.setPadding(new Insets(26, 28, 28, 28));

        VBox card = new VBox(topBar, body);
        styleCard(card, "#FFFFFF", BORDER);
        return card;
    }

    // -------------------------------------------------------------------------
    // 5B. INSTRUCTOR — SACHIN SIR CARD
    // -------------------------------------------------------------------------
    private VBox buildInstructorCard() {
        Region topBar = accentBar(PRIMARY_GREEN, 5);

        Label heading = new Label("Instructor — Sachin Sir");
        heading.setAlignment(Pos.CENTER);
        heading.setMaxWidth(Double.MAX_VALUE);
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");

        StackPane portrait = buildCircularPortrait(
                PORTRAIT_SIZE,
                "SS",
                "/images/sachin_sir.jpg",
                "/images/sachin_sir.png",
                "/images/SACHIN_SIR.jpg",
                "/images/SACHIN_SIR.png");

        Label bio = new Label(
                "Sachin Sir, our dedicated Instructor, provided us with hands-on practical knowledge "
                        + "and real-time project guidance. His mentorship bridged the gap between theory and "
                        + "implementation, empowering us to transform our ideas into an industry-level product "
                        + "through continuous feedback and support.");
        bio.setWrapText(true);
        bio.setMaxWidth(650);
        bio.setAlignment(Pos.CENTER);
        bio.setStyle("-fx-font-size:13.5px;-fx-text-fill:" + BODY_TEXT
                + ";-fx-text-alignment:center;-fx-line-spacing:4;");

        VBox body = new VBox(16, heading, portrait, bio);
        body.setAlignment(Pos.CENTER);
        body.setPadding(new Insets(26, 28, 28, 28));

        VBox card = new VBox(topBar, body);
        styleCard(card, "#FFFFFF", BORDER);
        return card;
    }

    private StackPane buildCircularPortrait(double size, String fallbackInitials, String... resourcePaths) {
        double radius = size / 2.0;

        StackPane frame = new StackPane();
        frame.setPrefSize(size, size);
        frame.setMinSize(size, size);
        frame.setMaxSize(size, size);
        frame.setAlignment(Pos.CENTER);
        frame.setEffect(new DropShadow(16, 0, 5, Color.rgb(16, 84, 63, 0.22)));

        Circle ring = new Circle(radius);
        ring.setFill(Color.TRANSPARENT);
        ring.setStroke(Color.web(PRIMARY_GREEN));
        ring.setStrokeWidth(3);

        Image img = loadFirstImage(resourcePaths);
        if (img != null) {
            ImageView iv = new ImageView(img);
            iv.setFitWidth(size);
            iv.setFitHeight(size);
            iv.setPreserveRatio(true);
            iv.setSmooth(true);
            double iw = img.getWidth();
            double ih = img.getHeight();
            if (iw > 0 && ih > 0) {
                double side = Math.min(iw, ih);
                iv.setViewport(new Rectangle2D((iw - side) / 2.0, (ih - side) / 2.0, side, side));
            }
            // Exact circular clip hides any black outer corners cleanly
            iv.setClip(new Circle(radius, radius, radius));
            frame.getChildren().addAll(iv, ring);
        } else {
            Circle bg = new Circle(radius, Color.web(DARK_GREEN));
            bg.setStroke(Color.web(PRIMARY_GREEN));
            bg.setStrokeWidth(3);
            Label initials = new Label(fallbackInitials);
            initials.setStyle("-fx-font-size:36px;-fx-font-weight:bold;-fx-text-fill:#FFFFFF;");
            frame.getChildren().addAll(bg, initials);
        }

        attachHoverScale(frame, 1.03);
        return frame;
    }

    // -------------------------------------------------------------------------
    // 6. OUR MENTORS CARD
    // -------------------------------------------------------------------------
    private VBox buildMentorsCard() {
        Label heading = sectionHeading("Our Mentors");
        heading.setAlignment(Pos.CENTER);
        heading.setMaxWidth(Double.MAX_VALUE);

        Label sub = sectionSubtitle("Thank you for guiding every step with clarity and encouragement.");
        sub.setAlignment(Pos.CENTER);
        sub.setMaxWidth(Double.MAX_VALUE);

        StackPane subodhPhoto = buildCircularPortrait(
                100,
                "SD",
                "/images/subodh_dada.jpg",
                "/images/image.png",
                "/images/SUBODH_DADA.jpg");

        Label subodhChip = createMentorPill("Subodh Dada");
        VBox featuredMentor = new VBox(12, subodhPhoto, subodhChip);
        featuredMentor.setAlignment(Pos.CENTER);

        HBox otherMentors = new HBox(14,
                createMentorPill("Tejas Dada"),
                createMentorPill("Sarthak Dada"));
        otherMentors.setAlignment(Pos.CENTER);

        VBox card = new VBox(18, new VBox(4, heading, sub), featuredMentor, otherMentors);
        card.setAlignment(Pos.CENTER);
        card.setPadding(new Insets(24, 26, 28, 26));
        styleCard(card, "#FFFFFF", BORDER);
        return card;
    }

    private Label createMentorPill(String name) {
        Label chip = new Label(name);
        chip.setAlignment(Pos.CENTER);
        chip.setPrefSize(175, 46);
        chip.setMinSize(175, 46);
        chip.setMaxSize(175, 46);
        chip.setStyle("-fx-background-color:" + SOFT_MINT + ";-fx-text-fill:" + DARK_GREEN
                + ";-fx-border-color:#9FD3BA;-fx-border-width:1.3;"
                + "-fx-font-size:14px;-fx-font-weight:bold;"
                + "-fx-background-radius:999;-fx-border-radius:999;");
        chip.setEffect(new DropShadow(8, 0, 2, Color.rgb(16, 84, 63, 0.08)));
        attachHoverScale(chip, 1.03);
        return chip;
    }

    // -------------------------------------------------------------------------
    // 7. TEAM MEMBERS CARD (Balanced 2x2 Grid — Exact Same Box Dimensions)
    // -------------------------------------------------------------------------
    private VBox buildTeamMembersCard() {
        Label heading = sectionHeading("Team Members");
        heading.setAlignment(Pos.CENTER);
        heading.setMaxWidth(Double.MAX_VALUE);

        Label sub = sectionSubtitle("The students behind JeevMitra's design, development, and care vision.");
        sub.setAlignment(Pos.CENTER);
        sub.setMaxWidth(Double.MAX_VALUE);

        String[] members = {
                "Mayur Gaikwad",
                "Aditya Pawar",
                "Mohit Gore",
                "Saurabh Latake"
        };

        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(14);
        grid.setAlignment(Pos.CENTER);

        for (int i = 0; i < members.length; i++) {
            Label tile = memberCard(members[i]);
            grid.add(tile, i % 2, i / 2);
        }

        VBox card = new VBox(16, new VBox(4, heading, sub), grid);
        card.setAlignment(Pos.CENTER);
        card.setPadding(new Insets(24, 26, 28, 26));
        styleCard(card, "#FFFFFF", BORDER);
        return card;
    }

    private Label memberCard(String name) {
        Label tile = new Label(name);
        tile.setAlignment(Pos.CENTER);
        tile.setPrefSize(175, 46);
        tile.setMinSize(175, 46);
        tile.setMaxSize(175, 46);
        tile.setStyle("-fx-background-color:" + SOFT_MINT + ";-fx-text-fill:" + DARK_GREEN
                + ";-fx-border-color:" + BORDER + ";-fx-border-width:1.2;"
                + "-fx-font-size:14px;-fx-font-weight:bold;"
                + "-fx-background-radius:12;-fx-border-radius:12;");
        tile.setEffect(new DropShadow(8, 0, 2, Color.rgb(16, 84, 63, 0.08)));
        attachHoverScale(tile, 1.022);
        return tile;
    }

    // -------------------------------------------------------------------------
    // 8. CONTACT US CARD
    // -------------------------------------------------------------------------
    private VBox buildContactCard() {
        Label heading = sectionHeading("Contact Us");
        heading.setAlignment(Pos.CENTER);
        heading.setMaxWidth(Double.MAX_VALUE);

        Label email = new Label("support@jeevmitra.com");
        email.setAlignment(Pos.CENTER);
        email.setStyle("-fx-background-color:#FFFFFF;-fx-text-fill:" + PRIMARY_GREEN
                + ";-fx-border-color:" + BORDER + ";-fx-border-width:1.2;"
                + "-fx-font-size:13.5px;-fx-font-weight:bold;-fx-padding:8 20;"
                + "-fx-background-radius:999;-fx-border-radius:999;");

        Label footer = new Label("Together for a kinder world");
        footer.setAlignment(Pos.CENTER);
        footer.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:" + MUTED_TEXT + ";");

        VBox card = new VBox(12, heading, email, footer);
        card.setAlignment(Pos.CENTER);
        card.setPadding(new Insets(24, 26, 26, 26));
        styleCard(card, SOFT_MINT, "#C5E3D5");
        return card;
    }

    // -------------------------------------------------------------------------
    // HELPERS
    // -------------------------------------------------------------------------
    private static Label sectionHeading(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");
        return l;
    }

    private static Label sectionSubtitle(String text) {
        Label l = new Label(text);
        l.setWrapText(true);
        l.setStyle("-fx-font-size:13px;-fx-text-fill:" + MUTED_TEXT + ";");
        return l;
    }

    private static Region accentBar(String colorHex, double height) {
        Region bar = new Region();
        bar.setPrefHeight(height);
        bar.setMinHeight(height);
        bar.setMaxHeight(height);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setStyle("-fx-background-color:" + colorHex + ";-fx-background-radius:16 16 0 0;");
        return bar;
    }

    private static void styleCard(VBox card, String bgHex, String borderHex) {
        card.setMaxWidth(Double.MAX_VALUE);
        card.setStyle("-fx-background-color:" + bgHex + ";-fx-background-radius:16;"
                + "-fx-border-color:" + borderHex + ";-fx-border-width:1.1;-fx-border-radius:16;");
        card.setEffect(new DropShadow(14, 0, 4, Color.rgb(16, 84, 63, 0.08)));
    }

    private static void attachHoverScale(Node node, double scale) {
        node.addEventHandler(MouseEvent.MOUSE_ENTERED, e -> {
            ScaleTransition st = new ScaleTransition(Duration.millis(120), node);
            st.setToX(scale);
            st.setToY(scale);
            st.play();
        });
        node.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            ScaleTransition st = new ScaleTransition(Duration.millis(120), node);
            st.setToX(1.0);
            st.setToY(1.0);
            st.play();
        });
    }

    private Image loadFirstImage(String... resourcePaths) {
        for (String path : resourcePaths) {
            try (InputStream is = getClass().getResourceAsStream(path)) {
                if (is != null) {
                    Image img = new Image(is);
                    if (!img.isError())
                        return img;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }
}
