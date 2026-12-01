package edu.hitsz.factory;

import edu.hitsz.aircraft.AbstractAircraft;

/**
 * 敌机工厂接口
 * 实验二：工厂方法模式 - 定义创建敌机的抽象方法
 * Modified: 3/31 - 实验二新增
 * @author hitsz
 */
public interface EnemyFactory {
    
    /**
     * 创建敌机
     * @param locationX 敌机初始x坐标
     * @param locationY 敌机初始y坐标
     * @param speedX x轴速度
     * @param speedY y轴速度
     * @param hp 生命值
     * @return 敌机对象
     */
    AbstractAircraft createEnemy(int locationX, int locationY, int speedX, int speedY, int hp);
}
