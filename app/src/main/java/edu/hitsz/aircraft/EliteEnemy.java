package edu.hitsz.aircraft;

import edu.hitsz.application.Playfield;
import edu.hitsz.bullet.BaseBullet;
import edu.hitsz.strategy.StraightShootStrategy;
import java.util.List;

/**
 * 精英敌机
 * 可射击、可掉落道具
 * @author hitsz
 */
public class EliteEnemy extends AbstractAircraft {

    // 子弹威力
    private int power = 30;

    public EliteEnemy(int locationX, int locationY, int speedX, int speedY, int hp) {
        super(locationX, locationY, speedX, speedY, hp);
        //实验三：设置单排直射策略
        this.shootStrategy = new StraightShootStrategy();
    }

    @Override
    public void forward() {
        super.forward();
        // 判定 y 轴向下飞行出界
        if (locationY >= Playfield.HEIGHT) {
            vanish();
        }
    }

    @Override
    public List<BaseBullet> shoot() {
        //实验三：委托给射击策略执行（单排直射）
        return shootStrategy.shoot(locationX, locationY, 1, power, false);
    }
}
