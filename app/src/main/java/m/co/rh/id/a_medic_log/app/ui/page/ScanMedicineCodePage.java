package m.co.rh.id.a_medic_log.app.ui.page;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Size;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.material.textfield.TextInputEditText;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.common.HybridBinarizer;

import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import m.co.rh.id.a_medic_log.R;
import m.co.rh.id.a_medic_log.app.rx.RxUtils;
import m.co.rh.id.a_medic_log.app.ui.component.AppBarSV;
import m.co.rh.id.a_medic_log.app.ui.component.ScanReticleView;
import m.co.rh.id.a_medic_log.app.util.BarcodeImageDecoder;
import m.co.rh.id.a_medic_log.app.util.YuvLuminanceConverter;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.NavActivity;
import m.co.rh.id.anavigator.component.NavOnActivityResult;
import m.co.rh.id.anavigator.component.NavOnRequestPermissionResult;
import m.co.rh.id.aprovider.Provider;

/**
 * Barcode scanner for medicine packages. Any successfully decoded code is
 * returned raw to the caller via Navigator.pop (the caller decides whether
 * the code maps to a US medicine package), the manual entry field and the
 * gallery picker return the typed/decoded code the same way. Portrait is
 * locked through the navigator's RequestOrientation mechanism.
 * <p>
 * Serialization: the route stack is Java-serialized on every navigation and
 * every onActivityPaused, so ALL camera/analyzer/executor/View fields are
 * transient (a non-transient field breaks the snapshot save). Camera binding
 * stays idempotent: reBuildAllRoute rebuilds this page WITHOUT dispose (e.g.
 * theme change), so the bind path unbinds first, and dispose unbinds and
 * shuts the analyzer executor down.
 */
