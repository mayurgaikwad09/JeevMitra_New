package com.techyuva.view.Admin;

import javafx.animation.ScaleTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/**
 * Shared pure-JavaFX styling helpers for the JeevMitra Admin Panel pages:
 * Admin Dashboard, Users, Veterinarians, and Appointment Management.
 */
final class AdminUiStyle {

    static final String DEEP_TEAL = "#0F4C5C";
    static final String SLATE_BLUE = "#1B4965";
    static final String PRIMARY_TEAL = "#0F766E";
    static final String ACCENT_BLUE = "#2563EB";
    static final String LIGHT_BG = "#F4F7FA";
    static final String WHITE = "#FFFFFF";
    static final String BORDER = "#E2E8F0";
    static final String DARK_TEXT = "#243447";
    static final String MUTED_TEXT = "#64748B";
    static final String SUCCESS_GREEN = "#16A34A";
    static final String WARNING_AMBER = "#F59E0B";
    static final String ERROR_CORAL = "#E76F51";
    static final String LIGHT_MINT = "#F0FDFA";

    private AdminUiStyle() {}

    static VBox statCard(String titleText, Label valueLabel, String accentHex, Runnable onClick) {
        Region bar = new Region();
        bar.setPrefHeight(4);
        bar.setMinHeight(4);
        bar.setMaxHeight(4);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setStyle("-fx-background-color:" + accentHex + ";-fx-background-radius:14 14 0 0;");

        Label title = new Label(titleText);
        title.setWrapText(true);
        title.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:" + MUTED_TEXT + ";");

        valueLabel.setStyle("-fx-font-size:28px;-fx-font-weight:bold;-fx-text-fill:" + DARK_TEXT + ";");

        VBox body = new VBox(6, title, valueLabel);
        body.setPadding(new Insets(14, 18, 16, 18));
        body.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(bar, body);
        card.setMinWidth(0);
        card.setPrefHeight(106);
        card.setMinHeight(106);
        card.setMaxWidth(Double.MAX_VALUE);
        String cursor = onClick != null ? "-fx-cursor:hand;" : "";
        card.setStyle("-fx-background-color:" + WHITE + ";-fx-border-color:" + BORDER
                + ";-fx-border-width:1.1;-fx-border-radius:14;-fx-background-radius:14;" + cursor);
        DropShadow normal = new DropShadow(12, 0, 3, Color.rgb(15, 76, 92, 0.08));
        DropShadow hover = new DropShadow(18, 0, 6, Color.rgb(15, 76, 92, 0.16));
        card.setEffect(normal);
        card.addEventHandler(MouseEvent.MOUSE_ENTERED, e -> card.setEffect(hover));
        card.addEventHandler(MouseEvent.MOUSE_EXITED, e -> card.setEffect(normal));
        attachHoverScale(card, 1.022);
        if (onClick != null) {
            card.setOnMouseClicked(e -> onClick.run());
        }
        return card;
    }

    static void styleWhiteCard(Region card) {
        card.setStyle("-fx-background-color:" + WHITE + ";-fx-background-radius:14;"
                + "-fx-border-color:" + BORDER + ";-fx-border-width:1.1;-fx-border-radius:14;");
        card.setEffect(new DropShadow(14, 0, 4, Color.rgb(15, 76, 92, 0.07)));
    }

    static void stylePrimaryButton(Button b, String bgHex, String hoverHex) {
        b.setPrefHeight(38);
        b.setMinWidth(Region.USE_PREF_SIZE);
        String normal = "-fx-background-color:" + bgHex + ";-fx-text-fill:#FFFFFF;"
                + "-fx-font-size:12.5px;-fx-font-weight:bold;-fx-background-radius:9;"
                + "-fx-padding:0 16;-fx-cursor:hand;";
        String hover = "-fx-background-color:" + hoverHex + ";-fx-text-fill:#FFFFFF;"
                + "-fx-font-size:12.5px;-fx-font-weight:bold;-fx-background-radius:9;"
                + "-fx-padding:0 16;-fx-cursor:hand;";
        b.setStyle(normal);
        b.setEffect(new DropShadow(8, 0, 2, Color.rgb(15, 76, 92, 0.18)));
        b.setOnMouseEntered(e -> b.setStyle(hover));
        b.setOnMouseExited(e -> b.setStyle(normal));
        attachHoverScale(b, 1.03);
    }

