package edu.hitsz.strategy;

import edu.hitsz.bullet.BaseBullet;
import edu.hitsz.bullet.EnemyBullet;
import edu.hitsz.bullet.HeroBullet;
import java.util.LinkedList;
import java.util.List;

/**
 * 实验三：环射策略（具体策略角色）
 * 策略模式 - 360度环射弹道，Boss敌机使用（20颗子弹），超级火力道具后英雄机使用
 * @author hitsz
 */
public class CircularShootStrategy implements ShootStrategy {

    //实验三：环射子弹数量
    private int bulletNum;

    public CircularShootStrategy(int bulletNum) {
        this.bulletNum = bulletNum;
    }

    @Override
    public List<BaseBullet> shoot(int x, int y, int direction, int power, boolean isHero) {
        List<BaseBullet> res = new LinkedList<>();
        //实验三：360度环射弹道
        //体验优化+提高环射子弹飞行速度
        int speed = 10;
        for (int i = 0; i < bulletNum; i++) {
            double angle = 2 * Math.PI * i / bulletNum;
            int speedX = (int) (speed * Math.sin(angle));
            int speedY = (int) (speed * Math.cos(angle));
            BaseBullet bullet;
            if (isHero) {
                bullet = new HeroBullet(x, y, speedX, speedY, power);
            } else {
                bullet = new EnemyBullet(x, y, speedX, speedY, power);
            }
            res.add(bullet);
        }
        return res;
    }
}
