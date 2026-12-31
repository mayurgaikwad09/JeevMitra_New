package com.techyuva.view.User;

import com.techyuva.Services.SessionManager;
import com.techyuva.controller.usercontroller.UserController;
import com.techyuva.model.UserProfile;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Text;

/**
 * Sidebar ithe EKDA banvla ahe.
 * Konatya pan page madhe:  Sidebar.create("Book Appointment")
 * "active" mhanje je page ughadle ahe, tyacha menu green highlight hoto.
 */
public class Sidebar {

    private static Image cachedDefaultAvatar;

    // ---------- SIDEBAR BANVA ----------
    public static VBox create(String active) {

        // ---------- LOGO ----------
        Text tLogo = new Text("JeevMitra");
        tLogo.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        tLogo.setFill(Color.WHITE);

        HBox hbLogo = new HBox(tLogo);
        hbLogo.setAlignment(Pos.CENTER_LEFT);
        hbLogo.setPadding(new Insets(0, 0, 0, 12));

        // ---------- USER (photo + naav) ----------
        UserProfile activeProfile = SessionManager.getInstance().getCurrentProfile();
        String avatarUrl = activeProfile != null ? activeProfile.getProfileImageUrl() : null;
        Image userAvatarImg = SessionManager.getInstance().getOrLoadProfileImage(
                avatarUrl, 44, 44, Sidebar::getDefaultUserAvatar);
        ImageView ivUser = new ImageView(userAvatarImg);
        ivUser.setFitHeight(44);
        ivUser.setFitWidth(44);
        ivUser.setClip(new Circle(22, 22, 22));

        String resolvedName = activeProfile != null && activeProfile.getDisplayName() != null
                && !activeProfile.getDisplayName().isBlank()
                ? activeProfile.getDisplayName()
                : (Home.currentUser != null && !Home.currentUser.isBlank() ? Home.currentUser : "User");
        Text tUserName = new Text(resolvedName);   // login kelelya user cha naav
        tUserName.setStyle("-fx-font-size:14px;-fx-font-weight:bold;");
        tUserName.setFill(Color.WHITE);

        Text tUserRole = new Text("User");
        tUserRole.setStyle("-fx-font-size:12px;");
        tUserRole.setFill(Color.web("#b7d9c9"));

        VBox vbUserText = new VBox(2, tUserName, tUserRole);

        HBox hbUser = new HBox(12, ivUser, vbUserText);
        hbUser.setAlignment(Pos.CENTER_LEFT);
        hbUser.setPadding(new Insets(10, 0, 10, 0));

        // ---------- MENU (naav, icon cha naav) ----------
        // navin menu pahije tr ithe ek oli add kara, ani khali open() madhe ek case
        String[][] menu = {
            {"Dashboard",         "dashboard"},
            {"AI Health Scan",    "health"},
            {"Book Appointment",  "calendar"},
            {"Report Rescue",     "warning"},
            {"Adoption",          "home"},
            {"Lost & Found",      "location"},
            {"Marketplace",       "cart"},
            {"Feeding Reminders", "bell"},
            {"Profile",           "person"},
            {"About Us",          "heart"}
        };

        VBox vbMenu = new VBox(3);
        for (String[] item : menu) {
            boolean isActive = item[0].equals(active);
            vbMenu.getChildren().add(menuItem(item[0], item[1], isActive));
        }

        // Scrollable middle navigation menu so Logout stays pinned at bottom on scaled screens
        ScrollPane menuScroll = new ScrollPane(vbMenu);
        menuScroll.setFitToWidth(true);
        menuScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        menuScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        menuScroll.setStyle("-fx-background:transparent;-fx-background-color:transparent;-fx-border-color:transparent;-fx-padding:0;");
        makeVerticalScrollBarSlim(menuScroll);
        VBox.setVgrow(menuScroll, Priority.ALWAYS);

        // ---------- LOGOUT (pinned outside ScrollPane, always visible) ----------
        HBox hbLogout = menuItem("Logout", "logout", false);

        // ---------- SIDEBAR ----------
        VBox sidebar = new VBox(8, hbLogo, hbUser, menuScroll, hbLogout);
        sidebar.setPrefWidth(240);
        sidebar.setMinWidth(240);
        sidebar.setMaxWidth(240);
        sidebar.setStyle(
            "-fx-background-color:linear-gradient(to bottom, #145a41, #0b3d2c);" +
            "-fx-padding:16px 12px 14px 12px;"
        );
        return sidebar;
    }

