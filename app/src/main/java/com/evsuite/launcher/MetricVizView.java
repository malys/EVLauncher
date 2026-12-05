package com.evsuite.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

/**
 * The graphic half of a metric card: an arc gauge or a live chart, drawn straight on the
 * canvas. No chart library — two shapes do not justify a dependency on the home screen, and
 * every object used to draw is allocated once, so a refresh tick allocates nothing.
 */
public class MetricVizView extends View {
    /** The arc leaves a quarter open at the bottom, where the caption sits. */
    private static final float ARC_START = 135f;
    private static final float ARC_SWEEP = 270f;

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint area = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Path linePath = new Path();
    private final Path areaPath = new Path();
    private final float[] samples = new float[MetricHistory.CAPACITY];

    private final int accent;
    private final int warn;
    private final int error;

    private int style = Metric.Style.NUMBER;
    private float fraction = Float.NaN;
    private int alarm;
    private int count;
    private int shadedHeight = -1;

    public MetricVizView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        accent = ContextCompat.getColor(context, R.color.ev_accent);
        warn = ContextCompat.getColor(context, R.color.ev_warn);
        error = ContextCompat.getColor(context, R.color.ev_error);
        int outline = ContextCompat.getColor(context, R.color.ev_outline);

        for (Paint p : new Paint[]{track, arc, line}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }
        track.setColor(outline);
        track.setAlpha(90);
        line.setColor(accent);
        dot.setColor(accent);
        area.setStyle(Paint.Style.FILL);
    }

    /** A gauge filled to {@code fraction} (0..1); NaN draws the empty track only. */
    public void showGauge(float fraction, int alarm) {
        this.style = Metric.Style.GAUGE;
        this.fraction = fraction;
        this.alarm = alarm;
        invalidate();
    }

    /** The metric's recent history as a line. */
    public void showChart(MetricHistory history) {
        this.style = Metric.Style.CHART;
        this.count = history.copyTo(samples);
        invalidate();
    }

    /** Diameter of the gauge's inner circle, where the value has to fit; 0 before layout. */
    public int gaugeInnerWidth() {
        float side = Math.min(getWidth(), getHeight());
        return (int) (side * 0.74f);
    }

    public void clear() {
        style = Metric.Style.NUMBER;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (style == Metric.Style.GAUGE) {
            drawGauge(canvas);
        } else if (style == Metric.Style.CHART) {
            drawChart(canvas);
        }
    }

    private void drawGauge(Canvas canvas) {
        float side = Math.min(getWidth(), getHeight());
        if (side <= 0) {
            return;
        }
        float stroke = Math.max(6f, side * 0.08f);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = (side - stroke) / 2f;
        oval.set(cx - r, cy - r, cx + r, cy + r);
        track.setStrokeWidth(stroke);
        arc.setStrokeWidth(stroke);
        canvas.drawArc(oval, ARC_START, ARC_SWEEP, false, track);
        if (Float.isNaN(fraction)) {
            return;
        }
        float f = Math.max(0f, Math.min(1f, fraction));
        arc.setColor(colourFor(f));
        // A sliver, not nothing, at zero: an empty arc would read as "no reading".
        canvas.drawArc(oval, ARC_START, Math.max(1f, ARC_SWEEP * f), false, arc);
    }

    /** Accent, unless the bad end of this metric is near: warn, then error. */
    private int colourFor(float f) {
        float badness = alarm > 0 ? f : alarm < 0 ? 1f - f : 0f;
        if (badness >= 0.92f) {
            return error;
        }
        return badness >= 0.8f ? warn : accent;
    }

    private void drawChart(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (count < 2 || w <= 0 || h <= 0) {
            return;
        }
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            min = Math.min(min, samples[i]);
            max = Math.max(max, samples[i]);
        }
        // A flat signal sits mid-height instead of being stretched into noise.
        float span = max - min;
        if (span < 1e-3f) {
            min -= 1f;
            span = 2f;
        }
        float stroke = Math.max(3f, h * 0.035f);
        float pad = stroke * 2f;
        float usable = h - 2 * pad;
        // Stretched over what is held: a card switched to a chart is a chart at once, not a
        // stub at the right edge for six minutes.
        float step = (w - 2 * pad) / (count - 1f);
        float x0 = pad;

        linePath.rewind();
        areaPath.rewind();
        float x = x0;
        float y = 0;
        for (int i = 0; i < count; i++) {
            x = x0 + step * i;
            y = pad + usable * (1f - (samples[i] - min) / span);
            if (i == 0) {
                linePath.moveTo(x, y);
                areaPath.moveTo(x, h);
            } else {
                linePath.lineTo(x, y);
            }
            areaPath.lineTo(x, y);
        }
        areaPath.lineTo(x, h);
        areaPath.close();

        if (shadedHeight != h) {
            int top = (accent & 0x00FFFFFF) | 0x50000000;
            area.setShader(new LinearGradient(0, 0, 0, h, top, accent & 0x00FFFFFF,
                    Shader.TileMode.CLAMP));
            shadedHeight = h;
        }
        line.setStrokeWidth(stroke);
        canvas.drawPath(areaPath, area);
        canvas.drawPath(linePath, line);
        canvas.drawCircle(x, y, stroke * 1.6f, dot);
    }
}