    static void styleRowButton(Button b, String bgHex) {
        b.setPrefHeight(28);
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setStyle("-fx-background-color:" + bgHex + ";-fx-text-fill:#FFFFFF;"
                + "-fx-font-size:11px;-fx-font-weight:bold;-fx-background-radius:7;"
                + "-fx-padding:0 10;-fx-cursor:hand;");
        attachHoverScale(b, 1.03);
    }

    static void styleSecondaryButton(Button b) {
        b.setPrefHeight(38);
        b.setMinWidth(Region.USE_PREF_SIZE);
        String normal = "-fx-background-color:" + WHITE + ";-fx-text-fill:" + DARK_TEXT + ";"
                + "-fx-border-color:#CBD5E1;-fx-border-width:1.2;-fx-border-radius:9;"
                + "-fx-font-size:12.5px;-fx-font-weight:bold;-fx-background-radius:9;"
                + "-fx-padding:0 16;-fx-cursor:hand;";
        String hover = "-fx-background-color:#F1F5F9;-fx-text-fill:" + DEEP_TEAL + ";"
                + "-fx-border-color:#94A3B8;-fx-border-width:1.2;-fx-border-radius:9;"
                + "-fx-font-size:12.5px;-fx-font-weight:bold;-fx-background-radius:9;"
                + "-fx-padding:0 16;-fx-cursor:hand;";
        b.setStyle(normal);
        b.setEffect(new DropShadow(6, 0, 1, Color.rgb(15, 76, 92, 0.08)));
        b.setOnMouseEntered(e -> b.setStyle(hover));
        b.setOnMouseExited(e -> b.setStyle(normal));
        attachHoverScale(b, 1.03);
    }

    static void styleTabButton(Button b, boolean active, boolean compact) {
        String pad = compact ? "0 14" : "0 18";
        String fontSize = compact ? "12.5px" : "13px";
        b.setPrefHeight(compact ? 36 : 38);
        b.setMinWidth(Region.USE_PREF_SIZE);
        if (active) {
            b.setStyle("-fx-background-color:" + DEEP_TEAL + ";-fx-text-fill:#FFFFFF;"
                    + "-fx-border-color:" + DEEP_TEAL + ";-fx-border-width:1.1;"
                    + "-fx-font-size:" + fontSize + ";-fx-font-weight:bold;-fx-padding:" + pad + ";"
                    + "-fx-background-radius:9;-fx-border-radius:9;-fx-cursor:hand;");
            b.setEffect(new DropShadow(8, 0, 2, Color.rgb(15, 76, 92, 0.22)));
        } else {
            b.setStyle("-fx-background-color:" + WHITE + ";-fx-text-fill:" + DEEP_TEAL + ";"
                    + "-fx-border-color:#CBDCE0;-fx-border-width:1.1;"
                    + "-fx-font-size:" + fontSize + ";-fx-font-weight:bold;-fx-padding:" + pad + ";"
                    + "-fx-background-radius:9;-fx-border-radius:9;-fx-cursor:hand;");
            b.setEffect(null);
        }
    }

    static void styleTabStrip(HBox strip) {
        strip.setAlignment(Pos.CENTER_LEFT);
        strip.setPadding(new Insets(5));
        strip.setMaxWidth(Region.USE_PREF_SIZE);
        strip.setStyle("-fx-background-color:#E6F0F2;-fx-border-color:#CBDCE0;-fx-border-width:1.1;"
                + "-fx-border-radius:12;-fx-background-radius:12;");
        strip.setEffect(new DropShadow(8, 0, 2, Color.rgb(15, 76, 92, 0.08)));
    }

    static void applyRoundedClip(Region node, double arc) {
        Rectangle clip = new Rectangle();
        clip.setArcWidth(arc);
        clip.setArcHeight(arc);
        clip.widthProperty().bind(node.widthProperty());
        clip.heightProperty().bind(node.heightProperty());
        node.setClip(clip);
    }

