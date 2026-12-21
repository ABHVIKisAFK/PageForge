package com.pageforge.capture;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;

import java.io.OutputStream;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.CRC32;

public class CaptureService extends Service {
    public static final String EXTRA_RESULT_CODE = "capture_result_code";
    public static final String EXTRA_RESULT_DATA = "capture_result_data";
    public static final String ACTION_STOP = "com.pageforge.capture.STOP";
    public static final String ACTION_STOP_AND_DISMISS = "com.pageforge.capture.STOP_AND_DISMISS";

    private static final String TAG = "PageForgeCapture";
    private static final String CHANNEL_ID = "pageforge_capture";
    private static final int NOTIFICATION_ID = 7412;
    private static final int RESULT_NOTIFICATION_ID = 7416;
    private static final int PDF_PAGE_WIDTH = 595;
    private static final int PDF_PAGE_HEIGHT = 842;

    private final AtomicInteger savedCount = new AtomicInteger(0);
    private final List<File> savedImages = Collections.synchronizedList(new ArrayList<>());
    private final Object captureLock = new Object();
    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread captureThread;
    private Handler captureHandler;
    private long lastImageHash = Long.MIN_VALUE;
    private long acceptFramesAfter;
    private final AtomicInteger callbackCount = new AtomicInteger(0);
    private String sessionFolder;
    private boolean stopping;
    private boolean autoScrollActive;
    private boolean dismissPillWhenStopped;
    private static volatile CaptureService activeInstance;
    private volatile boolean captureRequested = false;
    private int autoScrollStartAttempts;
    private final Runnable autoScrollStartRunnable = this::tryStartAutoScroll;
    // Capture requests run on their own timer and never control the accessibility swipe loop.
    private final Runnable periodicCaptureRunnable = new Runnable() {
        @Override
        public void run() {
            if (stopping || projection == null || captureHandler == null) return;
            requestPageCapture();
            captureHandler.postDelayed(this, 1800);
        }
    };
    // ImageReader callbacks are not guaranteed to arrive after a request when the
    // mirrored display is visually idle. Poll the latest buffer while a capture is pending.
    private final Runnable captureRetryRunnable = () -> {
        ImageReader reader = imageReader;
        if (!stopping && captureRequested && reader != null) {
            captureLatestImage(reader);
        }
    };

