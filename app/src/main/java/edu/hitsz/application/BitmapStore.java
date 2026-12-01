package edu.hitsz.application;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import edu.hitsz.aircraftwar.R;
import edu.hitsz.basic.Sprite;

import java.util.EnumMap;

final class BitmapStore {
    final Bitmap background;
    private final EnumMap<Sprite, Bitmap> bitmaps = new EnumMap<>(Sprite.class);

    BitmapStore(Resources resources, Difficulty difficulty) {
        int backgroundId = switch (difficulty) {
            case EASY -> R.drawable.bg;
            case NORMAL -> R.drawable.bg2;
            case HARD -> R.drawable.bg3;
        };
        background = BitmapFactory.decodeResource(resources, backgroundId);
        for (Sprite sprite : Sprite.values()) {
            int resourceId = switch (sprite) {
                case HERO -> R.drawable.hero;
                case MOB -> R.drawable.mob;
                case ELITE -> R.drawable.elite;
                case SHARP -> R.drawable.elite_plus;
                case ACE -> R.drawable.elite_pro;
                case BOSS -> R.drawable.boss;
                case HERO_BULLET -> R.drawable.bullet_hero;
                case ENEMY_BULLET -> R.drawable.bullet_enemy;
                case BLOOD -> R.drawable.prop_blood;
                case BULLET -> R.drawable.prop_bullet;
                case BULLET_PLUS -> R.drawable.prop_bullet_plus;
                case BOMB -> R.drawable.prop_bomb;
                case FREEZE -> R.drawable.prop_freeze;
            };
            bitmaps.put(sprite, BitmapFactory.decodeResource(resources, resourceId));
        }
    }

    Bitmap get(Sprite sprite) {
        return bitmaps.get(sprite);
    }
}
