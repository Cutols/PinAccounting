package ua.ternopil.pinaccounting.pinaccounting.ui;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.transform.Scale;

/** Resizes the unscaled layout inversely to the visual scale to keep the viewport filled. */
public final class ZoomPane extends Pane {
    public static final double MIN_ZOOM = 0.60;
    public static final double MAX_ZOOM = 1.30;

    private final Region rootPane;
    private final DoubleProperty zoomFactor = new SimpleDoubleProperty(1.0);
    private final Scale scale = new Scale(1.0, 1.0, 0.0, 0.0);

    public ZoomPane(Region rootPane) {
        this.rootPane = rootPane;
        rootPane.setManaged(false);
        rootPane.setMinSize(0, 0);
        rootPane.prefWidthProperty().bind(widthProperty().divide(zoomFactor));
        rootPane.prefHeightProperty().bind(heightProperty().divide(zoomFactor));
        rootPane.getTransforms().add(scale);
        getChildren().add(rootPane);

        zoomFactor.addListener((observable, previous, current) -> {
            scale.setX(current.doubleValue());
            scale.setY(current.doubleValue());
            requestLayout();
        });
    }

    public double getZoomFactor() {
        return zoomFactor.get();
    }

    public void setZoomFactor(double factor) {
        double bounded = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, factor));
        zoomFactor.set(Math.round(bounded * 100.0) / 100.0);
    }

    @Override
    protected void layoutChildren() {
        double factor = getZoomFactor();
        rootPane.resizeRelocate(0, 0, getWidth() / factor, getHeight() / factor);
    }
}
