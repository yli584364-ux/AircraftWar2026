package edu.hitsz.application;

import edu.hitsz.aircraft.*;
import edu.hitsz.basic.AbstractFlyingObject;
import edu.hitsz.basic.Sprite;
import edu.hitsz.bullet.BaseBullet;
import edu.hitsz.factory.*;
import edu.hitsz.prop.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 维护一局游戏的本机状态。由 BaseGame 每帧调用 tick，完成生成、移动、碰撞、计分和清理。
 * 联机时每台设备独立推进本机规则，外层读取分数和生命值进行同步。
 */
final class GameEngine {
    /** 可能触发音效或背景音乐切换的游戏事件。 */
    enum Effect { HIT, SUPPLY, BOMB, BOSS_ENTER, BOSS_DEFEATED }

    /** 将规则层的事件通知给页面，具体声音资源和播放时机由页面决定。 */
    interface Events {
        /** 报告本帧发生的一个事件，例如击中敌机、拾取补给或 Boss 被击败。 */
        void play(Effect effect);
    }

    final HeroAircraft hero = HeroAircraft.createForGame();
    final List<AbstractAircraft> enemies = new ArrayList<>();
    final List<BaseBullet> heroBullets = new ArrayList<>();
    final List<BaseBullet> enemyBullets = new ArrayList<>();
    final List<AbstractProp> props = new ArrayList<>();

    private final EnemyFactory mobFactory = new MobEnemyFactory();
    private final EnemyFactory eliteFactory = new EliteEnemyFactory();
    private final EnemyFactory sharpFactory = new SharpEnemyFactory();
    private final EnemyFactory aceFactory = new AceEnemyFactory();
    private final EnemyFactory bossFactory = new BossEnemyFactory();

    private final Difficulty difficulty;
    private final Events events;
    private final Random random;
    private int spawnCounter;
    private int heroShootCounter;
    private int enemyShootCounter;
    private int nextBossScore;
    private int freezeTicks;
    private int score;
    private boolean bossAlive;

    /**
     * 初始化一局游戏，并将第一次出现 Boss 所需的分数设为当前难度的阈值。
     * @param difficulty 决定生成周期、射击周期、敌机上限和 Boss 阈值。
     * @param events 接收游戏事件的回调对象。
     * @param random 为普通敌机生成和部分掉落判定提供随机数。
     */
    GameEngine(Difficulty difficulty, Events events, Random random) {
        this.difficulty = difficulty;
        this.events = events;
        this.random = random;
        nextBossScore = difficulty.bossThreshold;
    }

    /**
     * 将触摸目标限制在英雄机能完整显示的区域内，随后更新飞机的中心位置。
     * @param x 已经换算到逻辑画布的横坐标。
     * @param y 已经换算到逻辑画布的纵坐标。
     */
    void moveHero(float x, float y) {
        // 半宽、半高向上取整，避免尺寸为奇数的图片贴边时仍有部分落在画面外。
        int halfWidth = (hero.getWidth() + 1) / 2;
        int halfHeight = (hero.getHeight() + 1) / 2;
        hero.setLocation(Math.max(halfWidth, Math.min(Playfield.WIDTH - halfWidth, x)),
                Math.max(halfHeight, Math.min(Playfield.HEIGHT - halfHeight, y)));
    }

