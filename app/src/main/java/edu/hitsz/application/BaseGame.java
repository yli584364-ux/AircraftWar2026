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

/**
 * 游戏画面和帧循环的入口。Surface 回调负责管理画布，工作线程负责推进引擎和绘制。
 * 触摸回调只发布新的目标点，飞行物集合由游戏循环统一修改。
 */
final class BaseGame extends SurfaceView implements SurfaceHolder.Callback, Runnable {
    /** GameActivity 实现此接口，接收引擎音效事件、每帧进度和本机结束通知。 */
    interface Listener extends GameEngine.Events {
        /** 本机阵亡后通知页面处理结算，参数是最后一帧的分数。 */
        void gameOver(int score);
        /** 本帧逻辑更新后报告同一时刻的分数和生命值，联机时由页面转交给网络线程。 */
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

    /**
     * 创建本局的规则引擎，缓存难度背景与飞行物图片，设置文字样式并注册 Surface 回调。
     * @param context 提供 Android 视图环境和资源。
     * @param difficulty 控制背景和敌机生成、射击等参数。
     * @param listener 负责接收本机进度、游戏结束和音效通知。
     */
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

    /** 由页面设置是否允许推进对局。开启时还需满足画布条件，关闭时等待绘制线程退出。 */
    void setActive(boolean active) {
        this.active = active;
        if (active) {
            startWorker();
        } else {
            stopWorker();
        }
    }

    /** 返回场上是否存在 Boss，供页面在游戏恢复时选择对应的背景音乐。 */
    boolean hasBoss() {
        return engine.hasBoss();
    }

    /** 系统创建绘图表面后标记可用。首次启动还要等 surfaceChanged 提供实际尺寸。 */
    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
    }

    /**
     * 首次取得尺寸或画布属性发生变化时，重算逻辑画面到屏幕的比例与居中偏移。
     * 画面使用统一的缩放比例，触摸处理再用同一个视口做逆变换。
     */
    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        // 宽高分别计算可容纳的比例，取较小者保证整个 512×768 逻辑区域都在屏幕内。
        float scale = Math.min((float) width / Playfield.WIDTH, (float) height / Playfield.HEIGHT);
        viewport = new Viewport(scale, (width - Playfield.WIDTH * scale) / 2,
                (height - Playfield.HEIGHT * scale) / 2);
        startWorker();
        // 暂停时没有持续绘制的线程。尺寸变化后补画一次当前场景，不推进游戏时间。
        if (worker == null) {
            drawFrame();
        }
    }

    /** 在绘图表面失效之前停止并等待工作线程，随后丢弃旧视口，防止继续访问旧画布。 */
    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
        stopWorker();
        viewport = null;
    }

    /**
     * 当页面允许运行且画布和尺寸都就绪时启动唯一的绘制线程。
     * 页面恢复和画布变化都能触发此检查，已有线程或本机已结束时跳过。
     */
    private void startWorker() {
        if (surfaceReady && active && viewport != null && worker == null && !finished) {
            running = true;
            worker = new Thread(this, "AircraftWar-Render");
            worker.start();
        }
    }

    /**
     * 请求渲染循环退出，并等待它彻底停止后再清除线程引用。
     * 若等待者本身被中断，先确保工作线程停止，再恢复等待者的中断标志。
     */
    private void stopWorker() {
        running = false;
        if (worker == null) {
            return;
        }
        // 中断可让正在等待下一帧的线程提前醒来；正在绘制的帧仍要执行完画布释放逻辑。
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

    /**
     * 按目标 40 毫秒一帧循环处理触摸、推进规则、发布进度并绘图。
     * 本机阵亡时发布最后一帧并通知页面，然后返回，联机通信由独立线程继续。
     */
    @Override
    public void run() {
        while (running) {
            long start = SystemClock.uptimeMillis();
            Target target = touchTarget;
            if (target != null) {
                engine.moveHero(target.x, target.y);
            }
            // tick 统一完成移动、碰撞与计分。紧随其后的进度回调也会包含生命归零的最后一帧。
            engine.tick();
            listener.progress(engine.getScore(), engine.hero.getHp());
            backgroundOffset = (backgroundOffset + 1) % Playfield.HEIGHT;
            drawFrame();
            if (!engine.isAlive()) {
                finished = true;
                listener.gameOver(engine.getScore());
                return;
            }
            // 从目标帧时长中扣除本帧实际工作耗时。若本帧已经超时，直接进入下一帧。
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

    /**
     * 从 SurfaceHolder 取得画布，按背景、子弹、敌机、道具、英雄机和状态文字的顺序绘制。
     * 没有视口或暂时拿不到画布时跳过本次绘制，已锁定的画布始终由 finally 提交释放。
     */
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
            // 锁定成功后必须归还同一块画布，否则后续帧可能无法继续绘制。
            holder.unlockCanvasAndPost(canvas);
        }
    }

    /** 把一张背景图画到指定逻辑纵坐标。每帧上下各画一张，相差一个画面高度，实现连续滚动。 */
    private void drawBackground(Canvas canvas, int top) {
        destination.set(0, top, Playfield.WIDTH, top + Playfield.HEIGHT);
        canvas.drawBitmap(bitmaps.background, null, destination, sprites);
    }

    /** 遍历当前图层的飞行物。飞机、子弹和道具共享基类，可复用同一套绘制流程。 */
    private void drawObjects(Canvas canvas, Iterable<? extends AbstractFlyingObject> objects) {
        for (AbstractFlyingObject object : objects) {
            drawSprite(canvas, object);
        }
    }

    /**
     * 把对象的中心坐标转换成图片左上角和目标矩形，再从缓存中取图绘制。
     * 矩形尺寸来自飞行物逻辑宽高，使图片位置与碰撞判定使用同一坐标系。
     */
    private void drawSprite(Canvas canvas, AbstractFlyingObject object) {
        float left = object.getLocationX() - object.getWidth() / 2f;
        float top = object.getLocationY() - object.getHeight() / 2f;
        destination.set(left, top, left + object.getWidth(), top + object.getHeight());
        canvas.drawBitmap(bitmaps.get(object.getSprite()), null, destination, sprites);
    }

    /**
     * 在触摸按下或移动时将屏幕坐标转换为逻辑目标点，供渲染线程在下一帧读取。
     * @return 始终返回 true，以便从按下开始持续收到同一次手势的移动和抬起事件。
     */
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        Viewport area = viewport;
        int action = event.getActionMasked();
        if (area != null && (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE)) {
            // 绘制时先建立偏移和缩放；反算时先减掉留白，再除以缩放比例。边界裁剪由 moveHero 负责。
            touchTarget = new Target((event.getX() - area.left) / area.scale,
                    (event.getY() - area.top) / area.scale);
        } else if (action == MotionEvent.ACTION_UP) {
            performClick();
        }
        return true;
    }

    /** 抬手时转交父类执行标准点击处理，让系统的点击监听和无障碍机制也能收到事件。 */
    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    /** 不可变的视口参数，把比例和偏移一起发布，避免跨线程读到不同尺寸下的混合值。 */
    private record Viewport(float scale, float left, float top) {}
    /** 记录最近一次触摸对应的逻辑坐标。渲染线程每帧读取一次，避免直接跨线程移动飞机。 */
    private record Target(float x, float y) {}
}
