package edu.hitsz.strategy;

import edu.hitsz.bullet.BaseBullet;
import edu.hitsz.bullet.EnemyBullet;
import edu.hitsz.bullet.HeroBullet;
import java.util.LinkedList;
import java.util.List;

/**
 * 实验三：散射策略（具体策略角色）
 * 策略模式 - 扇形散射弹道，王牌敌机使用，火力道具后英雄机使用
 * @author hitsz
 */
public class ScatterShootStrategy implements ShootStrategy {

    @Override
    public List<BaseBullet> shoot(int x, int y, int direction, int power, boolean isHero) {
        List<BaseBullet> res = new LinkedList<>();
        //实验三：扇形散射弹道（3颗子弹）
        int bulletY = y + direction * 2;
        //体验优化+提高散射子弹飞行速度
        int baseSpeedY = direction * 11;
        // 左侧子弹：向左飞行
        if (isHero) {
            res.add(new HeroBullet(x - 20, bulletY, -3, baseSpeedY, power));
            res.add(new HeroBullet(x, bulletY, 0, baseSpeedY, power));
            res.add(new HeroBullet(x + 20, bulletY, 3, baseSpeedY, power));
        } else {
            res.add(new EnemyBullet(x - 20, bulletY, -3, baseSpeedY, power));
            res.add(new EnemyBullet(x, bulletY, 0, baseSpeedY, power));
            res.add(new EnemyBullet(x + 20, bulletY, 3, baseSpeedY, power));
        }
        return res;
    }
}
