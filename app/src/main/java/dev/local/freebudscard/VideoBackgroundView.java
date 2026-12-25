package dev.local.freebudscard;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.Surface;
import android.view.TextureView;

import java.io.IOException;

/** Muted video layer inside the Dynamic Island card with crop support and duration callbacks. */
final class VideoBackgroundView extends TextureView implements TextureView.SurfaceTextureListener {
    interface Listener {
        void onVideoPrepared(int durationMs);
        void onVideoCompleted();
        void onVideoFailed();
    }

    private MediaPlayer player;
    private Listener listener;

    VideoBackgroundView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setOpaque(false);
        setSurfaceTextureListener(this);
    }

    void setLoopVideo(boolean looping) {
        if (player != null) {
            try {
                player.setLooping(looping);
            } catch (IllegalStateException ignored) { }
        }
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
        String saved = CardState.prefs(getContext()).getString(CardState.VIDEO_URI, null);
        if (saved == null) {
            notifyFailed();
            return;
        }
        applyCrop();
        try {
            player = new MediaPlayer();
            Surface surface = new Surface(texture);
            player.setSurface(surface);
            surface.release();
            player.setDataSource(getContext(), Uri.parse(saved));
            player.setLooping(false);
            player.setVolume(0f, 0f);
            player.setOnVideoSizeChangedListener((mp, vw, vh) -> applyCrop());
            player.setOnPreparedListener(mp -> {
                applyCrop();
                int duration = mp.getDuration();
                if (listener != null) listener.onVideoPrepared(duration);
                mp.start();
            });
            player.setOnCompletionListener(mp -> {
                if (listener != null) listener.onVideoCompleted();
            });
            player.setOnErrorListener((mp, what, extra) -> {
                releasePlayer();
                notifyFailed();
                return true;
            });
            player.prepareAsync();
        } catch (IOException | RuntimeException error) {
            releasePlayer();
            notifyFailed();
        }
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
        applyCrop();
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        releasePlayer();
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture texture) { }

    void releasePlayer() {
        listener = null;
        if (player != null) {
            try {
                player.release();
            } catch (RuntimeException ignored) { }
            player = null;
        }
    }

    private void notifyFailed() {
        Listener current = listener;
        if (current != null) current.onVideoFailed();
    }

    private void applyCrop() {
        int width = getWidth(), height = getHeight();
        if (width <= 0 || height <= 0) return;
        float left = CardState.prefs(getContext()).getFloat(CardState.CROP_LEFT, 0f);
        float top = CardState.prefs(getContext()).getFloat(CardState.CROP_TOP, 0f);
        float cropWidth = CardState.prefs(getContext()).getFloat(CardState.CROP_WIDTH, 1f);
        float cropHeight = CardState.prefs(getContext()).getFloat(CardState.CROP_HEIGHT, 1f);
        if (cropWidth <= 0f || cropHeight <= 0f) return;
        Matrix transform = new Matrix();
        transform.setRectToRect(
                new RectF(left * width, top * height, (left + cropWidth) * width, (top + cropHeight) * height),
                new RectF(0, 0, width, height), Matrix.ScaleToFit.FILL);
        setTransform(transform);
    }
}
