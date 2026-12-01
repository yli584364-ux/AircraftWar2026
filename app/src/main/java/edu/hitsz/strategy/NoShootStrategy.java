package edu.hitsz.strategy;

import edu.hitsz.bullet.BaseBullet;
import java.util.LinkedList;
import java.util.List;

/**
 * 实验三：不发射策略（具体策略角色）
 * 策略模式 - 普通敌机不发射子弹
 * @author hitsz
 */
public class NoShootStrategy implements ShootStrategy {

    @Override
    public List<BaseBullet> shoot(int x, int y, int direction, int power, boolean isHero) {
        //实验三：不发射，返回空列表
        return new LinkedList<>();
    }
}
