package edu.hitsz.aircraft;

import edu.hitsz.bullet.BaseBullet;
import edu.hitsz.application.Playfield;
import edu.hitsz.strategy.CircularShootStrategy;
import java.util.List;

/**
 * Boss敌机
 * 实验三：环射弹道，单次同时发射20颗子弹，悬浮于界面上方仅左右移动
 * @author hitsz
 */
public class BossEnemy extends AbstractAircraft {

    // 子弹威力
    private int power = 50;

    public BossEnemy(int locationX, int locationY, int speedX, int speedY, int hp) {
        super(locationX, locationY, speedX, speedY, hp);
        //实验三：设置环射策略，发射20颗子弹
        this.shootStrategy = new CircularShootStrategy(20);
    }

    @Override
    public void forward() {
        //实验三：Boss敌机仅左右移动，不向下移动
        locationX += speedX;
        int edge = getWidth() / 2;
        if (locationX <= edge || locationX >= Playfield.WIDTH - edge) {
            locationX = Math.max(edge, Math.min(Playfield.WIDTH - edge, locationX));
            speedX = -speedX;
        }
    }

    @Override
    public List<BaseBullet> shoot() {
        //实验三：委托给射击策略执行（环射20颗）
        return shootStrategy.shoot(locationX, locationY, 1, power, false);
    }
}
