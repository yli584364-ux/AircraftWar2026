package edu.hitsz.prop;

import edu.hitsz.aircraft.HeroAircraft;
import edu.hitsz.application.Playfield;
import edu.hitsz.strategy.CircularShootStrategy;

/**
 * 超级火力道具
 * 英雄机拾取后大幅增强火力
 * @author hitsz
 */
public class BulletPlusProp extends AbstractProp {

    public BulletPlusProp(int locationX, int locationY, int speedX, int speedY) {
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
        //实验三：超级火力道具生效，英雄机切换为环射弹道
        hero.setShootStrategy(new CircularShootStrategy(20));
        System.out.println("FirePlusSupply active! 英雄机弹道切换为环射");
    }
}
