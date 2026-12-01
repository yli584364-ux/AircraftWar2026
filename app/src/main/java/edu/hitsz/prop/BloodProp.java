package edu.hitsz.prop;

import edu.hitsz.aircraft.HeroAircraft;
import edu.hitsz.application.Playfield;

/**
 * 加血道具
 * 英雄机拾取后恢复一定血量
 * @author hitsz
 */
public class BloodProp extends AbstractProp {

    // 恢复的血量
    private int healAmount = 100;

    public BloodProp(int locationX, int locationY, int speedX, int speedY) {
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
        // 恢复血量，但不超过最大血量
        int currentHp = hero.getHp();
        int maxHp = hero.getMaxHp();
        int newHp = Math.min(currentHp + healAmount, maxHp);
        hero.setHp(newHp);
        System.out.println("BloodProp active! HP restored by " + (newHp - currentHp));
    }
}
