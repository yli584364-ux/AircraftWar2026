package edu.hitsz.prop;

import edu.hitsz.aircraft.HeroAircraft;
import edu.hitsz.application.Playfield;
import edu.hitsz.strategy.ScatterShootStrategy;

/**
 * 火力道具
 * 英雄机拾取后增强火力
 * @author hitsz
 */
public class BulletProp extends AbstractProp {

    public BulletProp(int locationX, int locationY, int speedX, int speedY) {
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
        //实验三：火力道具生效，英雄机切换为散射弹道
        hero.setShootStrategy(new ScatterShootStrategy());
        System.out.println("FireSupply active! 英雄机弹道切换为散射");
    }
}
