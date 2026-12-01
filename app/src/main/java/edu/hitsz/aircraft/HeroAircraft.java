package edu.hitsz.aircraft;

import edu.hitsz.bullet.BaseBullet;
import edu.hitsz.application.Playfield;
import edu.hitsz.strategy.DoubleStraightShootStrategy;
import java.util.List;

/**
 * 英雄飞机，游戏玩家操控
 * @author hitsz
 */
public class HeroAircraft extends AbstractAircraft {

    //实验五：新增英雄机初始横坐标常量
    private static final int INITIAL_LOCATION_X = Playfield.WIDTH / 2;
    //实验五：新增英雄机初始纵坐标常量
    private static final int INITIAL_LOCATION_Y = 700;
    //实验五：新增英雄机初始生命常量
    private static final int INITIAL_HP = 1500;

    // 子弹威力
    //平衡性调整+提高英雄机基础子弹威力
    private int power = 45;

    // 子弹射击方向 (向上发射：-1，向下发射：1)
    private int direction = -1;

    private HeroAircraft(int locationX, int locationY, int speedX, int speedY, int hp) {
        super(locationX, locationY, speedX, speedY, hp);
        //平衡性调整+英雄机默认改为双发直射
        this.shootStrategy = new DoubleStraightShootStrategy();
    }

    public static HeroAircraft createForGame() {
        return new HeroAircraft(INITIAL_LOCATION_X, INITIAL_LOCATION_Y, 0, 0, INITIAL_HP);
    }

    @Override
    public void forward() {
        // 英雄机由触屏输入控制。
    }

    /**
     * 通过射击产生子弹
     * @return 射击出的子弹List
     */
    @Override
    public List<BaseBullet> shoot() {
        //实验三：委托给射击策略执行，支持动态切换弹道
        return shootStrategy.shoot(locationX, locationY, direction, power, true);
    }
}
