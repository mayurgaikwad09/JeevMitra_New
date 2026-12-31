package com.techyuva.view.Login;

import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Screen;
import javafx.stage.Stage;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Centralized single-Stage, single-Scene navigation manager for JeevMitra.
 * Swaps root views inside one persistent Scene so window dimensions, position,
 * and maximized state never change or clip during forward/backward navigation.
 */
public final class NavigationManager {

    private static Stage primaryStage;
    private static Scene appScene;
    private static StackPane rootContainer;
    private static final Deque<Parent> history = new ArrayDeque<>();
    private static Parent currentRoot;

    private NavigationManager() {
        // Utility class
    }

    /**
     * Dynamically sizes a Stage to the primary screen's visual bounds (above the Windows taskbar)
     * and maximizes it so no content is cut off under 125%–150% laptop display scaling.
     */
    public static void fitStageToScreen(Stage stage) {
        if (stage == null) {
            return;
        }
        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        stage.setMinWidth(Math.min(860, bounds.getWidth()));
        stage.setMinHeight(Math.min(540, bounds.getHeight()));
        stage.setX(bounds.getMinX());
        stage.setY(bounds.getMinY());
        stage.setWidth(bounds.getWidth());
        stage.setHeight(bounds.getHeight());
        stage.setMaximized(true);
    }

    /**
     * Creates a Scene dynamically sized to the primary screen's visual bounds.
     */
    public static Scene createSizedScene(Parent root) {
        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        return new Scene(root, bounds.getWidth(), bounds.getHeight());
    }

    /**
     * Wraps a root layout node in a responsive ScrollPane (fitToWidth + fitToHeight)
     * with a matching clean background so tall login/dashboard pages never clip.
     */
    public static javafx.scene.control.ScrollPane wrapResponsiveScroll(javafx.scene.Node content, String bgStyle) {
        javafx.scene.control.ScrollPane sp = new javafx.scene.control.ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setFitToHeight(true);
        sp.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        sp.setVbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sp.setStyle("-fx-background:" + bgStyle + ";-fx-background-color:" + bgStyle + ";-fx-border-color:transparent;-fx-padding:0;");
        return sp;
    }

    /**
     * Attaches the application's sole primary Stage and initializes the single Scene.
     */
    public static void setStage(Stage stage) {
        primaryStage = stage;
        if (rootContainer == null) {
            rootContainer = new StackPane();
            rootContainer.setMinSize(0, 0);
            rootContainer.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        }
        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        if (appScene == null) {
            appScene = new Scene(rootContainer, bounds.getWidth(), bounds.getHeight());
        }
        if (primaryStage.getScene() != appScene) {
            primaryStage.setScene(appScene);
        }
        fitStageToScreen(primaryStage);
    }

    /**
     * Initializes the primary Stage with an initial root view and shows it maximized.
     */
    public static void initialize(Stage stage, Parent initialRoot, String title) {
        history.clear();
        setStage(stage);
        stage.setTitle(title);
        displayRoot(initialRoot);
        fitStageToScreen(stage);
        if (!stage.isShowing()) {
            stage.show();
        }
    }

    /**
     * Navigates forward to a Parent view while preserving Stage size and state.
     */
    public static void navigateTo(Parent nextRoot) {
        if (nextRoot == null) {
            return;
        }
        ensureInitialized();
        if (currentRoot != null && currentRoot != nextRoot) {
            history.push(currentRoot);
        }
        displayRoot(nextRoot);
    }

    /**
     * Extracts the root Parent from a Scene built by existing pages and displays it
     * inside the single persistent Scene (never calling stage.setScene).
     */
    public static void navigateTo(Scene scene) {
        if (scene == null || scene.getRoot() == null) {
            return;
        }
        Parent extracted = detachRoot(scene);
        navigateTo(extracted);
    }

    /**
     * Returns to the previous view in the history stack without altering Stage dimensions.
     */
    public static void goBack() {
        ensureInitialized();
        if (history.isEmpty()) {
            return;
        }
        Parent previous = history.pop();
        displayRoot(previous);
    }

    /**
     * Clears navigation history and displays the given root view (e.g., returning to Choose Login).
     */
    public static void resetTo(Parent root) {
        if (root == null) {
            return;
        }
        ensureInitialized();
        history.clear();
        displayRoot(root);
    }

    /**
     * Displays the given Scene's root inside the single persistent Scene.
     */
    public static void resetTo(Scene scene) {
        if (scene == null || scene.getRoot() == null) {
            return;
        }
        resetTo(detachRoot(scene));
    }

    public static Stage getStage() {
        return primaryStage;
    }

    public static Scene getScene() {
        return appScene;
    }

    public static Parent getCurrentRoot() {
        return currentRoot;
    }

    public static int getHistorySize() {
        return history.size();
    }

    private static Parent detachRoot(Scene scene) {
        if (scene == appScene) {
            return currentRoot;
        }
        Parent extracted = scene.getRoot();
        // Detach from the temporary wrapper Scene so it can attach cleanly to appScene
        scene.setRoot(new Region());
        return extracted;
    }

    private static void displayRoot(Parent target) {
        boolean wasMaximized = primaryStage != null && primaryStage.isMaximized();
        if (target instanceof Region region) {
            region.setMinSize(0, 0);
            region.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            region.prefWidthProperty().unbind();
            region.prefHeightProperty().unbind();
            region.prefWidthProperty().bind(rootContainer.widthProperty());
            region.prefHeightProperty().bind(rootContainer.heightProperty());
        }
        currentRoot = target;
        rootContainer.getChildren().setAll(target);
        rootContainer.applyCss();
        rootContainer.layout();
        if (primaryStage != null && primaryStage.isShowing() && wasMaximized && !primaryStage.isMaximized()) {
            primaryStage.setMaximized(true);
        }
    }

    private static void ensureInitialized() {
        if (primaryStage == null || appScene == null || rootContainer == null) {
            throw new IllegalStateException(
                    "NavigationManager has not been initialized. Call NavigationManager.setStage(stage) first.");
        }
    }
}
