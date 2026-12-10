package ua.ternopil.pinaccounting.pinaccounting.ui;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Keeps JavaFX rendering at native resolution and scales the stylesheet's pixel metrics. */
public final class ZoomPane extends Pane {
    public static final double MIN_ZOOM = 0.60;
    public static final double MAX_ZOOM = 1.30;

    private static final String STYLESHEET_RESOURCE =
            "/ua/ternopil/pinaccounting/pinaccounting/styles.css";
    private static final Pattern BORDER_WIDTH = Pattern.compile("(?im)(-fx-border-width\\s*:\\s*)([^;]+)(;)");
    private static final Pattern PIXEL_VALUE = Pattern.compile("(?<![\\w.])(-?\\d+(?:\\.\\d+)?)px\\b");
    private static final java.util.Map<Integer, String> stylesheets = new java.util.HashMap<>();

    private final Region rootPane;
    private final DoubleProperty zoomFactor = new SimpleDoubleProperty(1.0);
    private String attachedScaledStylesheet;

    public ZoomPane(Region rootPane) {
        this.rootPane = rootPane;
        rootPane.setManaged(false);
        rootPane.setMinSize(0, 0);
        rootPane.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        rootPane.prefWidthProperty().bind(widthProperty());
        rootPane.prefHeightProperty().bind(heightProperty());
        getChildren().add(rootPane);
        setSnapToPixel(true);
        setCache(false);
    }

    public double getZoomFactor() {
        return zoomFactor.get();
    }

    public void setZoomFactor(double factor) {
        double bounded = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, factor));
        zoomFactor.set(Math.round(bounded * 100.0) / 100.0);
        applyZoomStyles();
    }

    /** Returns a cached, proportionally sized copy of the app stylesheet for popup windows. */
    public static String scaledStylesheetUrl(double factor) {
        URL source = ZoomPane.class.getResource(STYLESHEET_RESOURCE);
        if (source == null) return "";
        try {
            int percent = (int) Math.round(Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, factor)) * 100);
            String cached = stylesheets.get(percent);
            if (cached != null) return cached;
            Path directory = Path.of(System.getProperty("java.io.tmpdir"), "pinaccounting-ui");
            Files.createDirectories(directory);
            Path scaledFile = directory.resolve("styles-" + percent + ".css");
            String css;
            try (InputStream input = source.openStream()) {
                css = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
            String scaledCss = scaleStylesheet(css, percent / 100.0);
            if (Files.notExists(scaledFile)
                    || !Files.readString(scaledFile, StandardCharsets.UTF_8).equals(scaledCss)) {
                Files.writeString(scaledFile, scaledCss, StandardCharsets.UTF_8);
            }
            String url = scaledFile.toUri().toString();
            stylesheets.put(percent, url);
            return url;
        } catch (IOException | RuntimeException exception) {
            return source.toExternalForm();
        }
    }

    public void refreshRenderingHints() {
        configureRendering(rootPane);
    }

    public static void applyRenderingHints(Node node) {
        configureRendering(node);
    }

    private void applyZoomStyles() {
        rootPane.setStyle("-fx-font-size: "
                + String.format(Locale.US, "%.2fpx;", 14.0 * getZoomFactor()));

        Scene scene = getScene();
        if (scene == null) return;
        URL source = ZoomPane.class.getResource(STYLESHEET_RESOURCE);
        if (source == null) return;
        String baseUrl = source.toExternalForm();
        if (!scene.getStylesheets().contains(baseUrl)) scene.getStylesheets().add(baseUrl);
        String nextScaled = scaledStylesheetUrl(getZoomFactor());
        if (attachedScaledStylesheet != null && !attachedScaledStylesheet.equals(nextScaled)) {
            scene.getStylesheets().remove(attachedScaledStylesheet);
        }
        if (!nextScaled.isBlank() && !scene.getStylesheets().contains(nextScaled)) {
            scene.getStylesheets().add(nextScaled);
        }
        attachedScaledStylesheet = nextScaled;
        requestLayout();
    }

    private static void configureRendering(Node node) {
        node.setCache(false);
        if (node instanceof Region region) region.setSnapToPixel(true);
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) configureRendering(child);
        }
    }

    private static String scaleStylesheet(String css, double factor) {
        Matcher borderMatcher = BORDER_WIDTH.matcher(css);
        StringBuilder result = new StringBuilder();
        int lastIndex = 0;
        while (borderMatcher.find()) {
            result.append(scalePixelValues(css.substring(lastIndex, borderMatcher.start()), factor));
            result.append(borderMatcher.group());
            lastIndex = borderMatcher.end();
        }
        result.append(scalePixelValues(css.substring(lastIndex), factor));
        return result.toString();
    }

    private static String scalePixelValues(String css, double factor) {
        Matcher pixelMatcher = PIXEL_VALUE.matcher(css);
        StringBuffer scaled = new StringBuffer(css.length());
        while (pixelMatcher.find()) {
            long pixels = Math.round(Double.parseDouble(pixelMatcher.group(1)) * factor);
            pixelMatcher.appendReplacement(scaled, Matcher.quoteReplacement(pixels + "px"));
        }
        pixelMatcher.appendTail(scaled);
        return scaled.toString();
    }

    @Override
    protected void layoutChildren() {
        rootPane.resizeRelocate(0, 0, getWidth(), getHeight());
    }
}
