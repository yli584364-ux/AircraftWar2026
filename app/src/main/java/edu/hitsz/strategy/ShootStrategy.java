package edu.hitsz.strategy;

import edu.hitsz.bullet.BaseBullet;
import java.util.List;

/**
 * 实验三：射击策略接口（抽象策略角色）
 * 策略模式 - 定义弹道发射算法的统一接口
 * @author hitsz
 */
public interface ShootStrategy {

    /**
     * 执行射击，返回子弹列表
     * @param x 飞机x坐标
     * @param y 飞机y坐标
     * @param direction 射击方向（-1向上，1向下）
     * @param power 子弹威力
     * @param isHero 是否为英雄机子弹
     * @return 子弹列表
     */
    List<BaseBullet> shoot(int x, int y, int direction, int power, boolean isHero);
}