    /**
     * 推进一帧游戏。先处理生成与射击，再更新各对象位置，最后判定碰撞、拾取和清理。
     * 本机死亡后停止推进，确保等待联机结算时本机分数不会继续变化。
     */
    void tick() {
        if (!isAlive()) {
            return;
        }
        boolean frozen = isFrozen();
        // 冻结期间暂停普通敌机生成、敌机射击和移动，已发射的子弹与掉落道具仍会前进。
        if (frozen) {
            freezeTicks--;
        } else if (++spawnCounter >= difficulty.spawnCycle) {
            spawnCounter = 0;
            spawnEnemy();
        }

        // 只有场上没有 Boss 时才检查分数阈值。每次生成后提高下一次门槛。
        if (!bossAlive && score >= nextBossScore) {
            enemies.add(bossFactory.createEnemy(Playfield.WIDTH / 2, 70, 3, 0, 500));
            bossAlive = true;
            nextBossScore += difficulty.bossThreshold;
            events.play(Effect.BOSS_ENTER);
        }

        // 英雄机每 6 个逻辑帧射击一次。在每帧 40 毫秒的目标节奏下约为 240 毫秒。
        if (++heroShootCounter >= 6) {
            heroShootCounter = 0;
            heroBullets.addAll(hero.shoot());
        }
        if (!frozen && ++enemyShootCounter >= difficulty.shootCycle) {
            enemyShootCounter = 0;
            for (AbstractAircraft enemy : enemies) {
                enemyBullets.addAll(enemy.shoot());
            }
        }

        heroBullets.forEach(AbstractFlyingObject::forward);
        enemyBullets.forEach(AbstractFlyingObject::forward);
        if (!frozen) {
            enemies.forEach(AbstractFlyingObject::forward);
        }
        props.forEach(AbstractFlyingObject::forward);

        // 先处理子弹命中，再检测仍存活的敌机是否撞上英雄机。阵亡后跳过道具拾取。
        checkBulletHits();
        checkAircraftCollision();
        if (isAlive()) {
            collectProps();
        }
        // 碰撞阶段只标记对象失效，遍历结束后再集中移除，避免迭代时改动集合结构。
        enemies.removeIf(AbstractFlyingObject::notValid);
        heroBullets.removeIf(AbstractFlyingObject::notValid);
        enemyBullets.removeIf(AbstractFlyingObject::notValid);
        props.removeIf(AbstractFlyingObject::notValid);
    }

    /**
     * 达到生成周期时尝试创建一架敌机。场上敌机数量达到当前难度上限时跳过。
     * 随机区间依次对应普通、精英、精锐、王牌敌机，概率分别为 40%、25%、20%、15%。
     */
    private void spawnEnemy() {
        if (enemies.size() >= difficulty.enemyLimit) {
            return;
        }
        int roll = random.nextInt(100);
        int y = random.nextInt(Playfield.HEIGHT / 20);
        if (roll < 40) {
            enemies.add(mobFactory.createEnemy(spawnX(Sprite.MOB), y, 0, 10, 30));
        } else if (roll < 65) {
            enemies.add(eliteFactory.createEnemy(spawnX(Sprite.ELITE), y, random.nextInt(3) - 1, 8, 60));
        } else if (roll < 85) {
            enemies.add(sharpFactory.createEnemy(spawnX(Sprite.SHARP), y, random.nextInt(5) - 2, 7, 80));
        } else {
            enemies.add(aceFactory.createEnemy(spawnX(Sprite.ACE), y, random.nextInt(5) - 2, 6, 100));
        }
    }

    /** 根据图片宽度随机选取敌机中心横坐标，使初始位置尽量避开左右边界。 */
    private int spawnX(Sprite sprite) {
        return sprite.width / 2 + random.nextInt(Playfield.WIDTH - sprite.width + 1);
    }

    /**
     * 分别检测敌方子弹对英雄机、英雄子弹对敌机的命中。
     * 对失效对象跳过碰撞，并且仅在本次命中导致敌机失效时调用 reward 计分。
     */
    private void checkBulletHits() {
        for (BaseBullet bullet : enemyBullets) {
            if (!bullet.notValid() && hero.crash(bullet)) {
                hero.decreaseHp(bullet.getPower());
                bullet.vanish();
                events.play(Effect.HIT);
            }
        }
        for (BaseBullet bullet : heroBullets) {
            if (bullet.notValid()) {
                continue;
            }
            for (AbstractAircraft enemy : enemies) {
                if (!enemy.notValid() && enemy.crash(bullet)) {
                    enemy.decreaseHp(bullet.getPower());
                    bullet.vanish();
                    events.play(Effect.HIT);
                    if (enemy.notValid()) {
                        reward(enemy);
                    }
                    // 这一发子弹已经消耗。即使多架敌机重叠，也只能命中遍历时遇到的第一架。
                    break;
                }
            }
        }
    }

