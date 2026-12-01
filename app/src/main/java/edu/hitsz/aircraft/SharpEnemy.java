package edu.hitsz.aircraft;

import edu.hitsz.application.Playfield;
import edu.hitsz.bullet.BaseBullet;
import edu.hitsz.strategy.DoubleStraightShootStrategy;
import java.util.List;

/**
 * 精锐敌机
 * 实验二：可射击双排子弹、可左右移动、可掉落4种道具（不含冰冻）
 * Modified: 3/31 - 实验二新增
 * @author hitsz
 */
public class SharpEnemy extends AbstractAircraft {

    // 子弹威力
    private int power = 20;

    public SharpEnemy(int locationX, int locationY, int speedX, int speedY, int hp) {
        super(locationX, locationY, speedX, speedY, hp);
        //实验三：设置双排直射策略
        this.shootStrategy = new DoubleStraightShootStrategy();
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
        //实验三：委托给射击策略执行（双排直射）
        return shootStrategy.shoot(locationX, locationY, 1, power, false);
    }
}
