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

/** Muted, looping video behind the connection card. */
final class VideoBackgroundView extends TextureView implements TextureView.SurfaceTextureListener {
    private MediaPlayer player;

    VideoBackgroundView(Context context) {
        super(context);
        setOpaque(false);
        setSurfaceTextureListener(this);
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
        String saved = CardState.prefs(getContext()).getString(CardState.VIDEO_URI, null);
        if (saved == null) return;
        applyCrop();
        try {
            player = new MediaPlayer();
            Surface surface = new Surface(texture);
            player.setSurface(surface);
            surface.release();
            player.setDataSource(getContext(), Uri.parse(saved));
            player.setLooping(true);
            player.setVolume(0f, 0f);
            player.setOnPreparedListener(MediaPlayer::start);
            player.setOnErrorListener((mp, what, extra) -> { releasePlayer(); return true; });
            player.prepareAsync();
        } catch (IOException | RuntimeException error) {
            releasePlayer();
        }
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
        applyCrop();
    }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        releasePlayer();
        return true;
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) { }

    void releasePlayer() {
        if (player != null) {
            player.release();
            player = null;
        }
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