    static StackPane roundedThumbnail(javafx.scene.image.ImageView iv, double width, double height, double arc) {
        iv.setFitWidth(width);
        iv.setFitHeight(height);
        iv.setPreserveRatio(true);
        StackPane frame = new StackPane(iv);
        frame.setPrefSize(width, height);
        frame.setMinSize(width, height);
        frame.setMaxSize(width, height);
        frame.setStyle("-fx-background-color:#F1F5F9;-fx-background-radius:" + (arc / 2.0) + ";");
        applyRoundedClip(frame, arc);
        return frame;
    }

    static void styleInput(Control ctrl) {
        ctrl.setPrefHeight(38);
        String normal = "-fx-background-color:" + WHITE + ";-fx-border-color:" + BORDER
                + ";-fx-border-width:1.2;-fx-border-radius:9;-fx-background-radius:9;"
                + "-fx-font-size:12.5px;-fx-text-fill:" + DARK_TEXT + ";";
        String focus = "-fx-background-color:" + WHITE + ";-fx-border-color:" + PRIMARY_TEAL
                + ";-fx-border-width:1.5;-fx-border-radius:9;-fx-background-radius:9;"
                + "-fx-font-size:12.5px;-fx-text-fill:" + DARK_TEXT + ";";
        ctrl.setStyle(normal);
        ctrl.focusedProperty().addListener((o, ov, focused) ->
                ctrl.setStyle(focused ? focus : normal));
    }

    static Label pillBadge(String text, String bgHex, String fgHex) {
        Label l = new Label(text);
        l.setAlignment(Pos.CENTER);
        l.setMinWidth(Region.USE_PREF_SIZE);
        l.setStyle("-fx-background-color:" + bgHex + ";-fx-text-fill:" + fgHex + ";"
                + "-fx-font-size:10.5px;-fx-font-weight:bold;-fx-padding:4 11;"
                + "-fx-background-radius:999;");
        return l;
    }

    static void attachHoverScale(Node node, double scale) {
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

    static <T> void installTableDesign(TableView<T> table, double fixedRowHeight) {
        table.setFixedCellSize(fixedRowHeight);
        table.setStyle("-fx-background-color:" + WHITE + ";-fx-border-color:" + BORDER
                + ";-fx-border-width:1.1;-fx-border-radius:12;-fx-background-radius:12;"
                + "-fx-table-cell-border-color:#EEF2F6;-fx-font-size:12.5px;");

        table.setRowFactory(tv -> {
            TableRow<T> row = new TableRow<>() {
                @Override
                protected void updateItem(T item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setStyle("-fx-background-color:transparent;");
                    } else if (isSelected()) {
                        setStyle("-fx-background-color:#DCEEEB;");
                    } else {
                        String bg = getIndex() % 2 == 0 ? "#FFFFFF" : "#F8FAFC";
                        setStyle("-fx-background-color:" + bg + ";");
                    }
                }
            };
            row.setOnMouseEntered(e -> {
                if (!row.isEmpty() && !row.isSelected()) {
                    row.setStyle("-fx-background-color:#ECF5F4;");
                }
            });
            row.setOnMouseExited(e -> {
                if (!row.isEmpty() && !row.isSelected()) {
                    String bg = row.getIndex() % 2 == 0 ? "#FFFFFF" : "#F8FAFC";
                    row.setStyle("-fx-background-color:" + bg + ";");
                }
            });
            return row;
        });

        Runnable applyHeaders = () -> applyHeaderBarStyles(table, DEEP_TEAL);
        table.skinProperty().addListener((o, ov, nv) -> Platform.runLater(applyHeaders));
        table.sceneProperty().addListener((o, ov, nv) -> {
            if (nv != null) Platform.runLater(applyHeaders);
        });
        table.widthProperty().addListener((o, ov, nv) -> Platform.runLater(applyHeaders));
        Platform.runLater(applyHeaders);
    }

    static void applyHeaderBarStyles(TableView<?> table, String bgHex) {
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
                    + divider + "-fx-padding:11 10 11 10;");
            for (Node lbl : header.lookupAll(".label")) {
                lbl.setStyle("-fx-text-fill:#FFFFFF;-fx-font-weight:bold;"
                        + "-fx-font-size:12.5px;-fx-alignment:CENTER_LEFT;");
            }
        }
    }
}
