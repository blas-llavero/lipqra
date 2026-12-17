package com.blasllavero.lipqra;

import android.graphics.*;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.os.*;
import android.util.Size;
import android.view.*;
import java.util.Collections;

/** All callbacks on main. Each attempt owns its camera and surface. */
final class LiveCamera implements TextureView.SurfaceTextureListener {
  private final TextureView view;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final Runnable error;
  private final boolean front;

  static void detect(android.content.Context context, LensChoice choice) {
    boolean front = false, rear = false;
    try {
      CameraManager manager = context.getSystemService(CameraManager.class);
      for (String key : manager.getCameraIdList()) {
        CameraCharacteristics info = manager.getCameraCharacteristics(key);
        Integer facing = info.get(CameraCharacteristics.LENS_FACING);
        StreamConfigurationMap map =
            info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        if (facing == null || map == null) continue;
        Size[] sizes = map.getOutputSizes(SurfaceTexture.class);
        if (sizes == null || sizes.length == 0) continue;
        rear |= facing == CameraCharacteristics.LENS_FACING_BACK;
        front |= facing == CameraCharacteristics.LENS_FACING_FRONT;
      }
    } catch (Exception ignored) {
      return;
    }
    choice.detect(rear, front);
  }

  private CameraDevice device;
  private CameraCaptureSession session;
  private Surface output;
  private int epoch, retries;
  private boolean enabled, frameAvailable;

  long serial;
  boolean hasFrame() {
    return enabled && frameAvailable;
  }

  private long lastFrame;
  private Size size;
  private int rotation;

  LiveCamera(TextureView view, boolean front, Runnable error) {
    this.front = front;
    this.view = view;
    this.error = error;
    view.setSurfaceTextureListener(this);
  }

  void start() {
    enabled = true;
    retries = 0;
    view.setAlpha(1);
    if (view.isAvailable()) open();
  }

  void stop() {
    enabled = false;
    close();
    view.setAlpha(0);
  }

  private void close() {
    frameAvailable = false;
    epoch++;
    if (session != null) {
      session.close();
      session = null;
    }
    if (device != null) {
      device.close();
      device = null;
    }
    if (output != null) {
      output.release();
      output = null;
    }
  }

  private void retry(int id) {
    if (id != epoch || !enabled) return;
    close();
    if (++retries > 2) {
      stop();
      error.run();
      return;
    }
    int next = epoch;
    main.postDelayed(
        () -> {
          if (next == epoch && enabled && view.isAvailable()) open();
        },
        500L * retries);
  }

  private void watch(int id) {
    if (id != epoch || !enabled) return;
    if (SystemClock.elapsedRealtime() - lastFrame > 3500) {
      retry(id);
      return;
    }
    main.postDelayed(() -> watch(id), 1000);
  }

  private void open() {
    if (!enabled || !view.isAvailable()) return;
    close();
    final int id = epoch;
    lastFrame = SystemClock.elapsedRealtime();
    watch(id);
    try {
      CameraManager manager = view.getContext().getSystemService(CameraManager.class);
      for (String key : manager.getCameraIdList()) {
        CameraCharacteristics info = manager.getCameraCharacteristics(key);
        if (!Integer.valueOf(
                front
                    ? CameraCharacteristics.LENS_FACING_FRONT
                    : CameraCharacteristics.LENS_FACING_BACK)
            .equals(info.get(CameraCharacteristics.LENS_FACING))) continue;
        StreamConfigurationMap map =
            info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        if (map == null) continue;
        Size[] choices = map.getOutputSizes(SurfaceTexture.class);
        if (choices == null || choices.length == 0) continue;
        size = choices[0];
        for (Size candidate : choices) if (cost(candidate) < cost(size)) size = candidate;
        rotation =
            (info.get(CameraCharacteristics.SENSOR_ORIENTATION)
                    + (front ? 1 : -1) * view.getDisplay().getRotation() * 90
                    + 360)
                % 360;
        transform();
        SurfaceTexture texture = view.getSurfaceTexture();
        texture.setDefaultBufferSize(size.getWidth(), size.getHeight());
        output = new Surface(texture);
        manager.openCamera(
            key,
            new CameraDevice.StateCallback() {
              public void onOpened(CameraDevice d) {
                if (epoch != id) {
                  d.close();
                  return;
                }
                device = d;
                try {
                  CaptureRequest.Builder request =
                      d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                  request.addTarget(output);
                  d.createCaptureSession(
                      Collections.singletonList(output),
                      new CameraCaptureSession.StateCallback() {
                        public void onConfigured(CameraCaptureSession s) {
                          if (epoch != id) {
                            s.close();
                            return;
                          }
                          session = s;
                          try {
                            s.setRepeatingRequest(request.build(), null, main);
                          } catch (Exception e) {
                            retry(id);
                          }
                        }

                        public void onConfigureFailed(CameraCaptureSession s) {
                          s.close();
                          retry(id);
                        }
                      },
                      main);
                } catch (Exception e) {
                  retry(id);
                }
              }

              public void onDisconnected(CameraDevice d) {
                d.close();
                retry(id);
              }

              public void onError(CameraDevice d, int code) {
                d.close();
                retry(id);
              }
            },
            main);
        return;
      }
      retry(id);
    } catch (Exception e) {
      retry(id);
    }
  }

  private int cost(Size s) {
    return Math.abs(s.getWidth() - 1280) + Math.abs(s.getHeight() - 720);
  }

  private void transform() {
    if (size == null || view.getWidth() == 0 || view.getHeight() == 0) return;
    float w = view.getWidth(), h = view.getHeight();
    float bw = rotation % 180 == 0 ? size.getWidth() : size.getHeight();
    float bh = rotation % 180 == 0 ? size.getHeight() : size.getWidth();
    float scale = Math.max(w / bw, h / bh);
    Matrix m = new Matrix();
    // TextureView already applies sensor orientation in the default display rotation.
    int display = view.getDisplay().getRotation();
    if (display % 2 == 0) m.setScale(bw * scale / w, bh * scale / h, w / 2, h / 2);
    else m.setScale(bh * scale / w, bw * scale / h, w / 2, h / 2);
    m.postRotate(-90 * display, w / 2, h / 2);
    view.setTransform(m);
  }

  public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) {
    open();
  }

  public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {
    transform();
  }

  public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
    close();
    return true;
  }

  public void onSurfaceTextureUpdated(SurfaceTexture s) {
    if (!enabled || session == null) return;
    serial++;
    frameAvailable = true;
    lastFrame = SystemClock.elapsedRealtime();
    retries = 0;
  }
}
