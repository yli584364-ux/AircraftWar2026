package edu.hitsz.strategy;

import edu.hitsz.bullet.BaseBullet;
import edu.hitsz.bullet.EnemyBullet;
import edu.hitsz.bullet.HeroBullet;
import java.util.LinkedList;
import java.util.List;

/**
 * 实验三：直射策略（具体策略角色）
 * 策略模式 - 单排直射弹道，精英敌机和英雄机默认使用
 * @author hitsz
 */
public class StraightShootStrategy implements ShootStrategy {

    @Override
    public List<BaseBullet> shoot(int x, int y, int direction, int power, boolean isHero) {
        List<BaseBullet> res = new LinkedList<>();
        //实验三：单排直射弹道
        int bulletY = y + direction * 2;
        int speedX = 0;
        //体验优化+提高直射子弹飞行速度
        int speedY = direction * 12;
        BaseBullet bullet;
        if (isHero) {
            bullet = new HeroBullet(x, bulletY, speedX, speedY, power);
        } else {
            bullet = new EnemyBullet(x, bulletY, speedX, speedY, power);
        }
        res.add(bullet);
        return res;
    }
}
