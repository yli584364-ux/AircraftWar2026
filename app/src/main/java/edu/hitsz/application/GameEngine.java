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

final class GameEngine {
    enum Effect { HIT, SUPPLY, BOMB, BOSS_ENTER, BOSS_DEFEATED }

    interface Events {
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

    GameEngine(Difficulty difficulty, Events events, Random random) {
        this.difficulty = difficulty;
        this.events = events;
        this.random = random;
        nextBossScore = difficulty.bossThreshold;
    }

    void moveHero(float x, float y) {
        int halfWidth = (hero.getWidth() + 1) / 2;
        int halfHeight = (hero.getHeight() + 1) / 2;
        hero.setLocation(Math.max(halfWidth, Math.min(Playfield.WIDTH - halfWidth, x)),
                Math.max(halfHeight, Math.min(Playfield.HEIGHT - halfHeight, y)));
    }

    void tick() {
        if (!isAlive()) {
            return;
        }
        boolean frozen = isFrozen();
        if (frozen) {
            freezeTicks--;
        } else if (++spawnCounter >= difficulty.spawnCycle) {
            spawnCounter = 0;
            spawnEnemy();
        }

        if (!bossAlive && score >= nextBossScore) {
            enemies.add(bossFactory.createEnemy(Playfield.WIDTH / 2, 70, 3, 0, 500));
            bossAlive = true;
            nextBossScore += difficulty.bossThreshold;
            events.play(Effect.BOSS_ENTER);
        }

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

        checkBulletHits();
        checkAircraftCollision();
        if (isAlive()) {
            collectProps();
        }
        enemies.removeIf(AbstractFlyingObject::notValid);
        heroBullets.removeIf(AbstractFlyingObject::notValid);
        enemyBullets.removeIf(AbstractFlyingObject::notValid);
        props.removeIf(AbstractFlyingObject::notValid);
    }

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

    private int spawnX(Sprite sprite) {
        return sprite.width / 2 + random.nextInt(Playfield.WIDTH - sprite.width + 1);
    }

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
                    break;
                }
            }
        }
    }

    private void checkAircraftCollision() {
        for (AbstractAircraft enemy : enemies) {
            if (!enemy.notValid() && hero.crash(enemy)) {
                enemy.vanish();
                hero.decreaseHp(hero.getHp());
                return;
            }
        }
    }

    private void collectProps() {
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
                freezeTicks = FreezeProp.DURATION_TICKS;
            } else {
                prop.activate(hero);
            }
            events.play(Effect.SUPPLY);
            prop.vanish();
        }
    }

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

    private void reward(AbstractAircraft enemy) {
        score += 10;
        int x = enemy.getLocationX();
        int y = enemy.getLocationY();
        if (enemy instanceof BossEnemy) {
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

    int getScore() {
        return score;
    }

    boolean isAlive() {
        return hero.getHp() > 0;
    }

    boolean isFrozen() {
        return freezeTicks > 0;
    }

    boolean hasBoss() {
        return bossAlive;
    }
}
