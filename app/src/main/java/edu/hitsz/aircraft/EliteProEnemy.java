package edu.hitsz.aircraft;

import edu.hitsz.application.Playfield;
import edu.hitsz.bullet.BaseBullet;
import edu.hitsz.strategy.ScatterShootStrategy;
import java.util.List;

/**
 * 精英Pro敌机
 * 可射击、最强的精英敌机
 * @author hitsz
 */
public class EliteProEnemy extends AbstractAircraft {

    // 子弹威力
    private int power = 50;

    public EliteProEnemy(int locationX, int locationY, int speedX, int speedY, int hp) {
        super(locationX, locationY, speedX, speedY, hp);
        //实验三：设置散射策略
        this.shootStrategy = new ScatterShootStrategy();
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
        //实验三：委托给射击策略执行（散射）
        return shootStrategy.shoot(locationX, locationY, 1, power, false);
    }
}