    private final MediaProjection.Callback projectionCallback =
            new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    stopCapture();
                }
            };

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP_AND_DISMISS.equals(intent.getAction())) {
            dismissPillWhenStopped = true;
            if (projection == null) {
                stopService(new Intent(this, PillService.class));
                stopSelf();
            } else {
                stopCapture();
            }
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopCapture();
            return START_NOT_STICKY;
        }
        if (projection != null) {
            return START_NOT_STICKY;
        }
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED);
        Intent resultData = getResultData(intent);
        if (resultCode != Activity.RESULT_OK || resultData == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        activeInstance = this;
        sessionFolder = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        createNotificationChannel();
        startForeground(NOTIFICATION_ID, buildNotification());

        captureThread = new HandlerThread("PageForgeCapture");
        captureThread.start();
        captureHandler = new Handler(captureThread.getLooper());

        try {
            MediaProjectionManager manager =
                    (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            projection = manager.getMediaProjection(resultCode, resultData);
            if (projection == null) {
                throw new IllegalStateException("Android did not provide a MediaProjection.");
            }
            projection.registerCallback(projectionCallback, captureHandler);
            startVirtualDisplay();
            // Capture the screen as it is when the session starts before any automatic scrolling.
            autoScrollStartAttempts = 0;
            notifyPill(PillService.ACTION_CAPTURE_STARTED);
        } catch (Exception error) {
            Log.e(TAG, "Unable to start screen capture", error);
            stopCapture();
        }
        return START_NOT_STICKY;
    }

    private void tryStartAutoScroll() {
        if (stopping || projection == null || captureHandler == null) return;
        autoScrollStartAttempts++;
        boolean started = AutoScrollAccessibilityService.startAutoScroll();
        if (started) {
            autoScrollActive = true;
            Log.i(TAG, "Automatic downward scrolling scheduled after " + autoScrollStartAttempts + " attempt(s).");
            updateNotification();
            return;
        }
        Log.w(TAG, "Accessibility service not connected yet; start attempt " + autoScrollStartAttempts + "/20.");
        if (autoScrollStartAttempts < 20) {
            captureHandler.postDelayed(autoScrollStartRunnable, 1000);
        } else {
            Log.e(TAG, "Auto-scroll could not start. Check Android Accessibility settings.");
            updateNotification();
        }
    }

    @SuppressWarnings("deprecation")
    private Intent getResultData(Intent intent) {
        return intent.getParcelableExtra(EXTRA_RESULT_DATA);
    }

    private void startVirtualDisplay() {
        WindowManager windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        Display display = windowManager.getDefaultDisplay();
        DisplayMetrics metrics = new DisplayMetrics();
        display.getRealMetrics(metrics);

        int width = metrics.widthPixels;
        int height = metrics.heightPixels;
        int densityDpi = metrics.densityDpi;

        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3);
        // Attach the listener before creating the virtual display so its buffer queue
        // cannot fill up before ImageReader starts draining frames.
        acceptFramesAfter = SystemClock.elapsedRealtime() + 1800;
        imageReader.setOnImageAvailableListener(this::captureLatestImage, captureHandler);
        Log.i(TAG, "ImageReader ready: " + width + "x" + height
                + ", maxImages=3, accepting frames after 1800ms");
        virtualDisplay = projection.createVirtualDisplay(
                "PageForgeCapture",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.getSurface(),
                null,
                captureHandler
        );
        if (virtualDisplay == null) {
            throw new IllegalStateException("Android did not create the virtual display.");
        }
        Log.i(TAG, "Virtual display created; surface=" + imageReader.getSurface());
        // Start capture and auto-scroll independently after projection startup.
        captureHandler.postDelayed(periodicCaptureRunnable, 1900);
        captureHandler.postDelayed(autoScrollStartRunnable, 1900);
        updateNotification();
    }

    public static void requestPageCapture() {
        CaptureService service = activeInstance;
        if (service != null && !service.stopping) {
            service.captureRequested = true;
            Log.i(TAG, "Page capture requested; polling ImageReader for the next available frame.");
            if (service.captureHandler != null) {
                service.captureHandler.removeCallbacks(service.captureRetryRunnable);
                service.captureHandler.post(service.captureRetryRunnable);
            }
        }
    }

    private void captureLatestImage(ImageReader reader) {
        Image image = null;
        Bitmap bitmap = null;
        try {
            int callbackNumber = callbackCount.incrementAndGet();
            if (callbackNumber <= 5 || callbackNumber % 30 == 0) {
                Log.i(TAG, "Image callback #" + callbackNumber);
            }
            image = reader.acquireLatestImage();
            if (image == null) {
                if (callbackNumber <= 5) Log.w(TAG, "No ImageReader frame available yet.");
                scheduleCaptureRetry(reader);
                return;
            }
            if (callbackNumber <= 5) {
                Image.Plane[] planes = image.getPlanes();
                if (planes.length > 0) {
                    Log.i(TAG, "Acquired frame " + image.getWidth() + "x" + image.getHeight()
                            + ", pixelStride=" + planes[0].getPixelStride()
                            + ", rowStride=" + planes[0].getRowStride());
                }
            }
            if (SystemClock.elapsedRealtime() < acceptFramesAfter) {
                return;
            }
            synchronized (captureLock) {
                if (stopping) {
                    return;
                }
                if (!captureRequested) return;
                bitmap = imageToBitmap(image);
                if (bitmap == null) {
                    Log.w(TAG, "Frame conversion returned null; retrying capture.");
                    scheduleCaptureRetry(reader);
                    return;
                }
                if (callbackNumber <= 5) {
                    Log.i(TAG, "Frame converted to bitmap " + bitmap.getWidth()
                            + "x" + bitmap.getHeight());
                }
                long imageHash = sampleHash(bitmap);
                if (imageHash == lastImageHash) {
                    // A frame can arrive before a viewer finishes rendering the new page.
                    // Ignore this duplicate, but keep the capture loop alive.
                    Log.i(TAG, "Skipping duplicate frame; continuing the capture cycle.");
                    captureRequested = false;
                    AutoScrollAccessibilityService.onPageCaptured();
                    return;
                }
                int nextNumber = savedCount.get() + 1;
                File savedFile = saveBitmap(bitmap, nextNumber);
                if (savedFile != null) {
                    savedImages.add(savedFile);
                    savedCount.set(nextNumber);
                    lastImageHash = imageHash;
                    captureRequested = false;
                    Log.i(TAG, "Saved PNG #" + nextNumber + " at " + savedFile.getAbsolutePath());
                    updateNotification();
                    // Capturing a page never starts, pauses, or schedules scrolling.
                    AutoScrollAccessibilityService.onPageCaptured();
                } else {
                    Log.e(TAG, "saveBitmap returned null for frame #" + nextNumber + "; retrying.");
                    scheduleCaptureRetry(reader);
                }
            }
        } catch (Exception error) {
            Log.e(TAG, "Could not save captured frame", error);
            scheduleCaptureRetry(reader);
        } finally {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
            if (image != null) {
                image.close();
            }
        }
    }

    private void scheduleCaptureRetry(ImageReader reader) {
        if (stopping || !captureRequested || captureHandler == null || reader == null) return;
        captureHandler.removeCallbacks(captureRetryRunnable);
        captureHandler.postDelayed(captureRetryRunnable, 180);
    }

    private Bitmap imageToBitmap(Image image) {
        Image.Plane[] planes = image.getPlanes();
        if (planes.length == 0) {
            return null;
        }
        Image.Plane plane = planes[0];
        int pixelStride = plane.getPixelStride();
        int rowStride = plane.getRowStride();
        int paddedWidth = rowStride / pixelStride;
        Bitmap padded = Bitmap.createBitmap(
                paddedWidth, image.getHeight(), Bitmap.Config.ARGB_8888
        );
        padded.copyPixelsFromBuffer(plane.getBuffer());
        if (paddedWidth == image.getWidth()) {
            return padded;
        }
        Bitmap cropped = Bitmap.createBitmap(
                padded, 0, 0, image.getWidth(), image.getHeight()
        );
        if (cropped != padded) {
            padded.recycle();
        }
        return cropped;
    }

    private long sampleHash(Bitmap bitmap) {
        CRC32 crc = new CRC32();
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        for (int y = 0; y < height; y += 24) {
            for (int x = 0; x < width; x += 24) {
                int pixel = bitmap.getPixel(x, y);
                crc.update((pixel >>> 24) & 0xff);
                crc.update((pixel >>> 16) & 0xff);
                crc.update((pixel >>> 8) & 0xff);
                crc.update(pixel & 0xff);
            }
        }
        return crc.getValue();
    }

    private File saveBitmap(Bitmap bitmap, int number) {
        File imageFile = null;
        try {
            String filename = String.format(Locale.US, "page_%04d.png", number);
            File sessionDirectory = new File(new File(getFilesDir(), "captures"), sessionFolder);
            if (!sessionDirectory.exists() && !sessionDirectory.mkdirs()) {
                throw new IllegalStateException("PageForge could not create its private capture folder.");
            }
            imageFile = new File(sessionDirectory, filename);
            try (OutputStream output = new java.io.FileOutputStream(imageFile)) {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    throw new IllegalStateException("PNG encoding failed.");
                }
                output.flush();
            }
            String storage = getSharedPreferences("pageforge", MODE_PRIVATE)
                    .getString("capture_photo_storage", "app");
            if ("gallery".equals(storage)) saveBitmapToGallery(bitmap, filename);
            return imageFile;
        } catch (Exception error) {
            Log.e(TAG, "Failed to save captured page", error);
            if (imageFile != null && imageFile.exists()) imageFile.delete();
            return null;
        }
    }

    private void saveBitmapToGallery(Bitmap bitmap, String filename) throws Exception {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, filename);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        values.put(MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/PageForge/Captures/" + sessionFolder + "/");
        values.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IllegalStateException("Android could not create a gallery image.");
        try {
            try (OutputStream output = getContentResolver().openOutputStream(uri, "w")) {
                if (output == null || !bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    throw new IllegalStateException("Gallery image encoding failed.");
                }
                output.flush();
            }
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.Images.Media.IS_PENDING, 0);
            getContentResolver().update(uri, ready, null, null);
        } catch (Exception error) {
            getContentResolver().delete(uri, null, null);
            throw error;
        }
    }

    private void createPdf() {
        Log.i(TAG, "PDF finalisation requested. Saved image count=" + savedImages.size());
        List<File> pages;
        synchronized (savedImages) {
            pages = new ArrayList<>(savedImages);
        }
        if (pages.isEmpty()) {
            postResultNotification("No pages captured. No PDF was created.", false);
            stopForeground(false);
            stopSelf();
            return;
        }

        Log.i(TAG, "Starting PDF builder for " + pages.size() + " pages.");
        postResultNotification("Creating a PDF from " + pages.size() + " captured pages…", true);
        new Thread(() -> {
            Uri pdfUri = null;
            try {
                PdfDocument document = new PdfDocument();
                try {
                    Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                    for (int i = 0; i < pages.size(); i++) {
                        Log.i(TAG, "PDF: loading page " + (i + 1) + "/" + pages.size());
                        Bitmap pageBitmap;
                        android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
                        bounds.inJustDecodeBounds = true;
                        android.graphics.BitmapFactory.decodeFile(pages.get(i).getAbsolutePath(), bounds);
                        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                            throw new IllegalStateException("Captured page " + (i + 1) + " is missing or unreadable.");
                        }
                        int sample = 1;
                        while (sample < 32 && (bounds.outWidth / sample > 1190
                                || bounds.outHeight / sample > 1684)) sample *= 2;
                        android.graphics.BitmapFactory.Options decodeOptions = new android.graphics.BitmapFactory.Options();
                        decodeOptions.inSampleSize = Math.max(1, sample);
                        pageBitmap = android.graphics.BitmapFactory.decodeFile(
                                pages.get(i).getAbsolutePath(), decodeOptions);
                        if (pageBitmap == null) {
                            throw new IllegalStateException("Captured page " + (i + 1) + " could not be decoded.");
                        }

                        boolean landscape = pageBitmap.getWidth() > pageBitmap.getHeight();
                        int pageWidth = landscape ? PDF_PAGE_HEIGHT : PDF_PAGE_WIDTH;
                        int pageHeight = landscape ? PDF_PAGE_WIDTH : PDF_PAGE_HEIGHT;
                        PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(
                                pageWidth, pageHeight, i + 1
                        ).create();
                        PdfDocument.Page page = document.startPage(info);
                        Canvas canvas = page.getCanvas();
                        canvas.drawColor(android.graphics.Color.WHITE);
                        float scale = Math.min(
                                pageWidth / (float) pageBitmap.getWidth(),
                                pageHeight / (float) pageBitmap.getHeight()
                        );
                        float drawWidth = pageBitmap.getWidth() * scale;
                        float drawHeight = pageBitmap.getHeight() * scale;
                        float left = (pageWidth - drawWidth) / 2f;
                        float top = (pageHeight - drawHeight) / 2f;
                        canvas.drawBitmap(
                                pageBitmap,
                                null,
                                new RectF(left, top, left + drawWidth, top + drawHeight),
                                paint
                        );
                        document.finishPage(page);
                        pageBitmap.recycle();
                        Log.i(TAG, "PDF: finished page " + (i + 1) + "/" + pages.size());
                    }

                    String filename = "PageForge_" + sessionFolder + ".pdf";
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
                    values.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
                    values.put(
                            MediaStore.MediaColumns.RELATIVE_PATH,
                            Environment.DIRECTORY_DOCUMENTS + "/PageForge/"
                    );
                    values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    pdfUri = getContentResolver().insert(
                            MediaStore.Files.getContentUri("external"), values
                    );
                    if (pdfUri == null) {
                        throw new IllegalStateException("Android could not create the PDF file.");
                    }
                    Log.i(TAG, "PDF: output entry created at " + pdfUri);
                    try (OutputStream output = getContentResolver().openOutputStream(pdfUri)) {
                        if (output == null) {
                            throw new IllegalStateException("Could not open the PDF output file.");
                        }
                        document.writeTo(output);
                        output.flush();
                    }
                    ContentValues ready = new ContentValues();
                    ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    getContentResolver().update(pdfUri, ready, null, null);
                    Log.i(TAG, "PDF: file written and published successfully.");
                } finally {
                    document.close();
                }
                postResultNotification(
                        "PDF ready: Documents/PageForge/PageForge_" + sessionFolder + ".pdf",
                        false
                );
                if ("gallery".equals(getSharedPreferences("pageforge", MODE_PRIVATE)
                        .getString("capture_photo_storage", "app"))) {
                    for (File pageFile : pages) { if (pageFile.exists()) pageFile.delete(); }
                }
            } catch (Throwable error) {
                // Catch Errors such as OutOfMemoryError as well as ordinary exceptions,
                // so a failed conversion still leaves a visible diagnostic notification.
                Log.e(TAG, "PDF creation failed", error);
                if (pdfUri != null) {
                    getContentResolver().delete(pdfUri, null, null);
                }
                String reason = error.getMessage();
                postResultNotification("PDF creation failed: "
                        + (reason == null ? error.getClass().getSimpleName() : reason)
                        + ". Captured PNGs are still saved.", false);
            } finally {
                stopForeground(false);
                stopSelf();
            }
        }, "PageForgePdfBuilder").start();
        Log.i(TAG, "PDF builder thread launched.");
    }

    private void postResultNotification(String message, boolean ongoing) {
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        Notification notification = builder
                .setSmallIcon(android.R.drawable.ic_menu_save)
                .setContentTitle("PageForge")
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setOngoing(ongoing)
                .setAutoCancel(!ongoing)
                .build();
        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            if (!ongoing) {
                manager.cancel(NOTIFICATION_ID);
            }
            manager.notify(ongoing ? NOTIFICATION_ID : RESULT_NOTIFICATION_ID, notification);
        }
        if (ongoing) {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "PageForge screen capture",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Shows capture status and PDF creation progress.");
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        Intent stopIntent = new Intent(this, CaptureService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPendingIntent = PendingIntent.getService(
                this,
                7413,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }
        builder.setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("PageForge capture is running")
                .setContentText("Saved " + savedCount.get() + " images. "
                        + (autoScrollActive ? "Automatic scrolling is active." : "Automatic scrolling is off. Enable it in Accessibility settings."))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_media_pause, "Stop", stopPendingIntent
                ).build());
        return builder.build();
    }

    private void updateNotification() {
        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null && !stopping) {
            manager.notify(NOTIFICATION_ID, buildNotification());
        }
    }

    private void notifyPill(String action) {
        Intent update = new Intent(this, PillService.class);
        update.setAction(action);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(update);
            } else {
                startService(update);
            }
        } catch (Exception error) {
            Log.w(TAG, "Could not update floating pill state", error);
        }
    }

    private void stopCapture() {
        if (captureHandler != null) {
            captureHandler.removeCallbacks(autoScrollStartRunnable);
            captureHandler.removeCallbacks(periodicCaptureRunnable);
            captureHandler.removeCallbacks(captureRetryRunnable);
        }
        AutoScrollAccessibilityService.stopAutoScroll();
        autoScrollActive = false;
        synchronized (captureLock) {
            if (stopping) {
                return;
            }
            stopping = true;
        }
        if (virtualDisplay != null) {
            virtualDisplay.release();
            virtualDisplay = null;
        }
        if (imageReader != null) {
            imageReader.setOnImageAvailableListener(null, null);
            imageReader.close();
            imageReader = null;
        }
        if (projection != null) {
            MediaProjection oldProjection = projection;
            projection = null;
            try {
                oldProjection.unregisterCallback(projectionCallback);
                oldProjection.stop();
            } catch (Exception error) {
                Log.w(TAG, "Projection was already stopped", error);
            }
        }
        if (captureThread != null) {
            captureThread.quitSafely();
            captureThread = null;
            captureHandler = null;
        }
        if (dismissPillWhenStopped) {
            stopService(new Intent(this, PillService.class));
        } else {
            notifyPill(PillService.ACTION_CAPTURE_STOPPED);
        }
        createPdf();
    }

    @Override
    public void onDestroy() {
        if (!stopping) {
            stopCapture();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
