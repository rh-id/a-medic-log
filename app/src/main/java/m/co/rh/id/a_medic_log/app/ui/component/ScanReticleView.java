package m.co.rh.id.a_medic_log.app.ui.component;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * Viewfinder overlay for the barcode scan page: dims the camera frame
 * outside a centered window and strokes the window frame. Pure drawing, no
 * state, safe to rebuild (the scan page is rebuilt without dispose on theme
 * changes).
 */
public class ScanReticleView extends View {

    private static final float RETICLE_WIDTH_FRACTION = 0.8f;
    private static final float RETICLE_HEIGHT_FRACTION = 0.35f;
    private static final float CORNER_STROKE_WIDTH_DP = 3f;

    private final Paint mDimPaint;
    private final Paint mCornerPaint;
    private final RectF mReticleRect;

    public ScanReticleView(Context context) {
        this(context, null);
    }

    public ScanReticleView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ScanReticleView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mDimPaint = new Paint();
        mDimPaint.setColor(Color.argb(120, 0, 0, 0));
        float cornerStrokeWidth = CORNER_STROKE_WIDTH_DP
                * getResources().getDisplayMetrics().density;
        mCornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mCornerPaint.setColor(Color.WHITE);
        mCornerPaint.setStrokeWidth(cornerStrokeWidth);
        mCornerPaint.setStyle(Paint.Style.STROKE);
        mReticleRect = new RectF();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        float reticleWidth = width * RETICLE_WIDTH_FRACTION;
        float reticleHeight = height * RETICLE_HEIGHT_FRACTION;
        float left = (width - reticleWidth) / 2f;
        float top = (height - reticleHeight) / 2f;
        mReticleRect.set(left, top, left + reticleWidth, top + reticleHeight);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mReticleRect.isEmpty()) {
            return;
        }
        // dim everything outside the reticle window with four side rects,
        // clip-out tricks need newer APIs than this app's minSdk
        canvas.drawRect(0, 0, getWidth(), mReticleRect.top, mDimPaint);
        canvas.drawRect(0, mReticleRect.bottom, getWidth(), getHeight(), mDimPaint);
        canvas.drawRect(0, mReticleRect.top, mReticleRect.left, mReticleRect.bottom, mDimPaint);
        canvas.drawRect(mReticleRect.right, mReticleRect.top,
                getWidth(), mReticleRect.bottom, mDimPaint);
        canvas.drawRect(mReticleRect, mCornerPaint);
    }

    /**
     * The reticle window as fractions of the view size, the analyzer crops
     * the camera frame to the same region.
     */
    public float getReticleWidthFraction() {
        return RETICLE_WIDTH_FRACTION;
    }

    public float getReticleHeightFraction() {
        return RETICLE_HEIGHT_FRACTION;
    }
}
