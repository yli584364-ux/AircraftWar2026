package edu.hitsz.application;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.RectF;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import edu.hitsz.aircraftwar.R;

final class PreviewSurface extends SurfaceView implements SurfaceHolder.Callback, Runnable {
    private final Bitmap background;
    private final Bitmap hero;
    private Thread renderer;

    PreviewSurface(Context context) {
        super(context);
        background = BitmapFactory.decodeResource(getResources(), R.drawable.bg);
        hero = BitmapFactory.decodeResource(getResources(), R.drawable.hero);
        getHolder().addCallback(this);
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        renderer = new Thread(this, "AircraftWar-Preview");
        renderer.start();
    }
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}
    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        boolean interrupted = false;
        while (renderer.isAlive()) {
            try {
                renderer.join();
            } catch (InterruptedException error) {
                interrupted = true;
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }
    @Override public void run() {
        Canvas canvas = getHolder().lockCanvas();
        if (canvas == null) {
            return;
        }
        try {
            float scale = Math.min(canvas.getWidth() / 512f, canvas.getHeight() / 768f);
            canvas.drawColor(Color.BLACK);
            canvas.translate((canvas.getWidth() - 512 * scale) / 2,
                    (canvas.getHeight() - 768 * scale) / 2);
            canvas.scale(scale, scale);
            canvas.drawBitmap(background, null, new RectF(0, 0, 512, 768), null);
            canvas.drawBitmap(hero, null, new RectF(206, 658, 306, 741), null);
        } finally {
            getHolder().unlockCanvasAndPost(canvas);
        }
    }
}
