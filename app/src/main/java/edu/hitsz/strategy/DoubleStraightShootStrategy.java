package edu.hitsz.strategy;

import edu.hitsz.bullet.BaseBullet;
import edu.hitsz.bullet.EnemyBullet;
import edu.hitsz.bullet.HeroBullet;
import java.util.LinkedList;
import java.util.List;

/**
 * 实验三：双排直射策略（具体策略角色）
 * 策略模式 - 双排直射弹道，精锐敌机使用
 * @author hitsz
 */
public class DoubleStraightShootStrategy implements ShootStrategy {

    @Override
    public List<BaseBullet> shoot(int x, int y, int direction, int power, boolean isHero) {
        List<BaseBullet> res = new LinkedList<>();
        //实验三：双排直射弹道
        int bulletY = y + direction * 2;
        int speedX = 0;
        //体验优化+提高双排直射子弹飞行速度
        int speedY = direction * 12;
        int shootNum = 2;
        for (int i = 0; i < shootNum; i++) {
            BaseBullet bullet;
            int bulletX = x + (i * 2 - shootNum + 1) * 15;
            if (isHero) {
                bullet = new HeroBullet(bulletX, bulletY, speedX, speedY, power);
            } else {
                bullet = new EnemyBullet(bulletX, bulletY, speedX, speedY, power);
            }
            res.add(bullet);
        }
        return res;
    }
}
