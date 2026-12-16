package edu.hitsz.application;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import edu.hitsz.basic.AbstractFlyingObject;

import java.util.Random;

final class BaseGame extends SurfaceView implements SurfaceHolder.Callback, Runnable {
    interface Listener extends GameEngine.Events {
        void gameOver(int score);
        void progress(int score, int hp);
    }

    private static final long FRAME_MS = 40;
    private final Difficulty difficulty;
    private final GameEngine engine;
    private final Listener listener;
    private final BitmapStore bitmaps;
    private final Paint sprites = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint hud = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF destination = new RectF();
    private volatile boolean running;
    private volatile boolean finished;
    private volatile Viewport viewport;
    private volatile Target touchTarget;
    private boolean surfaceReady;
    private boolean active;
    private Thread worker;
    private int backgroundOffset;

    BaseGame(Context context, Difficulty difficulty, Listener listener) {
        super(context);
        this.difficulty = difficulty;
        this.listener = listener;
        engine = new GameEngine(difficulty, listener, new Random());
        bitmaps = new BitmapStore(context.getResources(), difficulty);
        hud.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        hud.setTextSize(21);
        hud.setColor(Color.WHITE);
        hud.setShadowLayer(3, 0, 1, Color.BLACK);
        getHolder().addCallback(this);
    }

    void setActive(boolean active) {
        this.active = active;
        if (active) {
            startWorker();
        } else {
            stopWorker();
        }
    }

    boolean hasBoss() {
        return engine.hasBoss();
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        float scale = Math.min((float) width / Playfield.WIDTH, (float) height / Playfield.HEIGHT);
        viewport = new Viewport(scale, (width - Playfield.WIDTH * scale) / 2,
                (height - Playfield.HEIGHT * scale) / 2);
        startWorker();
        if (worker == null) {
            drawFrame();
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
        stopWorker();
        viewport = null;
    }

    private void startWorker() {
        if (surfaceReady && active && viewport != null && worker == null && !finished) {
            running = true;
            worker = new Thread(this, "AircraftWar-Render");
            worker.start();
        }
    }

    private void stopWorker() {
        running = false;
        if (worker == null) {
            return;
        }
        worker.interrupt();
        boolean interrupted = false;
        while (worker.isAlive()) {
            try {
                worker.join();
            } catch (InterruptedException exception) {
                interrupted = true;
            }
        }
        worker = null;
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void run() {
        while (running) {
            long start = SystemClock.uptimeMillis();
            Target target = touchTarget;
            if (target != null) {
                engine.moveHero(target.x, target.y);
            }
            engine.tick();
            listener.progress(engine.getScore(), engine.hero.getHp());
            backgroundOffset = (backgroundOffset + 1) % Playfield.HEIGHT;
            drawFrame();
            if (!engine.isAlive()) {
                finished = true;
                listener.gameOver(engine.getScore());
                return;
            }
            long delay = FRAME_MS - (SystemClock.uptimeMillis() - start);
            if (delay > 0) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException exception) {
                    return;
                }
            }
        }
    }

    private void drawFrame() {
        Viewport area = viewport;
        if (area == null) {
            return;
        }
        SurfaceHolder holder = getHolder();
        Canvas canvas = holder.lockCanvas();
        if (canvas == null) {
            return;
        }
        try {
            canvas.drawColor(Color.rgb(12, 20, 27));
            canvas.save();
            canvas.translate(area.left, area.top);
            canvas.scale(area.scale, area.scale);
            canvas.clipRect(0, 0, Playfield.WIDTH, Playfield.HEIGHT);
            drawBackground(canvas, backgroundOffset - Playfield.HEIGHT);
            drawBackground(canvas, backgroundOffset);
            drawObjects(canvas, engine.heroBullets);
            drawObjects(canvas, engine.enemyBullets);
            drawObjects(canvas, engine.enemies);
            drawObjects(canvas, engine.props);
            drawSprite(canvas, engine.hero);
            canvas.drawText(difficulty.displayName + "    分数 " + engine.getScore()
                    + "    生命 " + Math.max(0, engine.hero.getHp()), 16, 30, hud);
            if (engine.isFrozen()) {
                canvas.drawText("敌机冻结", 16, 58, hud);
            }
            canvas.restore();
        } finally {
            holder.unlockCanvasAndPost(canvas);
        }
    }

    private void drawBackground(Canvas canvas, int top) {
        destination.set(0, top, Playfield.WIDTH, top + Playfield.HEIGHT);
        canvas.drawBitmap(bitmaps.background, null, destination, sprites);
    }

    private void drawObjects(Canvas canvas, Iterable<? extends AbstractFlyingObject> objects) {
        for (AbstractFlyingObject object : objects) {
            drawSprite(canvas, object);
        }
    }

    private void drawSprite(Canvas canvas, AbstractFlyingObject object) {
        float left = object.getLocationX() - object.getWidth() / 2f;
        float top = object.getLocationY() - object.getHeight() / 2f;
        destination.set(left, top, left + object.getWidth(), top + object.getHeight());
        canvas.drawBitmap(bitmaps.get(object.getSprite()), null, destination, sprites);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        Viewport area = viewport;
        int action = event.getActionMasked();
        if (area != null && (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE)) {
            touchTarget = new Target((event.getX() - area.left) / area.scale,
                    (event.getY() - area.top) / area.scale);
        } else if (action == MotionEvent.ACTION_UP) {
            performClick();
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private record Viewport(float scale, float left, float top) {}
    private record Target(float x, float y) {}
}