    /** 单独检查两机相撞。即使画面上没有英雄子弹，也要让相撞的敌机消失并清空英雄机生命。 */
    private void checkAircraftCollision() {
        for (AbstractAircraft enemy : enemies) {
            if (!enemy.notValid() && hero.crash(enemy)) {
                enemy.vanish();
                hero.decreaseHp(hero.getHp());
                return;
            }
        }
    }

    /**
     * 检查与英雄机重叠的有效道具。炸弹和冻结影响整局，其他道具直接作用于英雄机。
     * 拾取后发出补给事件并让道具失效，防止下一帧重复触发。
     */
    private void collectProps() {
        // 炸弹可能击毁敌机并新增掉落。只遍历本次拾取开始时已有的道具，新增道具留到下一帧。
        int available = props.size();
        for (int i = 0; i < available; i++) {
            AbstractProp prop = props.get(i);
            if (prop.notValid() || !hero.crash(prop)) {
                continue;
            }
            if (prop instanceof BombProp) {
                explode((BombProp) prop);
                events.play(Effect.BOMB);
            } else if (prop instanceof FreezeProp) {
                // 再次拾取时把冻结时间重置为完整持续帧数。
                freezeTicks = FreezeProp.DURATION_TICKS;
            } else {
                prop.activate(hero);
            }
            events.play(Effect.SUPPLY);
            prop.vanish();
        }
    }

    /**
     * 把当前有效的敌机和敌方子弹注册为炸弹观察者，触发一次爆炸。
     * 保留爆炸前仍有效的敌机列表，爆炸后只给新失效的目标计分，避免重复奖励。
     */
    private void explode(BombProp bomb) {
        List<AbstractAircraft> targets = new ArrayList<>();
        for (AbstractAircraft enemy : enemies) {
            if (!enemy.notValid()) {
                bomb.addObserver(enemy);
                targets.add(enemy);
            }
        }
        for (BaseBullet bullet : enemyBullets) {
            if (!bullet.notValid()) {
                bomb.addObserver(bullet);
            }
        }
        bomb.activate(hero);
        for (AbstractAircraft enemy : targets) {
            if (enemy.notValid()) {
                reward(enemy);
            }
        }
    }

    /**
     * 处理被子弹或炸弹击毁的敌机。每架增加 10 分，按敌机类型决定掉落数量和类型。
     * 击败 Boss 后还要清除存活标志，并通知页面恢复普通背景音乐。
     */
    private void reward(AbstractAircraft enemy) {
        score += 10;
        int x = enemy.getLocationX();
        int y = enemy.getLocationY();
        if (enemy instanceof BossEnemy) {
            // 在击毁点左、中、右各放一个随机道具，避免三个补给完全重叠。
            for (int i = -1; i <= 1; i++) {
                props.add(PropFactory.createRandomProp(x + i * 30, y, 0, 3));
            }
            bossAlive = false;
            events.play(Effect.BOSS_DEFEATED);
        } else if (enemy instanceof SharpEnemy && random.nextDouble() < 0.5) {
            props.add(PropFactory.createRandomPropWithoutFreeze(x, y, 0, 3));
        } else if (enemy instanceof AceEnemy && random.nextDouble() < 0.6) {
            props.add(PropFactory.createRandomProp(x, y, 0, 3));
        } else if (enemy instanceof EliteEnemy && random.nextDouble() < 0.3) {
            props.add(PropFactory.createProp(random.nextInt(3) + 1, x, y, 0, 3));
        }
    }

    /** 读取本机累计得分，供画面绘制、联机进度上报和最终结算使用。 */
    int getScore() {
        return score;
    }

    /** 用英雄机剩余生命判断本机是否仍可继续游戏。对战的最终胜负另由服务器裁决。 */
    boolean isAlive() {
        return hero.getHp() > 0;
    }

    /** 检查是否还有冻结帧数，供本帧的敌机行为判断和画面提示使用。 */
    boolean isFrozen() {
        return freezeTicks > 0;
    }

    /** 返回 Boss 的在场标志。页面在暂停恢复后可据此选回正确的背景音乐。 */
    boolean hasBoss() {
        return bossAlive;
    }
}
