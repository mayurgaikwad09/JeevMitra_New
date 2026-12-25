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
     * Attaches the application's sole primary Stage and initializes the single Scene.
     */
    public static void setStage(Stage stage) {
        primaryStage = stage;
        if (rootContainer == null) {
            rootContainer = new StackPane();
            rootContainer.setMinSize(0, 0);
            rootContainer.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        }
        if (appScene == null) {
            Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
            double initialW = Math.min(1440, bounds.getWidth());
            double initialH = Math.min(860, bounds.getHeight());
            appScene = new Scene(rootContainer, initialW, initialH);
        }
        if (primaryStage.getScene() != appScene) {
            primaryStage.setScene(appScene);
        }
        primaryStage.setMinWidth(960);
        primaryStage.setMinHeight(600);
    }

    /**
     * Initializes the primary Stage with an initial root view and shows it maximized.
     */
    public static void initialize(Stage stage, Parent initialRoot, String title) {
        history.clear();
        setStage(stage);
        stage.setTitle(title);
        displayRoot(initialRoot);
        if (!stage.isShowing()) {
            stage.setMaximized(true);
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
