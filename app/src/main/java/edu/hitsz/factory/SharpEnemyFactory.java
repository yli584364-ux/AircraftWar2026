package edu.hitsz.factory;

import edu.hitsz.aircraft.AbstractAircraft;
import edu.hitsz.aircraft.SharpEnemy;

/**
 * 精锐敌机工厂
 * 实验二：工厂方法模式 - 创建精锐敌机
 * Modified: 3/31 - 实验二新增
 * @author hitsz
 */
public class SharpEnemyFactory implements EnemyFactory {
    
    @Override
    public AbstractAircraft createEnemy(int locationX, int locationY, int speedX, int speedY, int hp) {
        return new SharpEnemy(locationX, locationY, speedX, speedY, hp);
    }
}