    // ---------- EK MENU OLI ----------
    private static HBox menuItem(String text, String iconName, boolean active) {
        ImageView iv = new ImageView(loadImage("/assets/icons/white/" + iconName + ".png"));
        iv.setFitHeight(20);
        iv.setFitWidth(20);

        Text t = new Text(text);
        t.setStyle("-fx-font-size:15px;");
        t.setFill(Color.WHITE);

        HBox hb = new HBox(12, iv, t);
        hb.setAlignment(Pos.CENTER_LEFT);
        hb.setPadding(new Insets(8, 12, 8, 12));
        hb.setMaxWidth(Double.MAX_VALUE);

        if (active) {
            hb.setStyle("-fx-background-color:#2f8f69;-fx-background-radius:10px;-fx-cursor:hand;");
        } else {
            hb.setStyle("-fx-cursor:hand;");
        }

        // click kele ki page ughadto
        hb.setOnMouseClicked(e -> open(text));
        return hb;
    }

    // ---------- CLICK KELYAVAR KUTHE JAYCHA ----------
    private static void open(String page) {
        Runnable back = Home.backtoHome;     // dashboard var parat yenyasathi

        switch (page) {
            case "Dashboard":
                if (Home.backtoHome != null) {
                    Home.backtoHome.run();
                } else if (Home.primaryStage != null && Home.homeScene != null) {
                    Home.primaryStage.setScene(Home.homeScene);
                }
                break;
            case "AI Health Scan":
                Home.primaryStage.setScene(new HealthScanPage().getHealthScanScene(back));
                break;
            case "Book Appointment":
                Home.primaryStage.setScene(new AppointmentPage().getAppointmentScene(back));
                break;
            case "Report Rescue":
                Home.primaryStage.setScene(new RescuePage().getRescueScene(back));
                break;
            case "Adoption":
                Home.primaryStage.setScene(new AdoptionPage().getAdoptionScene(back));
                break;
            case "Lost & Found":
                Home.primaryStage.setScene(new LostFoundPage().getLostFoundScene(back));
                break;
            case "Marketplace":
                Home.primaryStage.setScene(new MarketplacePage().getMarketplaceScene(back));
                break;
            case "Feeding Reminders":
                Home.primaryStage.setScene(new ReminderPage().getReminderScene(back));
                break;
            case "Profile":
                Home.primaryStage.setScene(new ProfilePage().getProfileScene(back));
                break;
            case "About Us":
                Home.primaryStage.setScene(new AboutUsPage().getAboutUsScene(back));
                break;
            case "Logout":
                UserController.logoutToLogin();
                break;
        }
    }

    /** Returns the cached default local user avatar image (loaded once). */
    public static Image getDefaultUserAvatar() {
        if (cachedDefaultAvatar == null || cachedDefaultAvatar.isError()) {
            cachedDefaultAvatar = loadImage("/assets/img/user.png");
        }
        return cachedDefaultAvatar;
    }

    /**
     * Makes only the vertical ScrollBar of the given ScrollPane ultra-slim (4px) using native
     * JavaFX sizing and rounded thumb/track without altering horizontal scrollbars or theme.
     */
    public static void makeVerticalScrollBarSlim(ScrollPane scrollPane) {
        if (scrollPane == null) return;
        Runnable apply = () -> {
            for (Node node : scrollPane.lookupAll(".scroll-bar")) {
                if (node instanceof ScrollBar bar && bar.getOrientation() == Orientation.VERTICAL) {
                    bar.setPrefWidth(4);
                    bar.setMinWidth(4);
                    bar.setMaxWidth(4);
                    Node thumb = bar.lookup(".thumb");
                    if (thumb != null) {
                        thumb.setStyle("-fx-background-radius:10px;-fx-background-insets:0;");
                    }
                    Node track = bar.lookup(".track");
                    if (track != null) {
                        track.setStyle("-fx-background-radius:10px;-fx-background-color:transparent;");
                    }
                }
            }
        };
        scrollPane.skinProperty().addListener((obs, oldSkin, newSkin) -> Platform.runLater(apply));
        Platform.runLater(apply);
    }

    // image sapadli nahi tr crash honar nahi, console madhe message yeil
    public static Image loadImage(String resourcePath) {
        java.net.URL resource = Sidebar.class.getResource(resourcePath);
        if (resource == null) {
            System.err.println("Image sapadli nahi: " + resourcePath);
            return new WritableImage(1, 1);
        }
        return new Image(resource.toExternalForm());
    }
}