public class ScanMedicineCodePage extends BaseDetailPage implements NavActivity.RequestOrientation,
        NavOnActivityResult<Activity>, NavOnRequestPermissionResult<Activity>, View.OnClickListener {
    private static final String TAG = ScanMedicineCodePage.class.getName();
    /**
     * next to REQUEST_POST_NOTIFICATIONS (4202) and the notification settings
     * round-trip (4203), outside the navigator's request-code range
     */
    private static final int REQUEST_CODE_CAMERA_PERMISSION = 4204;
    private static final int REQUEST_CODE_PICK_IMAGE = 4205;
    private static final long DUPLICATE_DEBOUNCE_MS = 1000;
    private static final int ANALYSIS_WIDTH = 640;
    private static final int ANALYSIS_HEIGHT = 480;
    private static final int MAX_PICKED_IMAGE_DIMENSION_PX = 1600;

    @NavInject
    private AppBarSV mAppBarSV;

    private transient Handler mHandler;
    // camera related, all transient (see class javadoc)
    private transient ProcessCameraProvider mCameraProvider;
    private transient Camera mCamera;
    private transient ExecutorService mAnalyzerExecutor;
    private transient ScanAnalyzer mScanAnalyzer;
    private transient boolean mTorchEnabled;
    private transient boolean mIsFinished;
    private transient String mLastDecodedCode;
    private transient long mLastDecodedAtMillis;
    // view related, all transient (see class javadoc)
    private transient PreviewView mPreviewView;
    private transient ScanReticleView mScanReticleView;
    private transient TextView mTextScanHint;
    private transient TextView mTextCameraUnavailable;
    private transient TextInputEditText mInputTextCode;
    private transient View mButtonToggleTorch;

    public ScanMedicineCodePage() {
        mAppBarSV = new AppBarSV();
    }

    @Override
    protected void onProvideComponent(Provider provider) {
        mHandler = mSvProvider.get(Handler.class);
        mAppBarSV.setTitle(mNavigator.getActivity()
                .getString(R.string.title_scan_medicine_code));
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View view = activity.getLayoutInflater().inflate(R.layout.page_scan_medicine_code, container, false);
        ViewGroup containerAppBar = view.findViewById(R.id.container_app_bar);
        containerAppBar.addView(mAppBarSV.buildView(activity, container));
        mPreviewView = view.findViewById(R.id.preview_view);
        mScanReticleView = view.findViewById(R.id.scan_reticle);
        mTextScanHint = view.findViewById(R.id.text_scan_hint);
        mTextCameraUnavailable = view.findViewById(R.id.text_camera_unavailable);
        mInputTextCode = view.findViewById(R.id.input_text_code);
        View submitButton = view.findViewById(R.id.button_submit_code);
        submitButton.setOnClickListener(this);
        View pickImageButton = view.findViewById(R.id.button_pick_image);
        pickImageButton.setOnClickListener(this);
        mButtonToggleTorch = view.findViewById(R.id.button_toggle_torch);
        mButtonToggleTorch.setOnClickListener(this);
        if (isCameraPermissionGranted(activity)) {
            startCamera(activity);
        } else {
            // the navigator routes the result back to this page
            ActivityCompat.requestPermissions(activity,
                    new String[]{Manifest.permission.CAMERA},
                    REQUEST_CODE_CAMERA_PERMISSION);
        }
        return view;
    }

    @Override
    protected void onPageDispose(Activity activity) {
        // dispose() above holds this page's cleanup, nothing extra here
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        // popStack and the activity teardown both end here; reBuildAllRoute
        // rebuilds WITHOUT dispose, the bind path re-establishes the camera
        // idempotently instead
        mIsFinished = true;
        mTorchEnabled = false;
        if (mCameraProvider != null) {
            mCameraProvider.unbindAll();
            mCameraProvider = null;
        }
        if (mAnalyzerExecutor != null) {
            mAnalyzerExecutor.shutdownNow();
            mAnalyzerExecutor = null;
        }
        mScanAnalyzer = null;
        mCamera = null;
        mPreviewView = null;
        mScanReticleView = null;
        mButtonToggleTorch = null;
        mTextScanHint = null;
        mTextCameraUnavailable = null;
        mInputTextCode = null;
        mLastDecodedCode = null;
        if (mAppBarSV != null) {
            mAppBarSV.dispose(activity);
            mAppBarSV = null;
        }
        mHandler = null;
    }

    @Override
    public int getRequestedOrientation() {
        // barcodes on medicine packages lie flat, the camera pipeline and the
        // reticle assume portrait
        return ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.button_submit_code) {
            String code = mInputTextCode != null && mInputTextCode.getText() != null
                    ? mInputTextCode.getText().toString().trim() : "";
            if (code.isEmpty()) {
                Activity activity = mNavigator.getActivity();
                if (mInputTextCode != null) {
                    mInputTextCode.setError(activity.getString(R.string.scan_manual_code_is_required));
                }
                return;
            }
            finishWithCode(code);
        } else if (id == R.id.button_pick_image) {
            launchImagePicker();
        } else if (id == R.id.button_toggle_torch) {
            toggleTorch();
        }
    }

    @Override
    public void onRequestPermissionsResult(View currentView, Activity activity,
                                           INavigator navigator, int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        if (requestCode == REQUEST_CODE_CAMERA_PERMISSION) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCamera(activity);
            } else {
                // hide the preview, the manual entry stays usable
                mTextCameraUnavailable.setText(R.string.scan_camera_permission_denied);
                mTextCameraUnavailable.setVisibility(View.VISIBLE);
                hideCameraArea();
            }
        }
    }

    private static boolean isCameraPermissionGranted(Activity activity) {
        return ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * The navigator routes activity results to the StatefulView on top of
     * the route stack (this page), the picker result carries the chosen
     * image Uri
     */
    @Override
    public void onActivityResult(View currentView, Activity activity, INavigator navigator,
                                 int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_CODE_PICK_IMAGE
                && resultCode == Activity.RESULT_OK
                && data != null
                && data.getData() != null) {
            decodePickedImage(data.getData());
        }
    }

    /**
     * Gallery decode needs no permission and works regardless of the camera
     * state, the picker round-trips through the navigator's activity-result
     * routing like CreateFileSVDialog's image browse
     */
    private void launchImagePicker() {
        Activity activity = mNavigator.getActivity();
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        activity.startActivityForResult(intent, REQUEST_CODE_PICK_IMAGE);
    }

    /**
     * Runs on the shared provider executor (NOT the camera analyzer
     * executor), the decode result hops to the main thread: a decoded code
     * finishes the page like a camera scan, a miss shows the failure message
     * and keeps the page open
     */
    private void decodePickedImage(Uri uri) {
        ExecutorService executorService = mSvProvider.get(ExecutorService.class);
        ContentResolver contentResolver = mSvProvider.getContext().getContentResolver();
        executorService.execute(() -> {
            String code = null;
            try {
                code = decodeImage(contentResolver, uri);
            } catch (IOException | RuntimeException e) {
                // unreadable stream or unparseable image counts as a miss
                // (SecurityException is a RuntimeException subclass)
                RxUtils.logError(mLogger, TAG, "Gallery barcode decode failed", e);
            }
            String decodedCode = code;
            Handler handler = mHandler;
            if (handler == null) {
                return;
            }
            handler.post(() -> {
                if (mIsFinished) {
                    return;
                }
                if (decodedCode != null) {
                    // single shot, the camera debounce is irrelevant here
                    onDecoded(decodedCode);
                } else {
                    Activity activity = mNavigator.getActivity();
                    if (activity != null) {
                        Toast.makeText(activity,
                                R.string.scan_image_no_barcode, Toast.LENGTH_LONG).show();
                    }
                }
            });
        });
    }

    /**
     * Blocking bounds decode + downscale (largest dimension capped at
     * {@link #MAX_PICKED_IMAGE_DIMENSION_PX}) + pixel decode. Returns the
     * decoded text or null when no barcode is in the image.
     */
    @Nullable
    private static String decodeImage(ContentResolver contentResolver, Uri uri)
            throws IOException, SecurityException {
        BitmapFactory.Options boundsOptions = new BitmapFactory.Options();
        boundsOptions.inJustDecodeBounds = true;
        try (InputStream boundsStream = contentResolver.openInputStream(uri)) {
            BitmapFactory.decodeStream(boundsStream, null, boundsOptions);
        }
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return null;
        }
        int sampleSize = 1;
        int maxDimension = Math.max(boundsOptions.outWidth, boundsOptions.outHeight);
        while (maxDimension / sampleSize > MAX_PICKED_IMAGE_DIMENSION_PX) {
            sampleSize *= 2;
        }
        BitmapFactory.Options decodeOptions = new BitmapFactory.Options();
        decodeOptions.inSampleSize = sampleSize;
        Bitmap bitmap;
        try (InputStream imageStream = contentResolver.openInputStream(uri)) {
            bitmap = BitmapFactory.decodeStream(imageStream, null, decodeOptions);
        }
        if (bitmap == null) {
            return null;
        }
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        bitmap.recycle();
        com.google.zxing.Result result =
                BarcodeImageDecoder.decode(pixels, width, height);
        return result != null ? result.getText() : null;
    }

    private void startCamera(Activity activity) {
        if (mIsFinished) {
            return;
        }
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture =
                ProcessCameraProvider.getInstance(activity);
        // the future may outlive a fast dispose (e.g. back press while the
        // camera provider initializes), the listener re-checks the flag
        cameraProviderFuture.addListener(() -> {
            if (mIsFinished || mPreviewView == null) {
                return;
            }
            Activity boundActivity = mNavigator.getActivity();
            if (boundActivity == null) {
                return;
            }
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                // binding is idempotent: unbind before rebind
                cameraProvider.unbindAll();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(mPreviewView.getSurfaceProvider());
                ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                        .setResolutionSelector(new ResolutionSelector.Builder()
                                .setResolutionStrategy(new ResolutionStrategy(
                                        new Size(ANALYSIS_WIDTH, ANALYSIS_HEIGHT),
                                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                                .build())
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();
                if (mAnalyzerExecutor == null || mAnalyzerExecutor.isShutdown()) {
                    mAnalyzerExecutor = Executors.newSingleThreadExecutor();
                }
                mScanAnalyzer = new ScanAnalyzer();
                imageAnalysis.setAnalyzer(mAnalyzerExecutor, mScanAnalyzer);
                // MainActivity is an AppCompatActivity, the navigator only
                // exposes its Activity base type
                mCamera = cameraProvider.bindToLifecycle((LifecycleOwner) boundActivity,
                        CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis);
                mCameraProvider = cameraProvider;
                updateTorchButton();
            } catch (Exception e) {
                // camera unavailable (in use, broken, emulator without
                // camera), keep the manual entry usable
                RxUtils.logError(mLogger, TAG, "Camera binding failed", e);
                mTextCameraUnavailable.setText(R.string.scan_camera_unavailable);
                mTextCameraUnavailable.setVisibility(View.VISIBLE);
                hideCameraArea();
            }
        }, ContextCompat.getMainExecutor(activity));
    }

    private void hideCameraArea() {
        if (mPreviewView != null) {
            mPreviewView.setVisibility(View.GONE);
        }
        if (mScanReticleView != null) {
            mScanReticleView.setVisibility(View.GONE);
        }
        if (mTextScanHint != null) {
            mTextScanHint.setVisibility(View.GONE);
        }
        if (mButtonToggleTorch != null) {
            mButtonToggleTorch.setVisibility(View.GONE);
        }
    }

    private void updateTorchButton() {
        if (mButtonToggleTorch == null || mCamera == null) {
            return;
        }
        mButtonToggleTorch.setVisibility(
                mCamera.getCameraInfo().hasFlashUnit() ? View.VISIBLE : View.GONE);
    }

    private void toggleTorch() {
        if (mCamera == null) {
            return;
        }
        mTorchEnabled = !mTorchEnabled;
        mCamera.getCameraControl().enableTorch(mTorchEnabled);
    }

    /**
     * Runs on the analyzer executor thread, hops to the main thread because
     * the navigator must be touched from there
     */
    private void onDecoded(String code) {
        Handler handler = mHandler;
        if (handler == null || mIsFinished) {
            return;
        }
        handler.post(() -> {
            if (mIsFinished) {
                return;
            }
            long nowMillis = SystemClock.elapsedRealtime();
            // debounce duplicate reads of the same code within the debounce
            // window, a repeated frame must not queue a second pop
            if (code.equals(mLastDecodedCode)
                    && nowMillis - mLastDecodedAtMillis < DUPLICATE_DEBOUNCE_MS) {
                return;
            }
            mLastDecodedCode = code;
            mLastDecodedAtMillis = nowMillis;
            finishWithCode(code);
        });
    }

    private void finishWithCode(String code) {
        if (mIsFinished) {
            return;
        }
        mIsFinished = true;
        mNavigator.pop(Result.with(code));
    }

    /**
     * The raw decoded code, the caller owns the interpretation (the code
     * might not map to a US medicine package at all)
     */
    public static class Result implements Serializable {
        static Result with(String code) {
            Result result = new Result();
            result.mCode = code;
            return result;
        }

        public static Result of(NavRoute navRoute) {
            if (navRoute != null) {
                return of(navRoute.getRouteResult());
            }
            return null;
        }

        static Result of(Serializable serializable) {
            if (serializable instanceof Result) {
                return (Result) serializable;
            }
            return null;
        }

        private String mCode;

        public String getCode() {
            return mCode;
        }
    }

    /**
     * Per-frame zxing decoder, one instance per camera binding, hinted by
     * the shared {@link BarcodeImageDecoder#buildHints()} (same list as the
     * gallery path)
     */
    private class ScanAnalyzer implements ImageAnalysis.Analyzer {
        private final MultiFormatReader mReader;

        ScanAnalyzer() {
            mReader = new MultiFormatReader();
            mReader.setHints(BarcodeImageDecoder.buildHints());
        }

        @Override
        public void analyze(ImageProxy imageProxy) {
            // the converter closes the proxy
            ScanReticleView scanReticleView = mScanReticleView;
            float cropWidthFraction = scanReticleView != null
                    ? scanReticleView.getReticleWidthFraction() : 1f;
            float cropHeightFraction = scanReticleView != null
                    ? scanReticleView.getReticleHeightFraction() : 1f;
            PlanarYUVLuminanceSource source = YuvLuminanceConverter.convert(
                    imageProxy, cropWidthFraction, cropHeightFraction);
            if (source == null) {
                return;
            }
            try {
                com.google.zxing.Result zxingResult = mReader.decode(
                        new BinaryBitmap(new HybridBinarizer(source)));
                onDecoded(zxingResult.getText());
            } catch (NotFoundException e) {
                // no barcode in this frame, keep scanning
            } finally {
                mReader.reset();
            }
        }
    }
}
