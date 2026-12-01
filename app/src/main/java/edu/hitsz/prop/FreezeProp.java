package edu.hitsz.prop;

import edu.hitsz.aircraft.HeroAircraft;
import edu.hitsz.application.Playfield;

/**
 * 冻结道具
 * 英雄机拾取后冻结所有敌机
 * @author hitsz
 */
public class FreezeProp extends AbstractProp {
    public static final int DURATION_TICKS = 100;

    public FreezeProp(int locationX, int locationY, int speedX, int speedY) {
        super(locationX, locationY, speedX, speedY);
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
    public void activate(HeroAircraft hero) {
        // 冻结作用于整局游戏，由 GameEngine 处理。
    }
}
