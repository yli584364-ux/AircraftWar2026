package edu.hitsz.basic;

import edu.hitsz.aircraft.*;
import edu.hitsz.bullet.EnemyBullet;
import edu.hitsz.bullet.HeroBullet;
import edu.hitsz.prop.*;

import java.util.Map;

public enum Sprite {
    HERO(100, 83), MOB(75, 50), ELITE(105, 68), SHARP(105, 68), ACE(100, 83),
    BOSS(300, 200), HERO_BULLET(10, 25), ENEMY_BULLET(10, 18),
    BLOOD(33, 30), BULLET(35, 33), BULLET_PLUS(34, 34), BOMB(34, 34), FREEZE(35, 35);

    private static final Map<Class<?>, Sprite> BY_TYPE = Map.ofEntries(
            Map.entry(HeroAircraft.class, HERO), Map.entry(MobEnemy.class, MOB),
            Map.entry(EliteEnemy.class, ELITE), Map.entry(SharpEnemy.class, SHARP),
            Map.entry(ElitePlusEnemy.class, SHARP), Map.entry(EliteProEnemy.class, ACE),
            Map.entry(AceEnemy.class, ACE), Map.entry(BossEnemy.class, BOSS),
            Map.entry(HeroBullet.class, HERO_BULLET), Map.entry(EnemyBullet.class, ENEMY_BULLET),
            Map.entry(BloodProp.class, BLOOD), Map.entry(BulletProp.class, BULLET),
            Map.entry(BulletPlusProp.class, BULLET_PLUS), Map.entry(BombProp.class, BOMB),
            Map.entry(FreezeProp.class, FREEZE));

    public final int width;
    public final int height;

    Sprite(int width, int height) {
        this.width = width;
        this.height = height;
    }

    static Sprite forObject(AbstractFlyingObject object) {
        Sprite sprite = BY_TYPE.get(object.getClass());
        if (sprite == null) {
            throw new IllegalArgumentException("Missing sprite: " + object.getClass().getName());
        }
        return sprite;
    }
}
